import argparse
import csv
import json
import sys
import time
import tomllib
from dataclasses import asdict, replace
from datetime import datetime, timezone
from pathlib import Path

from .data import MINUTE, closed_candles, load_month, month_range
from .engine import Config, Grid


def when(ts):
    return datetime.fromtimestamp(ts / 1000, timezone.utc).strftime("%Y-%m-%d %H:%M")


def summary(g):
    cap = g.cfg.capital
    held = g.held
    open_pnl = sum(x["qty"] * g.price - x["cost"] for x in held)
    print(f"Fiyat              : {g.price:,.2f}")
    print(f"Toplam değer       : {g.equity:,.4f} USDT ({g.equity / cap - 1:+.3%})")
    print(f"Kârlı satış        : {g.wins} adet")
    print(f"Gerçekleşen K/Z    : {g.realized:+,.4f} USDT")
    print(f"Açık pozisyon      : {len(held)}/{len(g.cells)} kademe, K/Z {open_pnl:+,.4f} USDT")
    print(f"Ödenen komisyon    : {g.fees:,.4f} USDT")
    if g.halted:
        print("DURUM              : STOP-LOSS çalıştı, bot durdu")


def backtest(cfg, args):
    grid = first = halted_at = None
    peak = cfg.capital
    dd = 0.0
    for month in month_range(args.start, args.end):
        for k in load_month(cfg.symbol, month):
            if grid is None:
                first = k
                grid = Grid(cfg, k[1])
            grid.candle(*k)
            last = k
            eq = grid.equity
            peak = max(peak, eq)
            dd = max(dd, 1 - eq / peak)
            if grid.halted and halted_at is None:
                halted_at = k[0]
        if grid:
            grid.events.clear()
    if grid is None:
        raise ValueError("Bu aralıkta veri yok")
    print(f"{cfg.symbol}  {when(first[0])} → {when(last[0])} (UTC)")
    summary(grid)
    if halted_at:
        print(f"Durma zamanı       : {when(halted_at)}")
    print(f"En büyük düşüş     : {dd:.2%}")
    print(f"Al-ve-tut getirisi : {last[4] / first[1] - 1:+.2%}")


def save(path, state):
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(".tmp")
    tmp.write_text(json.dumps(state, indent=1))
    tmp.replace(path)


def load(path, cfg):
    s = json.loads(path.read_text())
    if s["config"] != asdict(cfg):
        raise ValueError(f"Ayarlar değişmiş. Eski ayarlara dön ya da sıfırdan "
                         f"başlamak için {path} dosyasını sil.")
    return s["last_ts"], Grid.from_dict(cfg, s["grid"])


def paper(cfg, args):
    path = Path("state") / f"{cfg.symbol}.json"
    log = path.with_suffix(".csv")
    if path.exists():
        last_ts, grid = load(path, cfg)
        print(f"Kaldığı yerden devam: {when(last_ts)} UTC")
    else:
        k = closed_candles(cfg.api_base, cfg.symbol, limit=2)[-1]
        last_ts, grid = k[0], Grid(cfg, k[4])
        save(path, {"config": asdict(cfg), "last_ts": last_ts, "grid": grid.to_dict()})
        print(f"Sanal işlem başladı: {cfg.symbol} @ {k[4]:,.2f}")
    print("Gerçek emir GÖNDERİLMEZ. Durdurmak için Ctrl+C.")
    while not grid.halted:
        try:
            candles = closed_candles(cfg.api_base, cfg.symbol, last_ts + MINUTE)
        except (OSError, ValueError) as e:
            print(f"Veri alınamadı, tekrar denenecek: {e}", file=sys.stderr)
            candles = []
        for k in candles:
            grid.candle(*k)
            last_ts = k[0]
        if candles:
            save(path, {"config": asdict(cfg), "last_ts": last_ts, "grid": grid.to_dict()})
        if grid.events:
            with log.open("a", newline="") as f:
                csv.writer(f).writerows((when(e[0]), *e[1:]) for e in grid.events)
            for ts, side, price, qty, profit in grid.events:
                pnl = "" if side == "AL" else f"  net {profit:+.4f} USDT"
                print(f"{when(ts)}  {side:4} {qty:.8f} @ {price:,.2f}{pnl}", flush=True)
            grid.events.clear()
        if args.once:
            break
        if len(candles) < 900:  # geride değilsek bekle
            time.sleep(10)
    summary(grid)


def status(cfg, args):
    path = Path("state") / f"{cfg.symbol}.json"
    if not path.exists():
        raise ValueError("Kayıtlı sanal işlem yok; önce 'paper' çalıştır")
    last_ts, grid = load(path, cfg)
    print(f"Son mum            : {when(last_ts)} UTC")
    summary(grid)


def main():
    p = argparse.ArgumentParser(prog="gridbot")
    p.add_argument("--config", default="config.toml")
    sub = p.add_subparsers(required=True)
    b = sub.add_parser("backtest", help="geçmiş veride test")
    b.add_argument("start", help="YYYY-AA")
    b.add_argument("end", help="YYYY-AA")
    b.add_argument("--maker-fee", type=float, help="ayardaki komisyonu geçici olarak değiştir")
    b.set_defaults(fn=backtest)
    q = sub.add_parser("paper", help="canlı fiyatla sanal işlem")
    q.add_argument("--once", action="store_true", help="bir kez güncelle ve çık")
    q.set_defaults(fn=paper)
    sub.add_parser("status", help="sanal işlemin durumu").set_defaults(fn=status)
    args = p.parse_args()
    try:
        cfg = Config(**tomllib.loads(Path(args.config).read_text(encoding="utf-8")))
        if getattr(args, "maker_fee", None) is not None:
            cfg = replace(cfg, maker_fee=args.maker_fee)
        args.fn(cfg, args)
    except KeyboardInterrupt:
        print("\nDurduruldu; durum kaydedildi.")
    except (OSError, ValueError, TypeError) as e:
        sys.exit(f"Hata: {e}")


if __name__ == "__main__":
    main()
