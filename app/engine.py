"""Otomasyon motoru: görev kuyruğu, işçiler, zamanlayıcı ve canlı olay yayını."""
from __future__ import annotations

import asyncio
import json
import random
from datetime import datetime, timezone
from typing import Any

from . import config, db, generator
from .similarity import Fingerprint

MAX_ATTEMPTS = 6
MAX_CONSECUTIVE_FAILURES = 5


class EventBus:
    def __init__(self) -> None:
        self._subs: set[asyncio.Queue] = set()

    def subscribe(self) -> asyncio.Queue:
        q: asyncio.Queue = asyncio.Queue(maxsize=500)
        self._subs.add(q)
        return q

    def unsubscribe(self, q: asyncio.Queue) -> None:
        self._subs.discard(q)

    def publish(self, event: dict[str, Any]) -> None:
        for q in list(self._subs):
            try:
                q.put_nowait(event)
            except asyncio.QueueFull:  # yavaş istemci: en eski olayı at
                try:
                    q.get_nowait()
                    q.put_nowait(event)
                except Exception:
                    pass


class Engine:
    def __init__(self, workers: int = config.WORKERS) -> None:
        self.n_workers = max(1, workers)
        self.bus = EventBus()
        self.queue: asyncio.Queue[int] = asyncio.Queue()
        self.active: dict[int, dict[str, Any]] = {}  # çalışan görevlerin kontrol bayrakları
        self.queued: set[int] = set()
        self._tasks: list[asyncio.Task] = []
        self.running = False

    # ------------------------------------------------------------------ yaşam döngüsü
    async def start(self) -> None:
        if self.running:
            return
        self.running = True
        # Kurtarma: yarıda kalmış görevleri yeniden kuyruğa al.
        db.execute("UPDATE tasks SET status='queued' WHERE status='running'")
        for t in db.rows("SELECT id FROM tasks WHERE status='queued' ORDER BY id"):
            self._enqueue(t["id"])
        self._tasks = [asyncio.create_task(self._worker(i)) for i in range(self.n_workers)]
        self._tasks.append(asyncio.create_task(self._scheduler()))
        self.log("info", f"Motor başlatıldı ({self.n_workers} işçi).")

    async def stop(self) -> None:
        self.running = False
        for ctl in self.active.values():
            ctl["shutdown"] = True
            ctl["resume"].set()
        for t in self._tasks:
            t.cancel()
        await asyncio.gather(*self._tasks, return_exceptions=True)
        self._tasks.clear()

    # ------------------------------------------------------------------ yardımcılar
    def log(self, level: str, message: str, task_id: int | None = None) -> None:
        self.bus.publish({"type": "log", "data": db.log(level, message, task_id)})

    def get_task(self, task_id: int) -> dict[str, Any] | None:
        r = db.row("SELECT * FROM tasks WHERE id=?", (task_id,))
        return db.task_from_row(r) if r else None

    def _emit_task(self, task_id: int) -> None:
        t = self.get_task(task_id)
        if t:
            self.bus.publish({"type": "task", "data": t})

    def _set_status(self, task_id: int, status: str, **extra: Any) -> None:
        cols = ["status=?"] + [f"{k}=?" for k in extra]
        db.execute(f"UPDATE tasks SET {', '.join(cols)} WHERE id=?", (status, *extra.values(), task_id))
        self._emit_task(task_id)

    def _enqueue(self, task_id: int) -> None:
        if task_id not in self.queued and task_id not in self.active:
            self.queued.add(task_id)
            self.queue.put_nowait(task_id)

    # ------------------------------------------------------------------ kontrol API'si
    def submit(self, task_id: int) -> None:
        t = self.get_task(task_id)
        if t and t["status"] == "queued":
            self._enqueue(task_id)
            self._emit_task(task_id)

    def pause(self, task_id: int) -> bool:
        t = self.get_task(task_id)
        if not t or t["status"] not in ("queued", "running", "scheduled"):
            return False
        if task_id in self.active:
            self.active[task_id]["resume"].clear()
        self._set_status(task_id, "paused")
        self.log("warn", f"Görev #{task_id} bekletildi.", task_id)
        return True

    def resume(self, task_id: int) -> bool:
        t = self.get_task(task_id)
        if not t or t["status"] != "paused":
            return False
        if task_id in self.active:
            self._set_status(task_id, "running")
            self.active[task_id]["resume"].set()
        else:
            self._set_status(task_id, "queued")
            self._enqueue(task_id)
        self.log("info", f"Görev #{task_id} devam ettirildi.", task_id)
        return True

    def stop_task(self, task_id: int) -> bool:
        t = self.get_task(task_id)
        if not t or t["status"] in ("completed", "stopped", "failed"):
            return False
        if task_id in self.active:
            self.active[task_id]["stop"] = True
            self.active[task_id]["resume"].set()
        self._set_status(task_id, "stopped", finished_at=db.now())
        self.log("warn", f"Görev #{task_id} durduruldu.", task_id)
        return True

    def status(self) -> dict[str, Any]:
        counts = {r["status"]: r["n"] for r in db.rows("SELECT status, COUNT(*) n FROM tasks GROUP BY status")}
        return {
            "running": self.running,
            "workers": self.n_workers,
            "active_tasks": sorted(self.active),
            "queue_size": self.queue.qsize(),
            "task_counts": counts,
        }

    # ------------------------------------------------------------------ zamanlayıcı
    async def _scheduler(self) -> None:
        while self.running:
            try:
                nowiso = datetime.now(timezone.utc).isoformat(timespec="seconds")
                due = db.rows(
                    "SELECT id FROM tasks WHERE status='scheduled' AND scheduled_at<=? ORDER BY scheduled_at",
                    (nowiso,),
                )
                for t in due:
                    self._set_status(t["id"], "queued")
                    self.log("info", f"Zamanlanmış görev #{t['id']} kuyruğa alındı.", t["id"])
                    self._enqueue(t["id"])
            except Exception as e:  # pragma: no cover - savunma amaçlı
                self.log("error", f"Zamanlayıcı hatası: {e}")
            await asyncio.sleep(1)

    # ------------------------------------------------------------------ işçi
    async def _worker(self, wid: int) -> None:
        while self.running:
            task_id = await self.queue.get()
            self.queued.discard(task_id)
            t = self.get_task(task_id)
            if not t or t["status"] != "queued":
                continue
            ctl = {"stop": False, "shutdown": False, "resume": asyncio.Event()}
            ctl["resume"].set()
            self.active[task_id] = ctl
            try:
                await self._run(t, ctl, wid)
            except asyncio.CancelledError:
                raise
            except Exception as e:
                self._set_status(task_id, "failed", error=str(e), finished_at=db.now())
                self.log("error", f"Görev #{task_id} başarısız: {e}", task_id)
            finally:
                self.active.pop(task_id, None)

    def _load_context(self, t: dict[str, Any]) -> tuple[list[dict], list[dict]]:
        bids = t["business_ids"]
        if not bids:
            raise ValueError("Görevde işletme yok.")
        businesses = db.rows(f"SELECT * FROM businesses WHERE id IN ({','.join('?' * len(bids))})", bids)
        if t["profile_ids"]:
            pids = t["profile_ids"]
            profiles = db.rows(
                f"SELECT * FROM profiles WHERE active=1 AND id IN ({','.join('?' * len(pids))})", pids
            )
        else:
            profiles = db.rows("SELECT * FROM profiles WHERE active=1")
        if not businesses:
            raise ValueError("Seçilen işletmeler bulunamadı.")
        if not profiles:
            raise ValueError("Kullanılabilir aktif profil yok.")
        return businesses, profiles

    async def _run(self, t: dict[str, Any], ctl: dict[str, Any], wid: int) -> None:
        task_id = t["id"]
        businesses, profiles = self._load_context(t)
        rng = random.Random()
        # İşletme başına benzerlik kümesi ve kullanılmış (profil, işletme) çiftleri.
        corpus: dict[int, list[Fingerprint]] = {}
        used: set[tuple[int, int]] = set()
        for b in businesses:
            rs = db.rows("SELECT profile_id, text FROM reviews WHERE business_id=?", (b["id"],))
            corpus[b["id"]] = [Fingerprint(r["text"]) for r in rs]
            used.update((r["profile_id"], b["id"]) for r in rs)

        self._set_status(task_id, "running", started_at=t["started_at"] or db.now())
        self.log("info", f"Görev #{task_id} işçi {wid} tarafından başlatıldı "
                         f"({len(businesses)} işletme, {len(profiles)} profil).", task_id)
        done, failed = t["done"], t["failed"]
        consecutive = 0

        while done + failed < t["total"]:
            await ctl["resume"].wait()
            if ctl["stop"] or ctl["shutdown"]:
                return
            cur = self.get_task(task_id)
            if cur and cur["status"] == "stopped":
                return
            try:
                review = self._produce_one(t, businesses, profiles, corpus, used, rng)
                done += 1
                consecutive = 0
                self.bus.publish({"type": "review", "data": review})
                if review["is_duplicate"]:
                    self.log("warn", f"Yorum #{review['id']} yüksek benzerlik (%{review['max_similarity']*100:.0f}) "
                                     f"nedeniyle tekrar olarak işaretlendi.", task_id)
            except LookupError as e:
                failed += 1
                consecutive += 1
                self.log("warn", str(e), task_id)
            except Exception as e:
                failed += 1
                consecutive += 1
                self.log("error", f"Üretim hatası: {e}", task_id)
            db.execute("UPDATE tasks SET done=?, failed=? WHERE id=?", (done, failed, task_id))
            self._emit_task(task_id)
            if consecutive >= MAX_CONSECUTIVE_FAILURES:
                self._set_status(task_id, "failed", error="Art arda çok fazla hata.", finished_at=db.now())
                self.log("error", f"Görev #{task_id} art arda {consecutive} hata nedeniyle sonlandırıldı.", task_id)
                return
            await asyncio.sleep(max(0, t["interval_ms"]) / 1000)

        self._set_status(task_id, "completed", finished_at=db.now())
        self.log("success", f"Görev #{task_id} tamamlandı: {done} yorum, {failed} hata.", task_id)

    def _produce_one(self, t, businesses, profiles, corpus, used, rng) -> dict[str, Any]:
        # Henüz yorum yapmamış bir (profil, işletme) çifti seç.
        candidates = [(p, b) for b in businesses for p in profiles if (p["id"], b["id"]) not in used]
        if not candidates:
            raise LookupError("Uygun profil/işletme çifti kalmadı: her profil her işletmeye zaten yorum yaptı. "
                              "Daha fazla profil ekleyin.")
        # İşletmeleri dengeli doldurmak için yorumu en az olan işletmeyi tercih et.
        min_n = min(len(corpus[b["id"]]) for _, b in candidates)
        pool = [(p, b) for p, b in candidates if len(corpus[b["id"]]) == min_n]
        profile, business = rng.choice(pool)

        best = None
        threshold = config.DUPLICATE_THRESHOLD
        fps = corpus[business["id"]]
        for attempt in range(1, MAX_ATTEMPTS + 1):
            g = generator.generate(
                business["category"], business["name"],
                persona=profile["persona"], sentiment=t["sentiment"],
                length=t["length"] if t["length"] != "karisik" else (
                    profile["verbosity"] if rng.random() < 0.6 else "karisik"),
                bias=profile["bias"], rng=rng,
            )
            fp = Fingerprint(g.text)
            sim = max((fp.similarity(c) for c in fps), default=0.0)
            if best is None or sim < best[1]:
                best = (g, sim, fp, attempt)
            if sim < threshold:
                break
        g, sim, fp, attempt = best
        is_dup = int(sim >= threshold)
        ts = db.now()
        rid = db.execute(
            "INSERT INTO reviews(profile_id, business_id, task_id, rating, sentiment, length, text, "
            "max_similarity, is_duplicate, attempts, created_at) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
            (profile["id"], business["id"], t["id"], g.rating, g.sentiment, g.length, g.text,
             sim, is_dup, attempt, ts),
        )
        fps.append(fp)
        used.add((profile["id"], business["id"]))
        return {
            "id": rid, "profile_id": profile["id"], "profile_name": profile["name"],
            "business_id": business["id"], "business_name": business["name"], "task_id": t["id"],
            "rating": g.rating, "sentiment": g.sentiment, "length": g.length, "text": g.text,
            "max_similarity": sim, "is_duplicate": is_dup, "attempts": attempt, "created_at": ts,
        }


def task_payload(name: str, business_ids: list[int], profile_ids: list[int], total: int,
                 sentiment: str, length: str, interval_ms: int, scheduled_at: str | None) -> int:
    status = "scheduled" if scheduled_at else "queued"
    return db.execute(
        "INSERT INTO tasks(name, business_ids, profile_ids, total, sentiment, length, interval_ms, "
        "scheduled_at, status, created_at) VALUES (?,?,?,?,?,?,?,?,?,?)",
        (name, json.dumps(business_ids), json.dumps(profile_ids), total, sentiment, length,
         interval_ms, scheduled_at, status, db.now()),
    )
