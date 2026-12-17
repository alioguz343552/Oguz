"""FastAPI uygulaması: REST API, canlı olay akışı (SSE) ve web paneli."""
from __future__ import annotations

import asyncio
import json
import random
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from typing import Literal, Optional

from fastapi import FastAPI, HTTPException, Query, Request
from fastapi.responses import FileResponse, StreamingResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field, field_validator

from . import config, db, generator, similarity
from .engine import Engine, task_payload

engine: Engine | None = None

Persona = Literal["dengeli", "coskulu", "elestirel", "kisa_net", "detayci", "aile"]
Verbosity = Literal["kisa", "orta", "uzun"]
Sentiment = Literal["olumlu", "olumsuz", "notr", "karisik"]
Length = Literal["kisa", "orta", "uzun", "karisik"]
Category = Literal[tuple(generator.CATEGORIES)]  # type: ignore[valid-type]


@asynccontextmanager
async def lifespan(app: FastAPI):
    global engine
    db.init()
    seed_if_empty()
    engine = Engine()
    await engine.start()
    yield
    await engine.stop()


app = FastAPI(title="Yorum Simülasyon Laboratuvarı", version="1.0.0", lifespan=lifespan)


def eng() -> Engine:
    assert engine is not None
    return engine


# --------------------------------------------------------------------------- şemalar
class ProfileIn(BaseModel):
    name: str = Field(min_length=2, max_length=60)
    persona: Persona = "dengeli"
    bias: int = Field(0, ge=-2, le=2)
    verbosity: Verbosity = "orta"
    active: bool = True


class ProfileBulk(BaseModel):
    count: int = Field(ge=1, le=200)


class BusinessIn(BaseModel):
    name: str = Field(min_length=2, max_length=80)
    category: Category
    city: str = Field("", max_length=40)


class TaskIn(BaseModel):
    name: str = Field(min_length=1, max_length=80)
    business_ids: list[int] = Field(min_length=1)
    profile_ids: list[int] = []
    total: int = Field(ge=1, le=5000)
    sentiment: Sentiment = "karisik"
    length: Length = "karisik"
    interval_ms: int = Field(300, ge=0, le=60000)
    scheduled_at: Optional[datetime] = None

    @field_validator("scheduled_at")
    @classmethod
    def _utc(cls, v: Optional[datetime]) -> Optional[datetime]:
        if v is None:
            return None
        if v.tzinfo is None:
            v = v.replace(tzinfo=timezone.utc)
        return v.astimezone(timezone.utc)


class PreviewIn(BaseModel):
    category: Category = "restoran"
    persona: Persona = "dengeli"
    sentiment: Sentiment = "karisik"
    length: Length = "karisik"
    rating: Optional[int] = Field(None, ge=1, le=5)
    count: int = Field(3, ge=1, le=20)


class SimilarityIn(BaseModel):
    a: str = Field(max_length=5000)
    b: str = Field(max_length=5000)


# --------------------------------------------------------------------------- tohum verisi
FIRST = ["Ayşe", "Mehmet", "Zeynep", "Mustafa", "Elif", "Ahmet", "Fatma", "Emre", "Selin", "Burak",
         "Deniz", "Can", "Ece", "Kerem", "Merve", "Onur", "Gizem", "Hakan", "İrem", "Serkan"]
LAST_INITIAL = list("ABÇDEFGHIKLMNOÖPRSŞTUÜVYZ")


def synthetic_name(rng: random.Random) -> str:
    # Gerçek kişileri taklit etmemek için açıkça sentetik olarak etiketlenir.
    return f"Sim-{rng.choice(FIRST)} {rng.choice(LAST_INITIAL)}. #{rng.randint(100, 999)}"


def seed_if_empty() -> None:
    if db.row("SELECT 1 FROM businesses LIMIT 1"):
        return
    samples = [
        ("Test Lokantası A", "restoran", "İstanbul"), ("Test Kafe B", "kafe", "Ankara"),
        ("Test Otel C", "otel", "Antalya"), ("Test Kuaför D", "kuafor", "İzmir"),
        ("Test Oto Servis E", "oto_servis", "Bursa"),
    ]
    for n, c, city in samples:
        db.execute("INSERT INTO businesses(name, category, city, created_at) VALUES (?,?,?,?)",
                   (n, c, city, db.now()))
    rng = random.Random(42)
    for _ in range(12):
        db.execute("INSERT INTO profiles(name, persona, bias, verbosity, created_at) VALUES (?,?,?,?,?)",
                   (synthetic_name(rng), rng.choice(list(generator.PERSONAS)), rng.randint(-1, 1),
                    rng.choice(["kisa", "orta", "uzun"]), db.now()))


# --------------------------------------------------------------------------- meta
@app.get("/api/meta")
def meta():
    return {
        "categories": generator.CATEGORIES,
        "personas": generator.PERSONAS,
        "sentiments": {"karisik": "Karışık", "olumlu": "Olumlu", "olumsuz": "Olumsuz", "notr": "Nötr"},
        "lengths": {"karisik": "Karışık", "kisa": "Kısa", "orta": "Orta", "uzun": "Uzun"},
        "duplicate_threshold": config.DUPLICATE_THRESHOLD,
        "mode": "local-sandbox",
    }


@app.get("/api/engine")
def engine_status():
    return eng().status()


# --------------------------------------------------------------------------- profiller
@app.get("/api/profiles")
def list_profiles():
    return db.rows("""
        SELECT p.*, COUNT(r.id) AS review_count, ROUND(AVG(r.rating), 2) AS avg_rating
        FROM profiles p LEFT JOIN reviews r ON r.profile_id = p.id
        GROUP BY p.id ORDER BY p.id DESC""")


@app.post("/api/profiles", status_code=201)
def create_profile(p: ProfileIn):
    pid = db.execute("INSERT INTO profiles(name, persona, bias, verbosity, active, created_at) VALUES (?,?,?,?,?,?)",
                     (p.name.strip(), p.persona, p.bias, p.verbosity, int(p.active), db.now()))
    return db.row("SELECT * FROM profiles WHERE id=?", (pid,))


@app.post("/api/profiles/bulk", status_code=201)
def bulk_profiles(b: ProfileBulk):
    rng = random.Random()
    ids = []
    for _ in range(b.count):
        ids.append(db.execute(
            "INSERT INTO profiles(name, persona, bias, verbosity, created_at) VALUES (?,?,?,?,?)",
            (synthetic_name(rng), rng.choice(list(generator.PERSONAS)), rng.randint(-2, 2),
             rng.choice(["kisa", "orta", "uzun"]), db.now())))
    return {"created": len(ids)}


@app.put("/api/profiles/{pid}")
def update_profile(pid: int, p: ProfileIn):
    if not db.row("SELECT 1 FROM profiles WHERE id=?", (pid,)):
        raise HTTPException(404, "Profil bulunamadı")
    db.execute("UPDATE profiles SET name=?, persona=?, bias=?, verbosity=?, active=? WHERE id=?",
               (p.name.strip(), p.persona, p.bias, p.verbosity, int(p.active), pid))
    return db.row("SELECT * FROM profiles WHERE id=?", (pid,))


@app.delete("/api/profiles/{pid}", status_code=204)
def delete_profile(pid: int):
    db.execute("DELETE FROM profiles WHERE id=?", (pid,))


@app.get("/api/profiles/{pid}/reviews")
def profile_reviews(pid: int):
    return db.rows("""
        SELECT r.*, b.name AS business_name FROM reviews r JOIN businesses b ON b.id=r.business_id
        WHERE r.profile_id=? ORDER BY r.id DESC LIMIT 500""", (pid,))


# --------------------------------------------------------------------------- işletmeler (yerel test hedefleri)
@app.get("/api/businesses")
def list_businesses():
    return db.rows("""
        SELECT b.*, COUNT(r.id) AS review_count, ROUND(AVG(r.rating), 2) AS avg_rating,
               SUM(r.is_duplicate) AS duplicate_count
        FROM businesses b LEFT JOIN reviews r ON r.business_id=b.id
        GROUP BY b.id ORDER BY b.id DESC""")


@app.post("/api/businesses", status_code=201)
def create_business(b: BusinessIn):
    bid = db.execute("INSERT INTO businesses(name, category, city, created_at) VALUES (?,?,?,?)",
                     (b.name.strip(), b.category, b.city.strip(), db.now()))
    return db.row("SELECT * FROM businesses WHERE id=?", (bid,))


@app.delete("/api/businesses/{bid}", status_code=204)
def delete_business(bid: int):
    db.execute("DELETE FROM businesses WHERE id=?", (bid,))


# --------------------------------------------------------------------------- görevler
@app.get("/api/tasks")
def list_tasks():
    return [db.task_from_row(r) for r in db.rows("SELECT * FROM tasks ORDER BY id DESC LIMIT 200")]


@app.post("/api/tasks", status_code=201)
def create_task(t: TaskIn):
    ph = ",".join("?" * len(t.business_ids))
    if len(db.rows(f"SELECT id FROM businesses WHERE id IN ({ph})", t.business_ids)) != len(set(t.business_ids)):
        raise HTTPException(422, "Bazı işletmeler bulunamadı")
    sched = t.scheduled_at.isoformat(timespec="seconds") if t.scheduled_at else None
    tid = task_payload(t.name.strip(), sorted(set(t.business_ids)), sorted(set(t.profile_ids)), t.total,
                       t.sentiment, t.length, t.interval_ms, sched)
    e = eng()
    e.log("info", f"Görev #{tid} oluşturuldu" + (f", {sched} için zamanlandı." if sched else "."), tid)
    e.submit(tid)
    return e.get_task(tid)


@app.post("/api/tasks/{tid}/{action}")
def task_action(tid: int, action: Literal["pause", "resume", "stop"]):
    e = eng()
    if not e.get_task(tid):
        raise HTTPException(404, "Görev bulunamadı")
    ok = {"pause": e.pause, "resume": e.resume, "stop": e.stop_task}[action](tid)
    if not ok:
        raise HTTPException(409, "Bu işlem görevin mevcut durumunda uygulanamaz")
    return e.get_task(tid)


@app.delete("/api/tasks/{tid}", status_code=204)
def delete_task(tid: int):
    t = eng().get_task(tid)
    if t and t["status"] in ("running", "queued", "paused", "scheduled"):
        raise HTTPException(409, "Önce görevi durdurun")
    db.execute("DELETE FROM tasks WHERE id=?", (tid,))


# --------------------------------------------------------------------------- yorumlar
@app.get("/api/reviews")
def list_reviews(
    business_id: Optional[int] = None, profile_id: Optional[int] = None, task_id: Optional[int] = None,
    rating: Optional[int] = Query(None, ge=1, le=5), duplicate: Optional[bool] = None,
    q: Optional[str] = Query(None, max_length=100), limit: int = Query(100, ge=1, le=1000),
    offset: int = Query(0, ge=0),
):
    where, params = [], []
    for col, val in (("r.business_id", business_id), ("r.profile_id", profile_id),
                     ("r.task_id", task_id), ("r.rating", rating)):
        if val is not None:
            where.append(f"{col}=?")
            params.append(val)
    if duplicate is not None:
        where.append("r.is_duplicate=?")
        params.append(int(duplicate))
    if q:
        where.append("r.text LIKE ?")
        params.append(f"%{q}%")
    w = ("WHERE " + " AND ".join(where)) if where else ""
    total = db.row(f"SELECT COUNT(*) n FROM reviews r {w}", params)["n"]
    items = db.rows(f"""
        SELECT r.*, p.name AS profile_name, b.name AS business_name
        FROM reviews r JOIN profiles p ON p.id=r.profile_id JOIN businesses b ON b.id=r.business_id
        {w} ORDER BY r.id DESC LIMIT ? OFFSET ?""", [*params, limit, offset])
    return {"total": total, "items": items}


@app.delete("/api/reviews", status_code=204)
def clear_reviews():
    db.execute("DELETE FROM reviews")


@app.post("/api/generate/preview")
def preview(p: PreviewIn):
    rng = random.Random()
    out = []
    for _ in range(p.count):
        g = generator.generate(p.category, "", persona=p.persona, sentiment=p.sentiment,
                               length=p.length, rating=p.rating, rng=rng)
        out.append(g.__dict__)
    texts = [o["text"] for o in out]
    for i, o in enumerate(out):
        o["max_similarity"] = max((similarity.similarity(texts[i], t) for j, t in enumerate(texts) if j != i),
                                  default=0.0)
    return out


# --------------------------------------------------------------------------- analiz
@app.post("/api/analysis/similarity")
def compare(s: SimilarityIn):
    return {"similarity": similarity.similarity(s.a, s.b), "threshold": config.DUPLICATE_THRESHOLD}


@app.get("/api/analysis/duplicates")
def duplicates(threshold: float = Query(config.DUPLICATE_THRESHOLD, ge=0.1, le=1.0),
               business_id: Optional[int] = None, limit: int = Query(100, ge=1, le=500)):
    sql = "SELECT id, text, business_id FROM reviews"
    params: list = []
    if business_id:
        sql += " WHERE business_id=?"
        params.append(business_id)
    sql += " ORDER BY id DESC LIMIT 3000"
    rs = db.rows(sql, params)
    by_id = {r["id"]: r for r in rs}
    pairs = similarity.find_pairs([(r["id"], r["text"]) for r in rs], threshold, limit)
    return {"scanned": len(rs), "threshold": threshold,
            "pairs": [{**p, "text_a": by_id[p["a"]]["text"], "text_b": by_id[p["b"]]["text"]} for p in pairs]}


@app.get("/api/stats")
def stats():
    one = db.row("""SELECT COUNT(*) total, ROUND(AVG(rating),2) avg_rating, COALESCE(SUM(is_duplicate),0) dups,
                    ROUND(AVG(max_similarity),3) avg_sim, ROUND(AVG(attempts),2) avg_attempts,
                    ROUND(AVG(LENGTH(text)),0) avg_len FROM reviews""")
    return {
        "summary": {
            **one,
            "profiles": db.row("SELECT COUNT(*) n FROM profiles")["n"],
            "active_profiles": db.row("SELECT COUNT(*) n FROM profiles WHERE active=1")["n"],
            "businesses": db.row("SELECT COUNT(*) n FROM businesses")["n"],
            "tasks": db.row("SELECT COUNT(*) n FROM tasks")["n"],
        },
        "ratings": {str(r["rating"]): r["n"] for r in
                    db.rows("SELECT rating, COUNT(*) n FROM reviews GROUP BY rating")},
        "sentiments": {r["sentiment"]: r["n"] for r in
                       db.rows("SELECT sentiment, COUNT(*) n FROM reviews GROUP BY sentiment")},
        "lengths": {r["length"]: r["n"] for r in db.rows("SELECT length, COUNT(*) n FROM reviews GROUP BY length")},
        "timeline": db.rows("""SELECT substr(created_at,1,16) AS minute, COUNT(*) n FROM reviews
                               GROUP BY minute ORDER BY minute DESC LIMIT 60"""),
        "per_business": db.rows("""SELECT b.name, COUNT(r.id) n, ROUND(AVG(r.rating),2) avg
                                   FROM businesses b LEFT JOIN reviews r ON r.business_id=b.id
                                   GROUP BY b.id ORDER BY n DESC LIMIT 12"""),
    }


@app.get("/api/logs")
def logs(task_id: Optional[int] = None, limit: int = Query(200, ge=1, le=1000)):
    if task_id:
        return db.rows("SELECT * FROM logs WHERE task_id=? ORDER BY id DESC LIMIT ?", (task_id, limit))
    return db.rows("SELECT * FROM logs ORDER BY id DESC LIMIT ?", (limit,))


# --------------------------------------------------------------------------- canlı akış
@app.get("/api/events")
async def events(request: Request):
    q = eng().bus.subscribe()

    async def gen():
        try:
            yield "retry: 2000\n\n"
            while True:
                if await request.is_disconnected():
                    break
                try:
                    ev = await asyncio.wait_for(q.get(), timeout=15)
                    yield f"event: {ev['type']}\ndata: {json.dumps(ev['data'], ensure_ascii=False)}\n\n"
                except asyncio.TimeoutError:
                    yield ": ping\n\n"
        finally:
            eng().bus.unsubscribe(q)

    return StreamingResponse(gen(), media_type="text/event-stream",
                             headers={"Cache-Control": "no-cache", "X-Accel-Buffering": "no"})


# --------------------------------------------------------------------------- arayüz
STATIC = config.BASE_DIR / "static"
app.mount("/static", StaticFiles(directory=STATIC), name="static")


@app.get("/", include_in_schema=False)
def index():
    return FileResponse(STATIC / "index.html")
