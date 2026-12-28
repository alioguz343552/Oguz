"""Binance'in herkese açık 1 dakikalık mum verisi."""
import csv
import io
import json
import re
import urllib.error
import urllib.parse
import urllib.request
import zipfile
from pathlib import Path

ARCHIVES = ("https://data.binance.vision",
            "https://s3-ap-northeast-1.amazonaws.com/data.binance.vision")
MINUTE = 60_000


def _get(url):
    req = urllib.request.Request(url, headers={"User-Agent": "gridbot"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()


def month_range(start, end):
    for m in (start, end):
        if not re.fullmatch(r"\d{4}-(0[1-9]|1[0-2])", m):
            raise ValueError(f"Ay biçimi YYYY-AA olmalı: {m}")
    if start > end:
        raise ValueError("Başlangıç ayı bitişten sonra olamaz")
    y, m = map(int, start.split("-"))
    while f"{y}-{m:02}" <= end:
        yield f"{y}-{m:02}"
        y, m = (y + 1, 1) if m == 12 else (y, m + 1)


def parse_month(blob):
    out = []
    with zipfile.ZipFile(io.BytesIO(blob)) as z, z.open(z.namelist()[0]) as f:
        for r in csv.reader(io.TextIOWrapper(f)):
            if not r or not r[0].isdigit():
                continue
            ts = int(r[0])
            if ts > 10**14:  # 2025'ten itibaren arşiv mikrosaniye kullanıyor
                ts //= 1000
            out.append((ts, *map(float, r[1:5])))
    return out


def load_month(symbol, month, cache=Path("data")):
    name = f"{symbol}-1m-{month}.zip"
    path = cache / name
    if not path.exists():
        for i, base in enumerate(ARCHIVES):
            try:
                blob = _get(f"{base}/data/spot/monthly/klines/{symbol}/1m/{name}")
                break
            except OSError as e:
                if isinstance(e, urllib.error.HTTPError) and e.code == 404:
                    raise ValueError(f"{symbol} için {month} verisi arşivde yok") from e
                if i == len(ARCHIVES) - 1:
                    raise
        parse_month(blob)  # bozuk dosyayı önbelleğe alma
        cache.mkdir(parents=True, exist_ok=True)
        tmp = path.with_suffix(".tmp")
        tmp.write_bytes(blob)
        tmp.replace(path)
    return parse_month(path.read_bytes())


def closed_candles(api_base, symbol, start=None, limit=1000):
    """Kapanmış mumlar. Her zaman açık olan son mum atılır."""
    q = {"symbol": symbol, "interval": "1m", "limit": limit}
    if start is not None:
        q["startTime"] = start
    server = json.loads(_get(f"{api_base}/api/v3/time"))["serverTime"]
    rows = json.loads(_get(f"{api_base}/api/v3/klines?{urllib.parse.urlencode(q)}"))
    return [(int(r[0]), *map(float, r[1:5])) for r in rows
            if int(r[0]) + MINUTE <= server]
