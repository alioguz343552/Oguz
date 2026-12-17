import os
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent
DATA_DIR = Path(os.environ.get("YSL_DATA_DIR", BASE_DIR.parent / "data"))
DB_PATH = Path(os.environ.get("YSL_DB_PATH", DATA_DIR / "lab.db"))
WORKERS = int(os.environ.get("YSL_WORKERS", "2"))
# Varsayılan benzerlik eşiği (0–1). Bu değerin üstündeki yorumlar tekrar sayılır.
DUPLICATE_THRESHOLD = float(os.environ.get("YSL_DUP_THRESHOLD", "0.55"))
# Bu sistem dış ağa hiçbir istek atmaz; tüm veriler yerel SQLite'tadır.
