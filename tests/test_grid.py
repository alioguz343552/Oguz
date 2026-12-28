import json
import unittest
from dataclasses import replace

from gridbot.data import month_range
from gridbot.engine import Config, Grid

CFG = Config(symbol="X", capital=1000, levels=10, range_down=0.1, profit_target=0.005,
             stop_loss=0.05, maker_fee=0.0, taker_fee=0.001, slippage=0.0,
             tick_size=0.0001, step_size=0.0001, min_notional=5, api_base="")


class GridTest(unittest.TestCase):
    def test_sells_at_half_cent_net(self):
        for fee in (0.0, 0.001):
            with self.subTest(fee=fee):
                g = Grid(replace(CFG, maker_fee=fee), 100)
                g.move(98.9)
                self.assertEqual(len(g.held), 1)
                target = g.held[0]["target"]
                g.move(target)  # değmek yetmez
                self.assertEqual(g.wins, 0)
                g.move(target + 0.001)
                self.assertEqual(g.wins, 1)
                self.assertGreaterEqual(g.realized, 0.005 - 1e-9)
                self.assertLess(g.realized, 0.006)
                self.assertAlmostEqual(g.equity, 1000 + g.realized)

    def test_rebuys_after_sale(self):
        g = Grid(CFG, 100)
        for _ in range(3):
            g.move(98.9)
            g.move(99.1)
        self.assertEqual(g.wins, 3)

    def test_stop_sells_everything_and_halts(self):
        g = Grid(CFG, 100)
        g.move(50)
        self.assertTrue(g.halted)
        self.assertFalse(g.held)
        self.assertAlmostEqual(g.events[-1][2], 90 * 0.95)
        self.assertAlmostEqual(g.cash, 1000 + g.realized)
        self.assertLess(g.realized, 0)
        g.move(120)
        self.assertEqual(g.equity, g.cash)

    def test_gap_stop_fills_at_open(self):
        g = Grid(CFG, 100)
        g.move(50, gap=True)
        self.assertEqual(g.events[-1][2], 50)

    def test_grid_follows_price_up_only_when_flat(self):
        g = Grid(CFG, 100)
        g.move(110)
        self.assertEqual(g.anchor, 110)
        g.move(108)
        self.assertTrue(g.held)
        self.assertEqual(g.anchor, 110)

    def test_state_roundtrip(self):
        a = Grid(CFG, 100)
        a.move(97.5)
        b = Grid.from_dict(CFG, json.loads(json.dumps(a.to_dict())))
        for p in (99, 95, 101, 104, 102):
            a.move(p)
            b.move(p)
        self.assertEqual(a.to_dict(), b.to_dict())

    def test_bad_config(self):
        for bad in ({"levels": 500}, {"profit_target": 0}, {"stop_loss": 1.5},
                    {"maker_fee": -1}, {"capital": float("nan")}):
            with self.subTest(bad), self.assertRaises(ValueError):
                replace(CFG, **bad)

    def test_months(self):
        self.assertEqual(list(month_range("2025-11", "2026-02")),
                         ["2025-11", "2025-12", "2026-01", "2026-02"])
        with self.assertRaises(ValueError):
            list(month_range("2026-13", "2026-14"))


if __name__ == "__main__":
    unittest.main()
