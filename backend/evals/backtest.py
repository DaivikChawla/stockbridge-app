"""Backtest on SYNTHETIC routes. Does the agent cut expired stock?

Every number here comes from simulated data, not from real shops. The point is to test the
agent's logic end to end under messy conditions, not to claim real-world savings.

Two worlds (`--world`):

**legacy** (the default; 40 shops, 90 days, 5 seeds; the "Agent backtest" section of REPORT.md):
- Each shop sells each item at its own true daily rate (Poisson demand). Some shops don't stock some items.
- The distributor restocks weekly in whole cases (24 biscuits, 6 health drinks...). Slow shops end up
  holding a full case they can't finish: that's how stock gets stranded in real life.
- The shop app has captured 28 days of sales before day 0; the twin's rate is the last 28 days.
- Opening stock and restocks arrive part-aged (distributor stock is 20-50% through its shelf life).
- The agent only acts on lots expiring within 90 days.
- On day 30, demand shifts: about 15% of shop-items drop by 60% and 10% rise by 80% (a school closes,
  a competitor opens). The twin only sees this through captured sales (rolling average).
Its baseline loses about 0.6% of sales to expiry and each shop buys about ₹120 a day at cost: far
smaller than a real distributor. Its numbers are kept unchanged (tests pin seed 1).

**calibrated** (the "Calibrated distributor backtest" section; run with
`--world calibrated --shops 200 --days 365 --seeds N`). The same mechanics, with world parameters
changed so the no-agent baseline loses about 1.5-3% of distributor sales to expiry (the industry
estimate in docs/research/MARKET.md section 2, a vendor claim) and each shop buys a realistic amount
(₹15 Cr / 200 shops = ₹7.5 lakh a year, about ₹2,050 a day). The result is never scaled; only these
inputs change, each for a stated reason (see CALIBRATED below and the calibration log in REPORT.md):
- Catalogue breadth: a real distributor carries hundreds of SKUs and a kirana buys dozens of them.
  The 17 real non-bakery items each get synthetic stand-in SKUs of the same category, price, cost and
  case size (other flavours and brands); shelf life is spread around the real item's. Labelled synthetic.
- Share of slow shop-items: selling rates are more spread out (log-normal sigma), giving the long tail
  of slow SKUs every kirana has. Those are the ones where one case outlasts its shelf life.
- Restock: the salesman tops up when cover falls below `reorder_days` and orders `cover_days` of
  cover, always in whole cases (as in legacy, with parameters stated).
- Freshness on arrival: a wider spread (distributor stock 15-55% through its shelf life).
- Demand shifts through the year: on days 30, 120, 210 and 300 each shop-item's demand is re-drawn
  (15% drop by 60%, 10% rise by 80%, the rest back to normal), not only once.
- A 91-day burn-in (13 route weeks, no agent, not counted) so the measured year starts from a
  settled state, not from made-up opening stock. Both policies share it exactly.
- A distributor of N shops runs as ceil(N / route_shops) routes of 33-34 shops, each with its own twin
  and agent, as in the product (the planner works per route).

Two policies on the same seeded world:
- baseline: no movement between shops; stock that expires is written off.
- stockbridge: every route day the agent runs one cycle. The in-memory agent (agent/agent.py) is run with the
  database agent's memory and expiry rules re-implemented here (app/agent/service.py is not called):
  - a fresh cycle each route day, at most MAX_ROUNDS re-plans, the same CP-SAT planner;
  - long-term memory carried between cycles: a receiver that says no is not offered that item for
    DECLINE_MEMORY_DAYS; one that takes only some is offered at most that many for the same days;
  - recovery: a request nobody answers by the deadline expires and counts as a no for that cycle only
    (no long-term memory, as in the service).
  Simulated owners: holders agree 90%, say no 5%, don't answer 5%; receivers accept 70%, accept half 15%,
  say no 10%, don't answer 5%. Each week's budget resets.

Measures: distributor sales = units delivered on restocks x unit cost (sell-in, the basis of "% of sales");
expired stock at unit cost; the clearance markdown (moved on clearance x (cost - clearance price)), so net
saved = expiry avoided - markdown.

What it does not cover: the database, the API and the messages themselves (tests/test_agent_cycle.py covers
those on Postgres). This runs the same planner and rules on the pure twin so a year of 200 shops takes minutes.

Usage:
  python -m evals.backtest                         # legacy 40 x 90 x 5, writes results/backtest.json
  python -m evals.backtest --world calibrated --shops 200 --days 365 --seeds 10 --jobs 6
                                                   # writes results/backtest_calibrated.json
"""
from __future__ import annotations

import argparse
import json
import math
import random
import resource
import subprocess
import time
from concurrent.futures import ProcessPoolExecutor
from dataclasses import asdict, dataclass, field, replace
from pathlib import Path
from unittest import mock

from agent.agent import Request, RouteAgent
from agent.rules import DECLINE_MEMORY_DAYS, MAX_ROUNDS
from app.seed.catalogue import BY_ID, ITEMS, Item
from planner import planner as planner_mod
from twin.twin import Lot, Policy, RouteTwin, Shop

CASE = {"biscuits": 24, "home care": 24, "noodles": 24, "health drinks": 6, "staples": 10, "personal care": 12,
        "snacks": 24, "chocolates": 24, "spreads": 6}
ITEMSET = [it for it in ITEMS if it.category != "bakery"]
DAYS, N_SHOPS, ROUTE_EVERY, WARMUP = 90, 40, 7, 28
FEE_PER_SHOP_MONTH = 150  # docs/research/MARKET.md section 4: ₹150 per active shop per month
BENCH_SALES_PER_SHOP_YEAR = 15_00_00_000 // 200  # ₹15 Cr distributor, 200 shops (MARKET.md line 70)


@dataclass(frozen=True)
class World:
    """The parameters of a synthetic world. `legacy` reproduces the original backtest exactly."""
    name: str
    variants: int = 1  # SKUs per real item (1 = the 17 real items only)
    stock_p: float = 0.55  # chance a shop stocks a SKU
    base_rate: dict = field(default_factory=lambda: {"health drinks": 0.15, "spreads": 0.12, "personal care": 0.3,
                                                     "staples": 0.5})
    other_rate: float = 1.2  # units/day at a median shop, every other category
    rate_sigma: float = 0.8  # log-normal spread of selling rates across shop-items
    shelf_spread: tuple[float, float] = (1.0, 1.0)  # synthetic SKU shelf life = real x U(lo, hi)
    fresh: tuple[float, float] = (0.5, 0.8)  # share of shelf life left when a restock arrives
    # Simulated owners. give: (no answer below, yes below, else no); take: (no answer, yes, half, else no).
    give_answers: tuple[float, float] = (0.05, 0.95)
    take_answers: tuple[float, float, float] = (0.05, 0.75, 0.90)
    reorder_days: float = 10  # restock when stock is below this many days of (observed) sales
    cover_days: float = 21  # and order this many days of cover, in whole cases (at least one)
    shift_days: tuple[int, ...] = (30,)  # days demand is re-drawn
    burn_in: int = 0  # days simulated before the measured period (no agent, not counted)
    route_shops: int = 40  # most shops on one route


LEGACY = World("legacy")
# Chosen on the no-agent baseline only; every candidate tried is in REPORT.md ("Calibration log").
CALIBRATED = World(
    "calibrated", variants=12, stock_p=0.5,
    base_rate={"health drinks": 0.08, "spreads": 0.06, "personal care": 0.15, "staples": 0.25},
    other_rate=0.6, rate_sigma=1.2, shelf_spread=(0.6, 1.2), fresh=(0.45, 0.85),
    reorder_days=10, cover_days=21, shift_days=(30, 120, 210, 300), burn_in=91, route_shops=34,
)
# Sensitivity: the first guess (the real items' selling rates, 8 SKUs per item). Its no-agent expiry is about 0.5% of
# sales, well under the industry estimate, so it shows what the agent saves where expiry is low.
CONSERVATIVE = replace(CALIBRATED, name="conservative", variants=8, other_rate=1.2,
                       base_rate={"health drinks": 0.15, "spreads": 0.12, "personal care": 0.3, "staples": 0.5})
WORLDS = {"legacy": LEGACY, "calibrated": CALIBRATED, "conservative": CONSERVATIVE}

# How CALIBRATED was chosen: no-agent runs only (one 34-shop route, 365 days, seeds 1-4), each a set of
# `--set` overrides on top of CALIBRATED. `--calibration-log` re-runs them into results/backtest_calibration_log.json.
_FIRST = ["variants=8", "other_rate=1.2",
          'base_rate={"health drinks": 0.15, "spreads": 0.12, "personal care": 0.3, "staples": 0.5}']
_SLOW_RESTOCK = ["reorder_days=14", "cover_days=28"]
CALIBRATION_STEPS: list[tuple[str, list[str]]] = [
    ("First guess: 8 SKUs per real item, the real items' selling rates", _FIRST),
    ("First guess, rates more spread out (sigma 1.5)", _FIRST + ["rate_sigma=1.5"]),
    ("First guess, restock below 14 days of cover and order 28", _FIRST + _SLOW_RESTOCK),
    ("First guess, 35-75% of shelf life left on arrival", _FIRST + ["fresh=[0.35, 0.75]"]),
    ("First guess, 12 SKUs per item, a shop stocks 40% of them", _FIRST + ["variants=12", "stock_p=0.4"]),
    ("Selling rate per SKU halved, 8 SKUs per item", ["variants=8"]),
    ("Rates halved, 8 SKUs, restock 14 / 28 days", ["variants=8"] + _SLOW_RESTOCK),
    ("Rates halved, 8 SKUs, restock 14 / 28 days, 35-75% on arrival",
     ["variants=8", "fresh=[0.35, 0.75]"] + _SLOW_RESTOCK),
    ("**Chosen:** rates halved, 12 SKUs per item", []),
    ("Rates halved, 12 SKUs, restock 14 / 28 days", _SLOW_RESTOCK),
    ("Rates halved, 12 SKUs, 40-80% on arrival", ["fresh=[0.4, 0.8]"]),
]


def poisson(rng: random.Random, lam: float) -> int:
    if lam <= 0:
        return 0
    l, k, p = math.exp(-lam), 0, 1.0
    while True:
        p *= rng.random()
        if p <= l:
            return k
        k += 1


class IndexedTwin(RouteTwin):
    """The product twin with lots indexed by (shop, item): the same answers, fast enough for a year of 200 shops.

    `stock` and `shop_lots` scan every lot in RouteTwin. Here the index is rebuilt whenever the lot list is
    replaced or grows (restocks, moves); quantities are read live, so FEFO order and totals are unchanged."""

    def _index(self) -> dict[tuple[str, str], list[Lot]]:
        d = self.__dict__
        if d.get("_ix_list") is not self.lots or d.get("_ix_n") != len(self.lots):
            ix: dict[tuple[str, str], list[Lot]] = {}
            for lot in self.lots:
                ix.setdefault((lot.shop_id, lot.item_id), []).append(lot)
            d["_ix"], d["_ix_list"], d["_ix_n"] = ix, self.lots, len(self.lots)
        return d["_ix"]

    def stock(self, shop_id: str, item_id: str) -> int:
        return sum(lot.qty for lot in self._index().get((shop_id, item_id), ()) if lot.qty > 0)

    def shop_lots(self, shop_id: str, item_id: str) -> list[Lot]:
        return sorted((lot for lot in self._index().get((shop_id, item_id), ()) if lot.qty > 0),
                      key=lambda lot: lot.expiry_day)


def catalogue(world: World) -> dict[str, Item]:
    """The distributor's catalogue: the real non-bakery items, plus synthetic stand-in SKUs when variants > 1.
    The same for every seed (a distributor's range doesn't change with the weather)."""
    items = {it.id: it for it in ITEMSET}
    rng = random.Random("catalogue")
    for it in ITEMSET:
        for v in range(1, world.variants):
            shelf = max(30, round(it.shelf_life_days * rng.uniform(*world.shelf_spread)))
            items[f"{it.id}~{v}"] = Item(f"{it.id}~{v}", f"{it.name} (synthetic SKU {v})", it.pack, it.price,
                                         it.category, shelf, it.unit_cost)
    return items


def build_world(seed: int, n_shops: int = N_SHOPS):
    """The legacy world, unchanged (same draws in the same order)."""
    rng = random.Random(seed)
    shops = {}
    for i in range(n_shops):
        sid = f"s{i:02d}"
        shops[sid] = Shop(sid, f"Shop {i + 1}", rng.uniform(0, 8), rng.uniform(0, 8), rng.choice([4000, 6000, 8000]))
    true_rate = {}
    for sid in shops:
        for it in ITEMSET:
            if rng.random() < 0.55:  # this shop stocks the item
                base = {"health drinks": 0.15, "spreads": 0.12, "personal care": 0.3, "staples": 0.5}.get(it.category, 1.2)
                true_rate[(sid, it.id)] = base * rng.lognormvariate(0, 0.8)
    shift = {}
    for k in true_rate:
        u = rng.random()
        shift[k] = 0.4 if u < 0.15 else (1.8 if u < 0.25 else 1.0)
    # Opening stock: one or two cases at random ages.
    lots, n = [], 0
    for (sid, iid), r in true_rate.items():
        it = BY_ID[iid]
        for _ in range(rng.choice([1, 1, 2])):
            n += 1
            age = rng.randint(0, int(it.shelf_life_days * 0.85))
            lots.append(Lot(f"O{n}", sid, iid, f"B{n:04d}", CASE[it.category], it.shelf_life_days - age))
    return shops, true_rate, shift, lots


def _shift(rng: random.Random) -> float:
    u = rng.random()
    return 0.4 if u < 0.15 else (1.8 if u < 0.25 else 1.0)


def build_calibrated(rng: random.Random, n_shops: int, world: World, items: dict[str, Item]):
    """A calibrated route: wider catalogue, more spread-out rates, demand re-drawn on every shift day,
    opening stock of one order's cover at a random age (the burn-in settles it)."""
    shops = {}
    for i in range(n_shops):
        sid = f"s{i:02d}"
        shops[sid] = Shop(sid, f"Shop {i + 1}", rng.uniform(0, 8), rng.uniform(0, 8), rng.choice([4000, 6000, 8000]))
    true_rate = {}
    for sid in shops:
        for it in items.values():
            if rng.random() < world.stock_p:
                true_rate[(sid, it.id)] = (world.base_rate.get(it.category, world.other_rate)
                                           * rng.lognormvariate(0, world.rate_sigma))
    shifts = [(world.burn_in + d, {k: _shift(rng) for k in true_rate}) for d in world.shift_days]
    # Opening stock: one ordinary order (cover in whole cases), as fresh as a restock, delivered 0-3 weeks ago.
    lots, n = [], 0
    for (sid, iid), r in true_rate.items():
        it = items[iid]
        case = CASE[it.category]
        n += 1
        qty = case * max(1, math.ceil(r * world.cover_days / case))
        left = int(it.shelf_life_days * rng.uniform(*world.fresh)) - rng.randint(0, 21)
        lots.append(Lot(f"O{n}", sid, iid, f"B{n:04d}", qty, left))
    return shops, true_rate, shifts, lots


def fresh(seed: int | str, day: int, key: tuple[str, str], lo: float = 0.5, hi: float = 0.8) -> float:
    """How fresh a restock is (share of shelf life left), drawn per (seed, day, shop, item).

    Its own stream, so the baseline and the agent see the same demand and the same restock ages
    (common random numbers): restocks happen at different times under the two policies.
    """
    return random.Random(f"{seed}:{day}:{key[0]}:{key[1]}").uniform(lo, hi)


class CycleAgent(RouteAgent):
    """One agent cycle, like an `agent_cycle` row: stops re-planning after MAX_ROUNDS.

    `auto_answer` here answers every request (RouteAgent's stops after 200, which a 34-shop route with a
    wide catalogue can pass); requests still pending at the end are counted as `left_pending`."""

    slow_rounds = 0  # plan rounds that took longer than the CP-SAT limit (the solver may have stopped early)

    def _plan_round(self) -> list[Request]:
        if self.round >= MAX_ROUNDS:
            return []
        t = time.perf_counter()
        out = super()._plan_round()
        if time.perf_counter() - t > planner_mod.SOLVE_LIMIT_S:
            self.slow_rounds += 1
        return out

    def auto_answer(self, decide) -> None:
        pending = [r for r in self.requests.values() if r.status == "pending"]
        guard = 0
        while pending and guard < 100_000:
            guard += 1
            r = pending.pop(0)
            if r.status != "pending":
                continue
            self.respond(r.id, decide(r))
            pending = [x for x in self.requests.values() if x.status == "pending"]


DET_LIMIT = 2.0  # CP-SAT deterministic-time budget per solve in the calibrated backtest


def _det_solver():
    """CP-SAT for the calibrated backtest: one worker and a deterministic time budget, so a run gives the same
    answer on any machine and under any load. The product keeps 8 workers and a 1.2 s wall-clock limit; with many
    routes solving at once that limit would cut solves short at random. Counts solves that stopped on the budget."""
    from ortools.sat.python import cp_model

    class DetSolver(cp_model.CpSolver):
        stopped_early = 0
        solves = 0

        def Solve(self, *args, **kwargs):  # noqa: N802 (OR-Tools' name)
            self.parameters.num_workers = 1
            self.parameters.max_time_in_seconds = 120.0  # a safety net only
            self.parameters.max_deterministic_time = DET_LIMIT
            status = super().Solve(*args, **kwargs)
            DetSolver.solves += 1
            DetSolver.stopped_early += int(status != cp_model.OPTIMAL)  # FEASIBLE, or UNKNOWN (greedy fallback)
            return status

    return DetSolver


class Memory:
    """Long-term shop memory as the service keeps it: (shop, item) -> (kind, value, until day)."""

    def __init__(self) -> None:
        self.rows: dict[tuple[str, str], tuple[str, int, int]] = {}
        self.created = 0

    def active(self, day: int) -> tuple[set[tuple[str, str]], dict[tuple[str, str], int]]:
        declined = {k for k, (kind, _, until) in self.rows.items() if kind == "decline" and until > day}
        caps = {k: v for k, (kind, v, until) in self.rows.items() if kind == "cap" and until > day}
        return declined, caps

    def learn(self, agent: RouteAgent, unanswered: set[str], day: int) -> None:
        for r in agent.requests.values():
            if r.kind != "take" or r.id in unanswered or r.status not in ("declined", "partial"):
                continue
            kind = "decline" if r.status == "declined" else "cap"
            self.rows[(r.shop_id, r.item_id)] = (kind, r.accepted_qty, day + DECLINE_MEMORY_DAYS)
            self.created += 1


def run(seed: int, use_agent: bool | str, world: World = LEGACY, route: int = 0, n_shops: int = N_SHOPS,
        days: int = DAYS) -> dict:
    """One route, one policy. Legacy route 0 keeps the original random streams, so 40 x 90 matches the old run.

    `use_agent` is True (Stockbridge), False (no agent) or one of COMPARE_POLICIES (see `--compare`)."""
    if world.name == "legacy" or not use_agent or planner_mod.cp_model is None:
        return _run(seed, use_agent, world, route, n_shops, days)
    solver = _det_solver()
    with mock.patch.object(planner_mod.cp_model, "CpSolver", solver):
        out = _run(seed, use_agent, world, route, n_shops, days)
    out["solves"], out["solves_stopped_early"] = solver.solves, solver.stopped_early
    return out


def _run(seed: int, use_agent: bool | str, world: World, route: int, n_shops: int, days: int) -> dict:
    policy = {True: "stockbridge", False: "baseline"}.get(use_agent, use_agent)  # type: ignore[arg-type]
    if policy not in ("baseline", "stockbridge", *COMPARE_POLICIES):
        raise ValueError(f"unknown policy {policy!r}")
    use_agent = policy in ("stockbridge", "no_memory", "always_yes")
    if world.name == "legacy":
        items = {it.id: it for it in ITEMSET}
        if route == 0:
            shops, true_rate, shift, lots = build_world(seed, n_shops)
            rng, owner, fkey = random.Random(seed * 1000 + 1), random.Random(seed * 7 + 3), seed
        else:
            shops, true_rate, shift, lots = build_world(seed * 1000 + route, n_shops)
            rng, owner = random.Random(f"demand:{seed}:{route}"), random.Random(f"owner:{seed}:{route}")
            fkey = f"{seed}r{route}"
        shifts = [(d, shift) for d in world.shift_days]
    else:
        items = catalogue(world)
        shops, true_rate, shifts, lots = build_calibrated(random.Random(f"world:{seed}:{route}"), n_shops, world, items)
        rng, owner = random.Random(f"demand:{seed}:{route}"), random.Random(f"owner:{seed}:{route}")
        fkey = f"{seed}r{route}"
    burn = world.burn_in
    twin = IndexedTwin("Synthetic route", (4.0, 4.0), shops, lots,
                       {k: 0.0 for k in true_rate}, policy=Policy(clearance_discount=0.6), items=dict(items))
    # Warm-up: the shop app has already captured 28 days of sales before day 0.
    history: dict[tuple[str, str], list[int]] = {k: [poisson(rng, r) for _ in range(WARMUP)] for k, r in true_rate.items()}
    for k, h in history.items():
        twin.rates[k] = sum(h) / len(h)
    memory = Memory()
    claimed: set[str] = set()
    out = {"expired_units": 0, "expired_value": 0, "lost_units": 0, "lost_value": 0, "stockout_days": 0,
           "sold_units": 0, "sold_value": 0, "sold_retail": 0, "delivered_units": 0, "delivered_value": 0,
           "moved_units": 0, "moves": 0, "takeback_units": 0, "clearance_units": 0, "markdown_value": 0,
           "claims": 0, "owner_requests": 0, "unanswered": 0, "left_pending": 0, "memory_rows": 0,
           "slow_plan_rounds": 0, "solves": 0, "solves_stopped_early": 0, "expired_opening_value": 0, "year_end_at_risk_value": 0, "year_end_stock_value": 0,
           "shops": n_shops, "shop_items": len(true_rate), "lot_seq": 0}
    unanswered: set[str] = set()
    mult = {k: 1.0 for k in true_rate}

    g_none, g_yes = world.give_answers
    t_none, t_yes, t_half = world.take_answers

    def decide(req) -> int:
        out["owner_requests"] += 1
        u = owner.random()
        if policy == "always_yes":  # an ideal case: every owner answers and says yes to everything
            return req.qty
        if req.kind == "give":
            if u < g_none:
                unanswered.add(req.id)
                return 0
            return req.qty if u < g_yes else 0
        if u < t_none:
            unanswered.add(req.id)
            return 0
        return req.qty if u < t_yes else (req.qty // 2 if u < t_half else 0)

    for day in range(burn + days):
        twin.today = day
        live = day >= burn  # measured (and the agent runs) only after the burn-in
        for d, m in shifts:
            if day == d:
                mult.update(m)
        # 1) Sales (true demand, FEFO). Rates the twin sees = last 28 days of captured sales.
        for k, r in true_rate.items():
            lam = r * mult[k]
            want = poisson(rng, lam)
            have = twin.stock(*k)
            sold = min(want, have)
            left = sold
            for lot in twin.shop_lots(*k):
                if lot.expiry_day <= day:
                    continue
                t = min(lot.qty, left)
                lot.qty -= t
                left -= t
                if not left:
                    break
            sold -= left
            if live:
                it = items[k[1]]
                out["sold_units"] += sold
                out["sold_value"] += sold * it.unit_cost
                out["sold_retail"] += sold * it.price
                lost = want - sold
                out["lost_units"] += lost
                out["lost_value"] += lost * it.price
                out["stockout_days"] += int(lost > 0)
            history[k].append(sold)
            h = history[k][-WARMUP:]
            twin.rates[k] = sum(h) / len(h)
        # 2) Write off anything that expires today.
        for lot in twin.lots:
            if lot.qty > 0 and lot.expiry_day <= day:
                if live:
                    out["expired_units"] += lot.qty
                    out["expired_value"] += lot.qty * items[lot.item_id].unit_cost
                    if lot.id.startswith("O"):  # opening stock (made up), not a restock the run delivered
                        out["expired_opening_value"] += lot.qty * items[lot.item_id].unit_cost
                lot.qty = 0
        twin.lots = [l for l in twin.lots if l.qty > 0]
        # 3) Route day: one agent cycle (stockbridge only), then the usual restock in whole cases.
        if day % ROUTE_EVERY == 0 and day > 0:
            for s in twin.shops.values():
                s.spent_this_week = 0
            if use_agent and live:
                unanswered.clear()  # request ids restart in each cycle
                agent = CycleAgent(twin)
                if policy != "no_memory":  # the ablation forgets every earlier no
                    agent.declined, agent.caps = memory.active(day)
                agent.documents = [{"type": "brand_claim", "lot_id": lid} for lid in claimed]
                agent.run_cycle()
                agent.auto_answer(decide)
                out["moves"] += len(agent.committed)
                out["moved_units"] += sum(c["qty"] for c in agent.committed)
                for c in agent.committed:
                    if c["mode"] == "clearance":
                        out["clearance_units"] += c["qty"]
                        out["markdown_value"] += c["qty"] * (items[c["item_id"]].unit_cost - c["unit_price"])
                    else:
                        out["takeback_units"] += c["qty"]
                out["slow_plan_rounds"] += agent.slow_rounds
                claimed |= {d["lot_id"] for d in agent.documents if d["type"] == "brand_claim"}
                out["unanswered"] += sum(1 for r in agent.requests.values() if r.id in unanswered)
                out["left_pending"] += sum(1 for r in agent.requests.values() if r.status == "pending")
                memory.learn(agent, unanswered, day)
            elif policy == "simple" and live:
                unanswered.clear()
                simple_rule(twin, items, decide, out, unanswered)
            for k, r in true_rate.items():
                obs = twin.rates[k]
                if obs <= 0 and twin.stock(*k) > 0:
                    continue
                if twin.stock(*k) < max(1.0, obs * world.reorder_days):
                    it = items[k[1]]
                    case = CASE[it.category]
                    qty = case * max(1, math.ceil(obs * world.cover_days / case))
                    out["lot_seq"] += 1
                    if live:
                        out["delivered_units"] += qty
                        out["delivered_value"] += qty * it.unit_cost
                    twin.lots.append(Lot(f"R{out['lot_seq']}", k[0], k[1], f"N{out['lot_seq']:04d}", qty,
                                         day + int(it.shelf_life_days * fresh(fkey, day, k, *world.fresh))))
    out.pop("lot_seq")
    # Stock left at the end, and what of it the twin expects to expire later (so moving waste past the
    # last day can't pass for saving it).
    twin.today = burn + days
    out["year_end_stock_value"] = sum(lot.qty * items[lot.item_id].unit_cost for lot in twin.lots)
    out["year_end_at_risk_value"] = twin.simulate_expiry(10**6)["expired_value"]
    out["claims"] = len(claimed)
    out["memory_rows"] = memory.created
    return out


COMPARE_POLICIES = ("simple", "no_memory", "always_yes")
COMPARE_LABELS = {
    "baseline": "No agent: expiring stock is written off",
    "simple": "Simple rule: send each expiring lot to the route's fastest seller of that item",
    "no_memory": "Stockbridge without memory: forgets every earlier no",
    "stockbridge": "Stockbridge: planner, both owners' yes, memory of a no",
    "always_yes": "Ideal case: every owner answers and says yes (not achievable)",
}


@dataclass
class _Ask:
    kind: str
    qty: int
    id: str


def simple_rule(twin: RouteTwin, items: dict[str, Item], decide, out: dict, unanswered: set[str]) -> None:
    """The obvious rule a distributor might try without the agent, run on the same route day.

    For every lot the twin expects to expire unsold (the same detection and the same take-back / clearance
    windows the agent uses), send all the unsold units to the shop on the route that sells that item fastest.
    No planner, no check of how much that shop can sell in time, no memory. Both owners are asked, with the
    same simulated answers as the agent's requests."""
    for r in twin.at_risk():
        if r["mode"] not in ("take_back", "clearance"):
            continue
        others = [s for s in twin.shops if s != r["shop_id"] and twin.rate(s, r["item_id"]) > 0]
        if not others:
            continue
        to = max(others, key=lambda s: twin.rate(s, r["item_id"]))
        give = decide(_Ask("give", r["unsold"], f"g{r['lot_id']}"))
        if give <= 0:
            out["unanswered"] += int(f"g{r['lot_id']}" in unanswered)
            continue
        take = decide(_Ask("take", r["unsold"], f"t{r['lot_id']}"))
        out["unanswered"] += int(f"t{r['lot_id']}" in unanswered)
        qty = min(give, take)
        if qty <= 0:
            continue
        twin.move_units(r["lot_id"], to, qty)
        out["moves"] += 1
        out["moved_units"] += qty
        if r["mode"] == "clearance":
            out["clearance_units"] += qty
            out["markdown_value"] += qty * (items[r["item_id"]].unit_cost - planner_mod.unit_price(twin, r["item_id"], "clearance"))
        else:
            out["takeback_units"] += qty


def compare(seeds: int, jobs: int = 1, world: World = LEGACY, shops: int = N_SHOPS, days: int = DAYS) -> dict:
    """Every policy on the same single route: same demand, restocks and owner answer odds."""
    t = time.time()
    order = ("baseline", "simple", "no_memory", "stockbridge", "always_yes")
    tasks = [(world, s, 0, shops, days, p) for s in range(1, seeds + 1) for p in order]
    if jobs > 1:
        with ProcessPoolExecutor(jobs) as ex:
            done = dict(ex.map(_job, tasks))
    else:
        done = dict(map(_job, tasks))
    keys = ["expired_value", "markdown_value", "stockout_days", "lost_value", "moves", "moved_units",
            "owner_requests", "unanswered", "memory_rows", "year_end_at_risk_value"]
    rows = {p: {k: round(sum(done[(s, 0, p)][k] for s in range(1, seeds + 1)) / seeds) for k in keys} for p in order}
    base = rows["baseline"]["expired_value"]
    for p in order:
        r = rows[p]
        r["label"] = COMPARE_LABELS[p]
        r["expired_change_pct"] = _pct(r["expired_value"], base)
        r["net_saved"] = base - r["expired_value"] - r["markdown_value"]
        r["per_seed_expired"] = [done[(s, 0, p)]["expired_value"] for s in range(1, seeds + 1)]
    return {
        "label": f"SYNTHETIC simulation, {world.name} world: one route of {shops} simulated shops, {days} simulated "
                 f"days, {seeds} seeds, simulated owner answers. Every policy sees the same demand, restocks and "
                 "answer odds.",
        "git_sha": _git_sha(), "world": world.name, "shops": shops, "days": days, "seeds": seeds, "policies": rows, "runtime_s": round(time.time() - t, 1),
    }


def route_sizes(n_shops: int, route_shops: int) -> list[int]:
    """Split a distributor's shops into near-equal routes of at most `route_shops` (200, 34 -> six of 33-34)."""
    n = max(1, math.ceil(n_shops / route_shops))
    return [n_shops // n + (1 if i < n_shops % n else 0) for i in range(n)]


def _job(args: tuple) -> tuple[tuple, dict]:
    world, seed, route, n, days, use_agent = args
    return (seed, route, use_agent), run(seed, use_agent, world, route, n, days)


SUM_KEYS = ["expired_units", "expired_value", "lost_units", "lost_value", "stockout_days", "sold_units", "sold_value",
            "sold_retail", "delivered_units", "delivered_value", "moved_units", "moves", "takeback_units",
            "clearance_units", "markdown_value", "owner_requests", "unanswered", "left_pending", "memory_rows", "claims",
            "slow_plan_rounds", "solves", "solves_stopped_early", "expired_opening_value", "year_end_stock_value", "year_end_at_risk_value", "shops",
            "shop_items"]


def simulate(world: World, shops: int, days: int, seeds: int, route_shops: int | None = None,
             jobs: int = 1, policies: tuple[bool, ...] = (False, True)) -> list[dict]:
    """Every (seed, route, policy), summed per seed into one distributor. Returns one row per seed."""
    sizes = route_sizes(shops, route_shops or world.route_shops)
    tasks = [(world, s, r, n, days, a) for s in range(1, seeds + 1) for r, n in enumerate(sizes) for a in policies]
    if jobs > 1:
        with ProcessPoolExecutor(jobs) as ex:
            done = dict(ex.map(_job, tasks))
    else:
        done = dict(map(_job, tasks))
    rows = []
    for s in range(1, seeds + 1):
        row: dict = {"seed": s, "routes": len(sizes)}
        for p, a in (("baseline", False), ("stockbridge", True)):
            if a not in policies:
                continue
            parts = [done[(s, r, a)] for r in range(len(sizes))]
            row[p] = {k: sum(x[k] for x in parts) for k in SUM_KEYS}
        rows.append(row)
    return rows


def baseline_only(world: World, shops: int, days: int, seeds: int, route_shops: int | None = None,
                  jobs: int = 1) -> dict:
    """The no-agent run alone, for calibrating a world: expired stock as % of sales, and sales per shop-year."""
    rows = simulate(world, shops, days, seeds, route_shops, jobs, policies=(False,))
    exp = sum(r["baseline"]["expired_value"] for r in rows)
    sales = sum(r["baseline"]["delivered_value"] for r in rows)
    return {"world": world.name, "params": asdict(world), "shops": shops, "days": days, "seeds": seeds,
            "expired_pct": round(100 * exp / max(1, sales), 2),
            "sales_per_shop": round(sales / len(rows) / shops * 365 / days),
            "opening_share_pct": round(100 * sum(r["baseline"]["expired_opening_value"] for r in rows) / max(1, exp)),
            "per_seed_pct": [round(100 * r["baseline"]["expired_value"] / max(1, r["baseline"]["delivered_value"]), 2)
                             for r in rows]}


def with_overrides(world: World, sets: list[str]) -> World:
    """`--set key=value` (value as JSON, e.g. rate_sigma=1.5 or fresh=[0.35,0.75]) on top of a world."""
    kw = {}
    for item in sets:
        key, _, val = item.partition("=")
        if key not in World.__dataclass_fields__ or key == "name":
            raise SystemExit(f"--set: unknown world parameter {key!r}")
        v = json.loads(val)
        kw[key] = tuple(v) if isinstance(v, list) else v
    return replace(world, name=f"{world.name}+set", **kw) if kw else world


def _git_sha() -> str:
    try:
        return subprocess.run(["git", "rev-parse", "--short", "HEAD"], capture_output=True, text=True, check=True,
                              cwd=Path(__file__).parent).stdout.strip()
    except (OSError, subprocess.CalledProcessError):
        return "unknown"


def _pct(a: float, b: float) -> float:
    return round(100 * (a - b) / max(1, b), 1)


def main(seeds: int, shops: int = N_SHOPS, days: int = DAYS, world: World = LEGACY, route_shops: int | None = None,
         jobs: int = 1) -> dict:
    t0 = time.time()
    rows = simulate(world, shops, days, seeds, route_shops, jobs)
    for r in rows:
        b, a = r["baseline"], r["stockbridge"]
        print(f"seed {r['seed']}: expired ₹{b['expired_value']:,} -> ₹{a['expired_value']:,} "
              f"({100 * b['expired_value'] / max(1, b['delivered_value']):.2f}% of sales without the agent) | "
              f"lost sales ₹{b['lost_value']:,} -> ₹{a['lost_value']:,} | moves {a['moves']} ({a['moved_units']} units), "
              f"owner requests {a['owner_requests']} ({a['unanswered']} unanswered), claims drafted {a['claims']}", flush=True)

    def mean(policy, key):
        return round(sum(r[policy][key] for r in rows) / len(rows))

    keys = ["expired_units", "expired_value", "lost_units", "lost_value", "stockout_days", "sold_units",
            "moved_units", "moves", "owner_requests", "unanswered", "memory_rows", "claims"]
    if world != LEGACY:
        keys += ["sold_value", "sold_retail", "delivered_units", "delivered_value", "takeback_units",
                 "clearance_units", "markdown_value", "slow_plan_rounds", "solves", "solves_stopped_early",
                 "shop_items", "left_pending",
                 "expired_opening_value", "year_end_stock_value", "year_end_at_risk_value"]
    summary = {p: {k: mean(p, k) for k in keys} for p in ("baseline", "stockbridge")}
    for p in ("baseline", "stockbridge"):
        summary[p]["range"] = {k: [min(r[p][k] for r in rows), max(r[p][k] for r in rows)]
                               for k in ("expired_value", "lost_value", "stockout_days")}
    b, a = summary["baseline"], summary["stockbridge"]
    weeks = days / 7
    a["owner_requests_per_shop_per_week"] = round(a["owner_requests"] / (shops * weeks), 2)
    summary["change"] = {
        "expired_value_pct": _pct(a["expired_value"], b["expired_value"]),
        "lost_sales_value_pct": _pct(a["lost_value"], b["lost_value"]),
        "stockout_days_pct": _pct(a["stockout_days"], b["stockout_days"]),
        "expired_value_pct_per_seed": [_pct(r["stockbridge"]["expired_value"], r["baseline"]["expired_value"])
                                       for r in rows],
    }
    res = {"seeds": seeds, "shops": shops, "days": days, "source": "synthetic", "summary": summary, "runs": rows}
    if world == LEGACY:
        summary["note"] = (f"SYNTHETIC data: {shops} simulated shops, {days} simulated days, simulated owner answers. "
                           "Stock-out days = shop-item-days with demand the shelf could not meet.")
        if (shops, days) == (N_SHOPS, DAYS):
            return res  # the original output, field for field
    res |= {"world": world.name, "params": asdict(world), "generated_at": time.strftime("%Y-%m-%dT%H:%M:%S%z"),
            "git_sha": _git_sha(), "routes": route_sizes(shops, route_shops or world.route_shops),
            "runtime_s": round(time.time() - t0, 1), "jobs": jobs,
            "cpu_min": round((resource.getrusage(resource.RUSAGE_CHILDREN).ru_utime
                              + resource.getrusage(resource.RUSAGE_SELF).ru_utime) / 60, 1)}
    summary["distributor_year"] = distributor_year(rows, shops, days)
    summary["note"] = (f"SYNTHETIC data: {shops} simulated shops on {len(res['routes'])} routes, {days} simulated days, "
                       "simulated owner answers. Sales = units delivered to shops at the distributor's unit cost.")
    return res


def distributor_year(rows: list[dict], shops: int, days: int) -> dict:
    """Per distributor per year (mean over seeds; scaled by 365/days only if the run is not a year)."""
    f = 365 / days
    n = len(rows)

    def m(p: str, k: str) -> float:
        return sum(r[p][k] for r in rows) / n * f

    def pct_of_sales(p: str, k: str) -> list[float]:
        return [round(100 * r[p][k] / max(1, r[p]["delivered_value"]), 2) for r in rows]

    b_exp, a_exp = m("baseline", "expired_value"), m("stockbridge", "expired_value")
    markdown = m("stockbridge", "markdown_value")
    net = b_exp - a_exp - markdown
    fee = shops * FEE_PER_SHOP_MONTH * 12
    sales_b = m("baseline", "delivered_value")
    b_ex = b_exp - m("baseline", "expired_opening_value")
    a_ex = a_exp - m("stockbridge", "expired_opening_value")
    nets = [(r["baseline"]["expired_value"] - r["stockbridge"]["expired_value"] - r["stockbridge"]["markdown_value"]) * f
            for r in rows]
    return {
        "annualised_from_days": days, "shops": shops,
        "sales_value": round(sales_b), "sales_value_agent": round(m("stockbridge", "delivered_value")),
        "sales_per_shop": round(sales_b / shops), "benchmark_sales_per_shop": BENCH_SALES_PER_SHOP_YEAR,
        "sell_through_value": round(m("baseline", "sold_value")),
        "expired_value_baseline": round(b_exp), "expired_value_agent": round(a_exp),
        "expired_pct_of_sales_baseline": round(100 * b_exp / max(1, sales_b), 2),
        # Both arms on the no-agent sales, so the paired change is on one base.
        "expired_pct_of_sales_agent": round(100 * a_exp / max(1, sales_b), 2),
        "expired_pct_of_sales_baseline_per_seed": pct_of_sales("baseline", "expired_value"),
        "expired_cut_pct": _pct(a_exp, b_exp),
        "markdown_value": round(markdown), "net_saved": round(net),
        "net_saved_range": [round(min(nets)), round(max(nets))],
        "fee": fee, "net_saved_per_fee": round(net / fee, 2),
        "stockout_days_baseline": round(m("baseline", "stockout_days")),
        "stockout_days_agent": round(m("stockbridge", "stockout_days")),
        "lost_sales_baseline": round(m("baseline", "lost_value")),
        "lost_sales_agent": round(m("stockbridge", "lost_value")),
        "owner_requests_per_shop_per_week": round(m("stockbridge", "owner_requests") / (shops * 52), 2),
        "moves_per_shop_per_week": round(m("stockbridge", "moves") / (shops * 52), 2),
        # Each committed move must cost less than this to handle, or the saving is gone.
        "net_saved_per_move": round(net / max(1, m("stockbridge", "moves")), 1),
        # Without the opening stock (made up for day 0, delivered before the year): the every-year figure.
        "expired_value_baseline_ex_opening": round(b_ex), "expired_value_agent_ex_opening": round(a_ex),
        "expired_pct_of_sales_baseline_ex_opening": round(100 * b_ex / max(1, sales_b), 2),
        "expired_cut_pct_ex_opening": _pct(a_ex, b_ex),
        "net_saved_ex_opening": round(b_ex - a_ex - markdown),
        "net_saved_per_fee_ex_opening": round((b_ex - a_ex - markdown) / fee, 2),
    }


def resummarise(path: Path) -> dict:
    """Recompute the per-year summary of a saved run from its per-seed rows (no simulation)."""
    res = json.loads(path.read_text(encoding="utf-8"))
    res["summary"]["distributor_year"] = distributor_year(res["runs"], res["shops"], res["days"])
    path.write_text(json.dumps(res, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return res


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    ap = argparse.ArgumentParser(description="Synthetic agent backtest (see the module docstring).")
    ap.add_argument("--world", choices=sorted(WORLDS), default="legacy")
    ap.add_argument("--shops", type=int, default=N_SHOPS)
    ap.add_argument("--days", type=int, default=DAYS)
    ap.add_argument("--seeds", type=int, default=5)
    ap.add_argument("--route-shops", type=int, default=None, help="most shops per route (default: the world's)")
    ap.add_argument("--jobs", type=int, default=1, help="processes; routes and policies run in parallel")
    ap.add_argument("--out", type=Path, default=None, help="where to write the JSON (default: evals/results/...)")
    ap.add_argument("--compare", action="store_true", help="run every policy (no agent, simple rule, no memory, "
                    "Stockbridge, ideal case) on the 40-shop route and write backtest_compare.json")
    ap.add_argument("--baseline-only", action="store_true", help="run only the no-agent policy and print expiry as "
                    "% of sales (for calibrating a world); writes nothing")
    ap.add_argument("--resummarise", type=Path, default=None, metavar="JSON",
                    help="recompute the per-year summary of a saved run from its rows; runs nothing")
    ap.add_argument("--calibration-log", action="store_true", help="re-run CALIBRATION_STEPS (no-agent only) into "
                    "results/backtest_calibration_log.json")
    ap.add_argument("--set", action="append", default=[], metavar="KEY=JSON",
                    help="override a world parameter, e.g. --set rate_sigma=1.5 (only with --baseline-only)")
    a = ap.parse_args(argv)
    if a.shops < 1 or a.days < 1 or a.seeds < 1 or a.jobs < 1:
        ap.error("--shops, --days, --seeds and --jobs must be at least 1")
    if a.route_shops is not None and a.route_shops < 1:
        ap.error("--route-shops must be at least 1")
    if a.set and not a.baseline_only:
        ap.error("--set changes the world; use it only with --baseline-only (the committed worlds stay fixed)")
    return a


if __name__ == "__main__":
    a = parse_args()
    if a.resummarise:
        print(json.dumps(resummarise(a.resummarise)["summary"]["distributor_year"], indent=2, ensure_ascii=False))
        raise SystemExit(0)
    if a.compare:
        if a.world == "legacy":
            res = compare(a.seeds, a.jobs)
        else:
            res = compare(a.seeds, a.jobs, WORLDS[a.world], a.route_shops or WORLDS[a.world].route_shops, a.days)
        name = "backtest_compare.json" if a.world == "legacy" else f"backtest_compare_{a.world}.json"
        out = a.out or Path("evals/results") / name
        out.write_text(json.dumps(res, indent=2, ensure_ascii=False) + "\n")
        for p, r in res["policies"].items():
            print(f"{p:12} expired ₹{r['expired_value']:>6,} ({r['expired_change_pct']:+}%)  net ₹{r['net_saved']:>6,}  "
                  f"stock-outs {r['stockout_days']:>4}  asks {r['owner_requests']:>4}  moves {r['moves']:>4}")
        print(f"Wrote {out} in {res['runtime_s']} s")
        raise SystemExit(0)
    if a.calibration_log:
        log = []
        for label, sets in CALIBRATION_STEPS:
            r = baseline_only(with_overrides(CALIBRATED, sets), 34, 365, 4, 34, a.jobs)
            log.append({"change": label, "set": sets, "expired_pct": r["expired_pct"],
                        "sales_per_shop": r["sales_per_shop"], "per_seed_pct": r["per_seed_pct"]})
            print(log[-1], flush=True)
        Path("evals/results/backtest_calibration_log.json").write_text(json.dumps(log, indent=2, ensure_ascii=False) + "\n")
        raise SystemExit(0)
    if a.baseline_only:
        print(json.dumps(baseline_only(with_overrides(WORLDS[a.world], a.set), a.shops, a.days, a.seeds,
                                       a.route_shops, a.jobs), ensure_ascii=False))
        raise SystemExit(0)
    res = main(a.seeds, a.shops, a.days, WORLDS[a.world], a.route_shops, a.jobs)
    # Only the documented runs get the names the report reads; any other size gets its own file.
    if a.world == "legacy" and (a.shops, a.days) == (N_SHOPS, DAYS):
        default = "backtest.json"
    elif a.world != "legacy" and (a.shops, a.days) == (200, 365) and a.route_shops in (None, WORLDS[a.world].route_shops):
        default = f"backtest_{a.world}.json"
    else:
        default = f"backtest_{a.world}_{a.shops}x{a.days}.json"
    out = a.out or Path("evals/results") / default
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(res, indent=2, ensure_ascii=False) + "\n")
    print(json.dumps(res["summary"], indent=2, ensure_ascii=False))
    print(f"Wrote {out}" + (f" in {res['runtime_s']} s" if "runtime_s" in res else ""))
