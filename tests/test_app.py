import random
import time

import pytest
from fastapi.testclient import TestClient

from app import generator, similarity


@pytest.fixture()
def client(tmp_path, monkeypatch):
    monkeypatch.setattr("app.config.DB_PATH", tmp_path / "t.db")
    from app import db, main
    db._db_path = tmp_path / "t.db"
    with TestClient(main.app) as c:
        yield c


def wait_task(client, tid, statuses=("completed", "failed", "stopped"), timeout=10):
    end = time.time() + timeout
    while time.time() < end:
        t = client.get("/api/tasks").json()
        t = next(x for x in t if x["id"] == tid)
        if t["status"] in statuses:
            return t
        time.sleep(0.05)
    raise AssertionError(f"görev bitmedi: {t}")


def test_generator_ratings_and_lengths():
    rng = random.Random(1)
    for cat in generator.CATEGORIES:
        for sent, ok in (("olumlu", {4, 5}), ("olumsuz", {1, 2}), ("notr", {3})):
            g = generator.generate(cat, "X", sentiment=sent, rng=rng)
            assert g.rating in ok and g.text
    short = [len(generator.generate("restoran", "", length="kisa", rng=rng).text) for _ in range(30)]
    long = [len(generator.generate("restoran", "", length="uzun", rng=rng).text) for _ in range(30)]
    assert sum(long) > sum(short) * 1.8


def test_similarity():
    a = "Yemekler çok lezzetliydi, personel ilgiliydi. Tavsiye ederim."
    assert similarity.similarity(a, a) == 1.0
    assert similarity.similarity(a, "PERSONEL İLGİLİYDİ, yemekler çok lezzetliydi. Tavsiye ederim!") > 0.6
    assert similarity.similarity(a, "Oda küçüktü ve klima çalışmıyordu.") < 0.2


def test_task_flow(client):
    biz = client.get("/api/businesses").json()
    assert len(biz) == 5 and len(client.get("/api/profiles").json()) == 12
    r = client.post("/api/tasks", json={"name": "t", "business_ids": [biz[0]["id"], biz[1]["id"]],
                                         "total": 10, "interval_ms": 0, "sentiment": "olumsuz"})
    assert r.status_code == 201
    t = wait_task(client, r.json()["id"])
    assert t["status"] == "completed" and t["done"] == 10
    revs = client.get("/api/reviews", params={"task_id": t["id"]}).json()
    assert revs["total"] == 10 and all(x["rating"] <= 2 for x in revs["items"])
    pairs = {(x["profile_id"], x["business_id"]) for x in revs["items"]}
    assert len(pairs) == 10  # aynı profil aynı işletmeye iki kez yazmaz
    s = client.get("/api/stats").json()
    assert s["summary"]["total"] == 10
    assert client.get("/api/analysis/duplicates", params={"threshold": 0.3}).status_code == 200


def test_exhausted_profiles_fail_gracefully(client):
    bid = client.get("/api/businesses").json()[0]["id"]
    pid = client.post("/api/profiles", json={"name": "Tek Profil"}).json()["id"]
    r = client.post("/api/tasks", json={"name": "t", "business_ids": [bid], "profile_ids": [pid],
                                         "total": 8, "interval_ms": 0})
    t = wait_task(client, r.json()["id"])
    assert t["done"] == 1 and t["status"] == "failed"


def test_pause_resume_stop(client):
    bid = client.get("/api/businesses").json()[0]["id"]
    tid = client.post("/api/tasks", json={"name": "p", "business_ids": [bid], "total": 10,
                                           "interval_ms": 200}).json()["id"]
    wait_task(client, tid, ("running",))
    assert client.post(f"/api/tasks/{tid}/pause").json()["status"] == "paused"
    time.sleep(0.5)
    done = client.get("/api/tasks").json()[0]["done"]
    time.sleep(0.5)
    assert client.get("/api/tasks").json()[0]["done"] == done
    assert client.post(f"/api/tasks/{tid}/resume").json()["status"] == "running"
    assert client.post(f"/api/tasks/{tid}/stop").json()["status"] == "stopped"
    assert client.post(f"/api/tasks/{tid}/resume").status_code == 409


def test_scheduled(client):
    from datetime import datetime, timedelta, timezone
    bid = client.get("/api/businesses").json()[0]["id"]
    at = (datetime.now(timezone.utc) + timedelta(seconds=1)).isoformat()
    t = client.post("/api/tasks", json={"name": "s", "business_ids": [bid], "total": 2,
                                         "interval_ms": 0, "scheduled_at": at}).json()
    assert t["status"] == "scheduled"
    assert wait_task(client, t["id"])["status"] == "completed"


def test_validation(client):
    assert client.post("/api/tasks", json={"name": "x", "business_ids": [999], "total": 1}).status_code == 422
    assert client.post("/api/businesses", json={"name": "x", "category": "yok"}).status_code == 422
