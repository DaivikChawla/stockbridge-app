"""The planner stays under 2 s for a big route: 40 shops × 200 at-risk lots (prompt 15, item 8).

The route is synthetic and seeded, so the run is the same every time. Measured on the dev Mac and in CI; the
PR reports both numbers.
"""
from __future__ import annotations

import random
import time

from app.seed.catalogue import BY_ID
from planner.planner import plan
from twin.twin import Lot, RouteTwin, Shop

LIMIT_S = 2.0


def big_route(shops: int = 40, lots: int = 200, seed: int = 7) -> RouteTwin:
    rnd = random.Random(seed)
    items = sorted(BY_ID)
    sh = {f"s{i}": Shop(f"s{i}", f"Shop {i}", rnd.uniform(0, 12), rnd.uniform(0, 12), rnd.choice([4000, 6000, 9000]))
          for i in range(shops)}
    rates = {(s, it): round(rnd.uniform(0.05, 2.0), 2) for s in sh for it in items if rnd.random() < 0.6}
    lot_rows = []
    for k in range(lots):
        s = rnd.choice(list(sh))
        it = rnd.choice(items)
        rates.setdefault((s, it), 0.05)
        lot_rows.append(Lot(f"L{k}", s, it, f"B{k}", rnd.randint(8, 40), rnd.randint(12, 80)))
    return RouteTwin("Synthetic benchmark route", (0.0, 0.0), sh, lot_rows, rates)


def test_cp_sat_plans_40_shops_200_lots_under_two_seconds():
    twin = big_route()
    risk = twin.at_risk()
    assert len(risk) >= 100  # most lots are at risk, so the model is big
    t = time.perf_counter()
    moves, _ = plan(twin, lots=risk)
    took = time.perf_counter() - t
    print(f"planner: {len(risk)} at-risk lots, {len(moves)} moves, {took:.2f} s")
    assert moves
    assert took < LIMIT_S, f"planner took {took:.2f} s"
    spend: dict[str, int] = {}
    for m in moves:
        spend[m.to_shop] = spend.get(m.to_shop, 0) + m.qty * m.unit_price
    assert all(v <= twin.shops[s].budget_left for s, v in spend.items())
