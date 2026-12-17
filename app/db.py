"""SQLite erişim katmanı. Tek dosyalı, iş parçacığı güvenli (her çağrı kendi bağlantısını açar)."""
from __future__ import annotations

import json
import sqlite3
import threading
from contextlib import contextmanager
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Iterator

from . import config

SCHEMA = """
PRAGMA journal_mode=WAL;
PRAGMA foreign_keys=ON;

CREATE TABLE IF NOT EXISTS profiles (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    name        TEXT NOT NULL,
    persona     TEXT NOT NULL DEFAULT 'dengeli',
    bias        INTEGER NOT NULL DEFAULT 0,       -- -2..+2 puan eğilimi
    verbosity   TEXT NOT NULL DEFAULT 'orta',     -- kisa / orta / uzun
    active      INTEGER NOT NULL DEFAULT 1,
    created_at  TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS businesses (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    name        TEXT NOT NULL,
    category    TEXT NOT NULL,
    city        TEXT NOT NULL DEFAULT '',
    created_at  TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS tasks (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    name          TEXT NOT NULL,
    business_ids  TEXT NOT NULL,     -- JSON listesi
    profile_ids   TEXT NOT NULL,     -- JSON listesi (boş = tüm aktif profiller)
    total         INTEGER NOT NULL,
    done          INTEGER NOT NULL DEFAULT 0,
    failed        INTEGER NOT NULL DEFAULT 0,
    sentiment     TEXT NOT NULL DEFAULT 'karisik',
    length        TEXT NOT NULL DEFAULT 'karisik',
    interval_ms   INTEGER NOT NULL DEFAULT 300,
    scheduled_at  TEXT,
    status        TEXT NOT NULL DEFAULT 'queued',
    error         TEXT,
    created_at    TEXT NOT NULL,
    started_at    TEXT,
    finished_at   TEXT
);

CREATE TABLE IF NOT EXISTS reviews (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    profile_id    INTEGER NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    business_id   INTEGER NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    task_id       INTEGER REFERENCES tasks(id) ON DELETE SET NULL,
    rating        INTEGER NOT NULL CHECK (rating BETWEEN 1 AND 5),
    sentiment     TEXT NOT NULL,
    length        TEXT NOT NULL,
    text          TEXT NOT NULL,
    max_similarity REAL NOT NULL DEFAULT 0,
    is_duplicate  INTEGER NOT NULL DEFAULT 0,
    attempts      INTEGER NOT NULL DEFAULT 1,
    created_at    TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_reviews_business ON reviews(business_id);
CREATE INDEX IF NOT EXISTS idx_reviews_profile ON reviews(profile_id);
CREATE INDEX IF NOT EXISTS idx_reviews_created ON reviews(created_at);

CREATE TABLE IF NOT EXISTS logs (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    task_id     INTEGER,
    level       TEXT NOT NULL,
    message     TEXT NOT NULL,
    created_at  TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_logs_task ON logs(task_id);
"""

_lock = threading.RLock()
_db_path: Path = config.DB_PATH


def now() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


def init(path: Path | None = None) -> None:
    global _db_path
    if path is not None:
        _db_path = Path(path)
    _db_path.parent.mkdir(parents=True, exist_ok=True)
    with connect() as c:
        c.executescript(SCHEMA)


@contextmanager
def connect() -> Iterator[sqlite3.Connection]:
    with _lock:
        conn = sqlite3.connect(_db_path, timeout=10)
        conn.row_factory = sqlite3.Row
        conn.execute("PRAGMA foreign_keys=ON")
        try:
            yield conn
            conn.commit()
        except Exception:
            conn.rollback()
            raise
        finally:
            conn.close()


def rows(sql: str, params: tuple | list = ()) -> list[dict[str, Any]]:
    with connect() as c:
        return [dict(r) for r in c.execute(sql, params).fetchall()]


def row(sql: str, params: tuple | list = ()) -> dict[str, Any] | None:
    with connect() as c:
        r = c.execute(sql, params).fetchone()
        return dict(r) if r else None


def execute(sql: str, params: tuple | list = ()) -> int:
    """Yazma işlemi; son eklenen satır kimliğini döndürür."""
    with connect() as c:
        cur = c.execute(sql, params)
        return cur.lastrowid or cur.rowcount


def task_from_row(r: dict[str, Any]) -> dict[str, Any]:
    r = dict(r)
    r["business_ids"] = json.loads(r["business_ids"])
    r["profile_ids"] = json.loads(r["profile_ids"])
    return r


def log(level: str, message: str, task_id: int | None = None) -> dict[str, Any]:
    ts = now()
    lid = execute(
        "INSERT INTO logs(task_id, level, message, created_at) VALUES (?,?,?,?)",
        (task_id, level, message, ts),
    )
    return {"id": lid, "task_id": task_id, "level": level, "message": message, "created_at": ts}
