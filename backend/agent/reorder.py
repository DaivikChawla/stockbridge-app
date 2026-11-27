"""The weekly reorder suggestion for one shop (prompt 15, PRD journey j). Pure: reads the twin, no I/O.

For each item the shop sells: target cover = the days to the van after next plus a week; need = rate × target −
stock. Fill it first from stock other shops on the route are returning (take-back lots that would expire
unsold there, nearest shop first: cheaper trips, less waste), then from fresh stock. Lines are kept in order
of the lowest days of cover and trimmed to the owner's weekly budget. Every line says why.
"""
from __future__ import annotations

import math
from dataclasses import dataclass

from twin.twin import RouteTwin


@dataclass
class Line:
    item_id: str
    name: str
    qty: int
    unit_price: int  # rupees
    source: str  # "take_back" | "fresh"
    lot_id: str | None
    days_of_cover: float | None
    reason: str

    @property
    def amount(self) -> int:
        return self.qty * self.unit_price


def _dist(twin: RouteTwin, a: str, b: str) -> float:
    sa, sb = twin.shops[a], twin.shops[b]
    return math.hypot(sa.x - sb.x, sa.y - sb.y)


def suggest(twin: RouteTwin, shop_id: str, budget_left: int, days_to_van: int, week_days: int = 7) -> list[Line]:
    target = days_to_van + week_days
    items = sorted({i for (s, i) in twin.rates if s == shop_id and twin.rate(s, i) > 0},
                   key=lambda i: (twin.days_of_cover(shop_id, i), i))
    take_back = [r for r in twin.at_risk() if r["mode"] == "take_back" and r["shop_id"] != shop_id
                 and not r["lot_id"].startswith("in:")]
    lines: list[Line] = []
    left = max(0, budget_left)
    for item in items:
        rate = twin.rate(shop_id, item)
        stock = twin.stock(shop_id, item)
        need = math.ceil(rate * target - stock)
        if need <= 0:
            continue
        cover = twin.days_of_cover(shop_id, item)
        cover_s = None if math.isinf(cover) else round(cover, 1)
        it = twin.items[item]
        why = f"{stock} in stock, you sell about {rate * 7:.0f} a week: {cover_s if cover_s is not None else 0:g} days of cover."
        for r in sorted((r for r in take_back if r["item_id"] == item), key=lambda r: _dist(twin, shop_id, r["shop_id"])):
            sell_days = r["days_to_expiry"] - days_to_van
            room = max(0, math.floor(rate * sell_days - stock))  # it must sell here before it expires
            q = min(need, r["unsold"], room, left // max(1, it.unit_cost))
            if q <= 0:
                continue
            lines.append(Line(item, it.label, q, it.unit_cost, "take_back", r["lot_id"], cover_s,
                              why + " From stock a nearby shop is returning, which sells here before expiry."))
            r["unsold"] -= q
            need -= q
            stock += q
            left -= q * it.unit_cost
        q = min(need, left // max(1, it.unit_cost))
        if q > 0:
            lines.append(Line(item, it.label, q, it.unit_cost, "fresh", None, cover_s, why))
            left -= q * it.unit_cost
    return lines
