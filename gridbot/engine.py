"""Grid motoru. Backtest ve sanal işlem aynı kodu kullanır.

Fiyat bir kademenin altına inince o kademeden alınır; pozisyon, komisyon
sonrası net `profit_target` kâra ulaşınca limit fiyattan satılır.
"""
import math
from dataclasses import dataclass, fields


@dataclass(frozen=True)
class Config:
    symbol: str
    capital: float
    levels: int
    range_down: float
    profit_target: float
    stop_loss: float
    maker_fee: float
    taker_fee: float
    slippage: float
    tick_size: float
    step_size: float
    min_notional: float
    api_base: str

    def __post_init__(self):
        for f in fields(self):
            v = getattr(self, f.name)
            if isinstance(v, (int, float)) and not math.isfinite(v):
                raise ValueError(f"{f.name} sonlu bir sayı olmalı")
        if not isinstance(self.levels, int) or self.levels < 1:
            raise ValueError("levels en az 1 olan bir tam sayı olmalı")
        for name in ("capital", "profit_target", "tick_size", "step_size"):
            if getattr(self, name) <= 0:
                raise ValueError(f"{name} sıfırdan büyük olmalı")
        for name in ("range_down", "stop_loss"):
            if not 0 < getattr(self, name) < 1:
                raise ValueError(f"{name} 0 ile 1 arasında olmalı")
        for name in ("maker_fee", "taker_fee", "slippage"):
            if not 0 <= getattr(self, name) < 0.1:
                raise ValueError(f"{name} 0 ile 0.1 arasında olmalı")
        if self.capital / self.levels < self.min_notional:
            raise ValueError("Kademe başına tutar min_notional altında: "
                             "capital'i artır veya levels'ı azalt")


def floor_to(x, step):
    return round(math.floor(x / step + 1e-9) * step, 10)


def ceil_to(x, step):
    return round(math.ceil(x / step - 1e-9) * step, 10)


class Grid:
    def __init__(self, cfg, price):
        self.cfg = cfg
        self.cash = cfg.capital
        self.fees = 0.0
        self.realized = 0.0
        self.wins = 0
        self.halted = False
        self.price = price
        self.events = []  # son işlemler; çağıran okuyup temizler
        self._place(price)

    def _place(self, anchor):
        """Boştayken kademeleri verilen fiyatın altına (yeniden) dizer."""
        c = self.cfg
        self.anchor = anchor
        self.cells = []
        for i in range(1, c.levels + 1):
            level = floor_to(anchor * (1 - c.range_down * i / c.levels), c.tick_size)
            qty = floor_to(c.capital / c.levels / (level * (1 + c.maker_fee)),
                           c.step_size) if level > 0 else 0
            if qty <= 0 or qty * level < c.min_notional:
                raise ValueError("Emir miktarı borsa alt sınırının altında: "
                                 "capital'i artır veya levels'ı azalt")
            # qty*hedef*(1-komisyon) - maliyet = profit_target
            cost = qty * level * (1 + c.maker_fee)
            target = ceil_to((cost + c.profit_target) / (qty * (1 - c.maker_fee)),
                             c.tick_size)
            self.cells.append({"level": level, "qty": qty, "cost": cost,
                               "target": target, "held": False})
        self.stop = self.cells[-1]["level"] * (1 - c.stop_loss)
        self._refresh()

    def _refresh(self):
        self._next_buy = max((x["level"] for x in self.cells if not x["held"]),
                             default=-math.inf)
        self._next_sell = min((x["target"] for x in self.cells if x["held"]),
                              default=math.inf)
        self._recentre = (math.inf if any(x["held"] for x in self.cells) else
                          self.anchor * (1 + self.cfg.range_down / self.cfg.levels))

    @property
    def held(self):
        return [x for x in self.cells if x["held"]]

    @property
    def equity(self):
        return self.cash + sum(x["qty"] for x in self.held) * self.price

    def _sell(self, cell, price, fee_rate, side, ts):
        gross = cell["qty"] * price
        fee = gross * fee_rate
        profit = gross - fee - cell["cost"]
        self.cash += gross - fee
        self.fees += fee
        self.realized += profit
        cell["held"] = False
        self.events.append((ts, side, price, cell["qty"], profit))

    def move(self, to, ts=0, gap=False):
        """Fiyatı `to` değerine taşır, geçilen emirleri gerçekleştirir.

        Emir ancak fiyat seviyeyi GEÇERSE dolar (değmesi yetmez): sırada
        beklerken dolmama ihtimaline karşı temkinli varsayım.
        """
        if self.halted:
            return
        c = self.cfg
        self.price = to
        if to < self._next_buy:
            for x in self.cells:
                # Zarar kesmeler sermayeyi azaltmış olabilir; eksi bakiye yok.
                if not x["held"] and to < x["level"] and self.cash >= x["cost"] - 1e-9:
                    x["held"] = True
                    self.cash -= x["cost"]
                    self.fees += x["cost"] - x["qty"] * x["level"]
                    self.events.append((ts, "AL", x["level"], x["qty"], 0.0))
            self._refresh()
        if to <= self.stop:
            fill = (to if gap else self.stop) * (1 - c.slippage)
            for x in self.held:
                self._sell(x, fill, c.taker_fee, "STOP", ts)
            self.halted = True
        elif to > self._next_sell:
            for x in self.held:
                if to > x["target"]:
                    self._sell(x, x["target"], c.maker_fee, "SAT", ts)
                    self.wins += 1
            self._refresh()
        if not self.halted and to > self._recentre:
            self._place(to)

    def candle(self, ts, o, h, l, c):
        """Mum içi sıra bilinmez: yeşilde O-L-H-C, kırmızıda O-H-L-C varsayılır."""
        self.move(o, ts, gap=True)
        for p in ((l, h, c) if c >= o else (h, l, c)):
            self.move(p, ts)

    def to_dict(self):
        return {k: v for k, v in vars(self).items()
                if not k.startswith("_") and k not in ("cfg", "events")}

    @classmethod
    def from_dict(cls, cfg, d):
        g = cls.__new__(cls)
        g.cfg, g.events = cfg, []
        vars(g).update(d)
        g._refresh()
        return g
