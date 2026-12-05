"""What-if on the route twin: what would expire without and with the agent, under a scenario (prompt 29).

Pure and in memory: it takes the twin the agent plans with (`agent.service.load_route_twin`), changes deep copies
and never writes. It uses the same twin arithmetic and the same CP-SAT planner as the agent, so it is as good as the
agent's own forecast and no better: **indicative**.

Scenario:
- demand: every selling rate times (1 + pct / 100);
- delay: the van comes `delay_days` later, so `policy.lead_days` grows and more lots become too late to move;
- a closed shop: it sells nothing, takes nothing and the van can't pick up there (its rates are 0).

Per real lot that won't sell before it expires (expiry within the policy horizon), in units:
- `without`: still on the shelf at expiry if nothing moves from today (not even moves already approved);
- with the agent (assumes every owner says yes):
  - `moved`: units already approved to leave plus the planner's moves, less what a receiver would still not sell
    once the van brings it;
  - `approved`: the part of `moved` already approved before this dry run; `simulated_approved`: the part of that
    resting on a Simulated yes (the dashboard's demo panel, issue #60), so the page can label it (AGENTS.md §5);
  - `claimed`: too late to move (or expired): the agent would draft a brand claim; the stock still expires;
  - `lost`: the rest, expiring with nothing done.
  `moved + claimed + lost == without` for every lot.
"""
from __future__ import annotations

import copy
import time
from dataclasses import dataclass, field

from planner.planner import plan
from twin.twin import RouteTwin


@dataclass(frozen=True)
class Scenario:
    demand_pct: int = 0
    delay_days: int = 0
    closed_shop_id: str | None = None


@dataclass
class LotOutcome:
    lot_id: str
    shop_id: str
    item_id: str
    batch: str
    days_to_expiry: int
    without: int
    moved: int = 0
    claimed: int = 0
    lost: int = 0
    approved: int = 0  # of `moved`: already approved to leave before this dry run
    simulated_approved: int = 0  # of `approved`: resting on a Simulated yes
    receivers: dict[str, int] = field(default_factory=dict)  # shop id -> units the planner sends there


@dataclass
class WhatIf:
    lots: list[LotOutcome]
    solve_ms: int


def _virtual(lot_id: str) -> bool:
    return lot_id.startswith("in:")  # stock already approved to arrive at a receiver (agent.service)


def scenario_twin(twin: RouteTwin, sc: Scenario) -> RouteTwin:
    t = copy.deepcopy(twin)
    factor = max(0.0, 1 + sc.demand_pct / 100)
    t.rates = {k: (0.0 if k[0] == sc.closed_shop_id else v * factor) for k, v in t.rates.items()}
    t.policy.lead_days += max(0, sc.delay_days)
    return t


def what_if(twin: RouteTwin, sc: Scenario, excluded: set[tuple[str, str]] | None = None,
            caps: dict[tuple[str, str], int] | None = None,
            simulated_reserved: dict[str, int] | None = None) -> WhatIf:
    """`twin`: as the agent loads it (`load_route_twin`: real lots plus virtual lots for stock on its way).
    `excluded` and `caps`: the shops' remembered noes and "only N" (the agent's long-term memory).
    `simulated_reserved`: lot id -> units of its reservation approved on a Simulated yes. Where a lot holds both real
    and Simulated reservations, the credit counts as Simulated first, so the label never undercounts."""
    sim = simulated_reserved or {}
    t = scenario_twin(twin, sc)
    horizon = t.policy.horizon_days

    # Without: nothing moves from today, not even what is already approved, so no stock is on its way.
    bare = copy.deepcopy(t)
    bare.lots = [lt for lt in bare.lots if not _virtual(lt.id)]
    out: dict[str, LotOutcome] = {}
    for lot in bare.lots:
        dte = lot.days_to_expiry(bare.today)
        if lot.qty <= 0 or dte > horizon:
            continue
        unsold = bare.unsold_before_expiry(lot)
        if unsold > 0:
            # Already approved to leave: it counts only if the van can still pick it up (the shop is open) and it
            # reaches the receiver with the policy's selling days left (a late van can make it too late).
            ships = lot.shop_id != sc.closed_shop_id and dte - t.policy.lead_days >= t.policy.min_sell_days
            approved = min(lot.reserved_qty, unsold) if ships else 0
            out[lot.id] = LotOutcome(lot.id, lot.shop_id, lot.item_id, lot.batch, dte, without=unsold,
                                     moved=approved, approved=approved,
                                     simulated_approved=min(max(0, sim.get(lot.id, 0)), approved))

    # With the agent: what it would plan now, on the twin it plans with (stock on its way included).
    risk = [r for r in t.at_risk() if not _virtual(r["lot_id"]) and r["lot_id"] in out
            and not (r["shop_id"] == sc.closed_shop_id and r["mode"] in ("take_back", "clearance"))]  # no pick-up
    started = time.perf_counter()
    moves, refusals = plan(t, excluded=excluded, caps=caps, lots=risk)
    solve_ms = round((time.perf_counter() - started) * 1000)

    for r in refusals:  # too late to move: the agent would draft a brand claim; the stock still expires
        o = out[r["lot_id"]]
        o.claimed = max(0, min(r["unsold"], o.without - o.moved))

    after = copy.deepcopy(t)
    children: list[tuple[str, str, str]] = []  # (origin lot id, receiver shop id, the receiver's new lot id)
    for m in moves:
        o = out[m.lot_id]
        q = min(m.qty, o.without - o.moved - o.claimed)
        if q <= 0:
            continue
        o.moved += q
        o.receivers[m.to_shop] = o.receivers.get(m.to_shop, 0) + q
        child = after.move_units(m.lot_id, m.to_shop, q)
        child.expiry_day -= after.policy.lead_days  # it reaches the shelf on the van day: fewer days to sell
        children.append((m.lot_id, m.to_shop, child.id))
    by_id = {lt.id: lt for lt in after.lots}
    for origin, to_shop, child in children:  # a receiver that still would not sell some of it: that part is lost
        left = after.unsold_before_expiry(by_id[child])
        if left > 0:
            o = out[origin]
            back = min(left, o.receivers[to_shop])
            o.moved -= back
            o.receivers[to_shop] -= back
            if o.receivers[to_shop] <= 0:
                del o.receivers[to_shop]
    for o in out.values():
        o.lost = o.without - o.moved - o.claimed
    lots = sorted(out.values(), key=lambda o: (o.days_to_expiry, -o.without, o.lot_id))
    return WhatIf(lots=lots, solve_ms=solve_ms)
