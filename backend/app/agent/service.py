"""The agent cycle on database rows (ARCHITECTURE §4, prompt 15).

Every function here runs inside one route write (the route's asyncio lock and its row lock, one transaction),
through `Ctx`. A crash rolls the whole step back; the cycle row keeps its status and lease, so the worker picks
it up again after a restart. Each trace line is stored on the cycle and emitted as an `agent.step` event in
the same transaction (outbox), written in plain English for the dashboard.

Hard rules, checked here in code (never left to a model):
- a move is approved only when the holder and the receiver both said yes;
- units are reserved and budgets spent only at approval, each by a conditional update (a race → `offer_changed`);
- a receiver's message carries only its own numbers;
- documents are drafts; only an accountant approves their (simulated) export.
"""
from __future__ import annotations

import asyncio
import logging
import math
import time
import uuid
from dataclasses import dataclass, field
from datetime import date, datetime, timedelta
from typing import Any

from sqlalchemy import func, literal, or_, update
from sqlmodel import col, select
from sqlmodel.ext.asyncio.session import AsyncSession

from agent.rules import (
    DECLINE_MEMORY_DAYS,
    MAX_ROUNDS,
    REMINDER_HOURS,
    WHATSAPP_AFTER_HOURS,
    Take,
    allocate,
    ask_text,
    day_label,
    next_visit,
    plural,
    shown_params,
)
from app.config import get_settings
from app.models.enums import Role
from app.models.tables import (
    AgentCycle,
    Answer,
    AppUser,
    AuditEvent,
    Batch,
    CatalogueItem,
    Delivery,
    Distributor,
    Document,
    Handover,
    Lot,
    Move,
    Proposal,
    Request,
    Route,
    RoutePlan,
    Shop,
    ShopMemory,
    Stop,
    UserScope,
)
from app.writes import EventDraft, audit
from planner.planner import Move as PlannedMove
from planner.planner import cp_model, plan
from twin.store import IST, ist_midnight, km_from_depot, load_twin, route_today
from twin.twin import Lot as TwinLot
from twin.twin import RouteTwin

log = logging.getLogger("stockbridge.agent")
FINAL = ("accepted", "partial", "declined", "cancelled", "expired")
LIVE_MOVES = ("approved", "picked_up", "delivered")
DOC_PREFIX = {"credit_note": "CN", "invoice": "INV", "clearance_bill": "CLR", "brand_claim": "CLM"}


@dataclass
class Ctx:
    session: AsyncSession
    route: Route
    now: datetime
    actor: uuid.UUID | None = None  # None = the agent
    drafts: list[EventDraft] = field(default_factory=list)
    _shops: dict[uuid.UUID, Shop] | None = None
    _dist: Distributor | None = None
    _twin: RouteTwin | None = None

    async def twin(self) -> RouteTwin:
        """The route twin as read once in this step. Used for the catalogue and selling rates only."""
        if self._twin is None:
            self._twin = await load_twin(self.session, self.route.id)
        return self._twin

    @property
    def today(self) -> date:
        return route_today(self.route)

    @property
    def route_ch(self) -> str:
        return f"route:{self.route.id}"

    def event(self, type_: str, entity: str, entity_id: Any, payload: dict, *, shops: tuple = (),
              version: int | None = None, office: bool = True) -> None:
        aud = ([self.route_ch] if office else []) + [f"shop:{s}" for s in shops if s]
        self.drafts.append(EventDraft(type=type_, entity=entity, entity_id=str(entity_id), audiences=aud,
                                      payload=payload, entity_version=version))

    def step(self, cycle: AgentCycle, step: str, msg: str, rnd: int | None = None, **data: Any) -> None:
        line = {"at": self.now.isoformat(), "step": step, "msg": msg, "round": rnd, "data": data}
        cycle.trace = [*cycle.trace, line]  # a new list, so the JSONB column is written
        self.session.add(cycle)
        # agent.step goes to the office only: trace lines quote shops' selling rates (projection: never shops).
        self.event("agent.step", "agent_cycle", cycle.id, {"cycle_id": str(cycle.id), "round": rnd, "step": step,
                                                           "msg": msg, "data": data})

    async def shops(self) -> dict[uuid.UUID, Shop]:
        if self._shops is None:
            rows = (await self.session.exec(select(Shop).where(Shop.route_id == self.route.id))).all()
            self._shops = {s.id: s for s in rows}
        return self._shops

    async def shop_name(self, shop_id: uuid.UUID) -> str:
        s = (await self.shops()).get(shop_id)
        return s.name if s else "a shop"

    async def dist(self) -> Distributor:
        if self._dist is None:
            self._dist = (await self.session.exec(select(Distributor).where(
                Distributor.id == self.route.distributor_id).with_for_update())).one()
        return self._dist


def _uuid(s: str) -> uuid.UUID:
    return uuid.UUID(s)


def _is_virtual(lot_id: str) -> bool:
    return lot_id.startswith("in:")


# ---------------------------------------------------------------- twin with stock on its way


async def load_route_twin(session: AsyncSession, route: Route) -> RouteTwin:
    """The route twin plus stock already approved to arrive at each receiver (a virtual lot per live move), so
    the planner never offers a shop more than it can sell including what is on its way."""
    twin = await load_twin(session, route.id)
    today = route_today(route)
    rows = (await session.exec(select(Move, Batch).join(Lot, (Lot.id == Move.lot_id)).join(
        Batch, Batch.id == Lot.batch_id).where(Move.distributor_id == route.distributor_id,
                                               col(Move.status).in_(("approved", "picked_up")),
                                               col(Move.to_shop_id).in_([_uuid(s) for s in twin.shops] or [uuid.uuid4()])
                                               ))).all()
    for m, b in rows:
        twin.lots.append(TwinLot(id=f"in:{m.id}", shop_id=str(m.to_shop_id), item_id=m.item_id, batch=b.batch_code,
                                 qty=m.approved_qty, expiry_day=(b.expiry_on - today).days))
    return twin


def real_risk(twin: RouteTwin) -> list[dict]:
    return [r for r in twin.at_risk() if not _is_virtual(r["lot_id"])]


# ---------------------------------------------------------------- memory


async def active_memory(session: AsyncSession, shop_ids: list[uuid.UUID], now: datetime) -> list[ShopMemory]:
    if not shop_ids:
        return []
    return list((await session.exec(select(ShopMemory).where(
        col(ShopMemory.shop_id).in_(shop_ids),
        (col(ShopMemory.expires_at).is_(None)) | (col(ShopMemory.expires_at) > now)))).all())


async def offered_by_lot(session: AsyncSession, shop_ids: list[uuid.UUID], now: datetime) -> dict[str, int]:
    """p68: units each lot's owner asked the agent to move ({lot id: qty}), from live "offer" memory rows."""
    out: dict[str, int] = {}
    for m in await active_memory(session, shop_ids, now):
        if m.kind == "offer":
            for lot_id, qty in (m.value or {}).get("lots", {}).items():
                out[lot_id] = int(qty)
    return out


def with_offers(twin: RouteTwin, risk: list[dict], offered: dict[str, int]) -> list[dict]:
    """p68: the owner's own offers join the at-risk list. A lot already at risk offers at least what the owner asked
    (never more than is free on the shelf); a lot the twin thinks sells in time joins with the owner's units, in the
    mode its dates give. Lots too close to expiry to move stay out: no move can land in time."""
    if not offered:
        return risk
    by_lot = {r["lot_id"]: r for r in risk}
    out = list(risk)
    for lot in twin.lots:
        want = offered.get(lot.id)
        if not want or _is_virtual(lot.id) or lot.qty <= 0:
            continue
        free = max(0, lot.qty - lot.reserved_qty)
        units = min(want, free)
        if units <= 0:
            continue
        if lot.id in by_lot:
            r = by_lot[lot.id]
            if r.get("mode") == "claim":
                continue  # too close to expiry to move: the brand claim stands, the offer doesn't grow it
            if units > r["unsold"]:
                r.update(unsold=units, value_at_risk=units * twin.items[lot.item_id].unit_cost, owner_offered=True)
            continue
        dte = lot.days_to_expiry(twin.today)
        p = twin.policy
        if dte - p.lead_days < p.min_sell_days:
            continue
        mode = "take_back" if dte >= p.return_window_days else "clearance"
        out.append({"lot_id": lot.id, "shop_id": lot.shop_id, "item_id": lot.item_id, "batch": lot.batch,
                    "qty": lot.qty, "unsold": units, "days_to_expiry": dte,
                    "days_of_cover": None, "value_at_risk": units * twin.items[lot.item_id].unit_cost,
                    "mode": mode, "owner_offered": True})
    return sorted(out, key=lambda d: -d["value_at_risk"])


async def remember(ctx: Ctx, shop_id: uuid.UUID, kind: str, item_id: str | None, value: dict, note: str,
                   expires_at: datetime | None, source: uuid.UUID | None) -> ShopMemory:
    s = ctx.session
    row = (await s.exec(select(ShopMemory).where(ShopMemory.shop_id == shop_id, ShopMemory.kind == kind,
                                                 func.coalesce(ShopMemory.item_id, "") == (item_id or ""))
                        .with_for_update())).first()
    if row is None:
        row = ShopMemory(distributor_id=ctx.route.distributor_id, shop_id=shop_id, kind=kind, item_id=item_id,
                         value=value, note=note, expires_at=expires_at, source_request_id=source)
    else:
        row.value, row.note, row.expires_at, row.source_request_id = value, note, expires_at, source
        row.version += 1
        row.updated_at = ctx.now
    s.add(row)
    return row


async def answer_minutes(session: AsyncSession, shop_id: uuid.UUID) -> float | None:
    """Median minutes from ask to answer over the shop's last 10 answers."""
    rows = (await session.exec(select(Request.created_at, Answer.answered_at).join(
        Answer, Answer.request_id == Request.id).join(AppUser, AppUser.id == Answer.user_id)
        .where(Request.shop_id == shop_id, AppUser.role == Role.shop_owner,  # never a simulated (admin) answer
               Request.kind != "reschedule")  # a new-van-day question is not an offer (task c3)
        .order_by(col(Answer.answered_at).desc()).limit(10))).all()
    mins = sorted(max(0.0, (a - c).total_seconds() / 60) for c, a in rows)
    if not mins:
        return None
    mid = len(mins) // 2
    return mins[mid] if len(mins) % 2 else (mins[mid - 1] + mins[mid]) / 2


def reminder_after(mem: list[ShopMemory], shop_id: uuid.UUID) -> timedelta:
    """Remind after REMINDER_HOURS, or twice the shop's usual answer time if it is a slow answerer."""
    usual = next((m.value.get("minutes") for m in mem if m.shop_id == shop_id and m.kind == "answer_time"), None)
    hours = max(REMINDER_HOURS, 2 * (usual or 0) / 60)
    return timedelta(hours=hours)


def prefers_whatsapp(mem: list[ShopMemory], shop_id: uuid.UUID) -> bool:
    return any(m.shop_id == shop_id and m.kind == "channel" and m.value.get("channel") == "whatsapp" for m in mem)


# ---------------------------------------------------------------- start and plan


async def open_cycle(session: AsyncSession, route_id: uuid.UUID) -> AgentCycle | None:
    return (await session.exec(select(AgentCycle).where(
        AgentCycle.route_id == route_id, col(AgentCycle.status).not_in(("done", "failed"))))).first()


def new_cycle(ctx: Ctx, trigger: str) -> AgentCycle:
    cycle = AgentCycle(distributor_id=ctx.route.distributor_id, route_id=ctx.route.id, status="pending",
                       trigger=trigger, started_at=ctx.now)
    ctx.session.add(cycle)
    ctx.event("agent.cycle_started", "agent_cycle", cycle.id, {"cycle_id": str(cycle.id), "round": 0,
                                                               "status": "pending", "trigger": trigger})
    return cycle


async def cycle_requests(session: AsyncSession, cycle_id: uuid.UUID) -> list[tuple[Request, Proposal]]:
    return list((await session.exec(select(Request, Proposal).join(Proposal, Proposal.id == Request.proposal_id)
                                    .where(Proposal.cycle_id == cycle_id).order_by(Proposal.round, Request.id))).all())


async def cycle_moves(session: AsyncSession, cycle_id: uuid.UUID) -> list[Move]:
    return list((await session.exec(select(Move).join(Proposal, Proposal.id == Move.proposal_id)
                                    .where(Proposal.cycle_id == cycle_id))).all())


@dataclass
class PlanInput:
    rnd: int
    twin: RouteTwin
    risk: list[dict]
    lots: list[dict]
    excluded: set[tuple[str, str]]
    caps: dict[tuple[str, str], int]
    agreed_left: dict[str, int]
    memory_lines: list[tuple[str, dict]]


async def plan_input(session: AsyncSession, route: Route, cycle: AgentCycle, now: datetime) -> PlanInput:
    """Everything the planner needs, read from rows: the twin, this cycle's answers and long-term memory."""
    rnd = (await session.exec(select(func.count()).select_from(Proposal).where(Proposal.cycle_id == cycle.id))).one() + 1
    twin = await load_route_twin(session, route)
    risk = with_offers(twin, real_risk(twin), await offered_by_lot(session, [_uuid(s) for s in twin.shops], now))
    reqs = await cycle_requests(session, cycle.id)
    answers = {a.request_id: a for a in (await session.exec(select(Answer).where(
        col(Answer.request_id).in_([r.id for r, _ in reqs] or [uuid.uuid4()])))).all()}

    excluded: set[tuple[str, str]] = set()
    caps: dict[tuple[str, str], int] = {}
    locked: set[str] = set()
    agreed: dict[str, int] = {}
    for r, _ in reqs:
        key = (str(r.shop_id), item_of(twin, r.lot_id))
        if r.kind == "take" and r.status in ("declined", "expired"):
            excluded.add(key)
        elif r.kind == "take" and r.status == "partial":
            caps[key] = 0  # took what it wanted this cycle; don't offer it more now
        elif r.kind == "give" and r.status in ("declined", "expired"):
            locked.add(str(r.lot_id))
        if r.kind == "give" and r.id in answers and r.status in ("accepted", "partial"):
            agreed[str(r.lot_id)] = agreed.get(str(r.lot_id), 0) + answers[r.id].accepted_qty
    used: dict[str, int] = {}
    for m in await cycle_moves(session, cycle.id):
        # A move that was approved and later cancelled (never picked up, none picked, it would expire first) used up
        # the holder's yes too: the freed units need a new yes, never "already agreed" for another van day (ADR-038).
        if m.status in LIVE_MOVES or (m.status == "cancelled" and m.approved_qty > 0):
            used[str(m.lot_id)] = used.get(str(m.lot_id), 0) + m.approved_qty
    agreed_left = {lot: n - used.get(lot, 0) for lot, n in agreed.items()}

    memory_lines: list[tuple[str, dict]] = []
    names = {sid: s.name for sid, s in twin.shops.items()}
    movable_items = {r["item_id"] for r in risk if r["mode"] in ("take_back", "clearance")}
    for mrow in await active_memory(session, [_uuid(s) for s in twin.shops], now):
        sid, item = str(mrow.shop_id), mrow.item_id
        if mrow.kind == "decline" and item:
            excluded.add((sid, item))
            if item in movable_items:
                until = mrow.expires_at.astimezone(IST).date() if mrow.expires_at else None
                memory_lines.append((f"Remembered: {names.get(sid, 'a shop')} {mrow.note}. Not offering it to them"
                                     + (f" until {day_label(until)}." if until else "."),
                                     {"shop_id": sid, "item_id": item, "kind": "decline", "memory_id": str(mrow.id)}))
        elif mrow.kind == "cap" and item:
            n = int(mrow.value.get("qty", 0))
            caps[(sid, item)] = min(caps.get((sid, item), n), n)
            if item in movable_items:
                memory_lines.append((f"Remembered: {names.get(sid, 'a shop')} {mrow.note}. Offering at most {n}.",
                                     {"shop_id": sid, "item_id": item, "kind": "cap", "memory_id": str(mrow.id)}))

    lots = []
    for r in risk:
        if r["mode"] not in ("take_back", "clearance") or r["lot_id"] in locked:
            continue
        if r["lot_id"] in agreed_left:
            left = agreed_left[r["lot_id"]]
            if left <= 0:
                continue  # the holder's yes is used up; asking again would be a new ask, not this cycle's
            r = {**r, "unsold": min(r["unsold"], left)}
        lots.append(r)
    return PlanInput(rnd, twin, risk, lots, excluded, caps, agreed_left, memory_lines)


def item_of(twin: RouteTwin, lot_id: uuid.UUID) -> str:
    lot = next((lt for lt in twin.lots if lt.id == str(lot_id)), None)
    return lot.item_id if lot else ""


def answer_by(van: date, now: datetime) -> datetime:
    """When an offer closes: the start of its van day. A demo route's day is pinned, so the real clock can already be
    past that; then the owners get 12 hours, never an offer that is born expired."""
    closes = ist_midnight(van)
    return closes if closes > now else now + timedelta(hours=12)


def solve(pi: PlanInput) -> tuple[list[PlannedMove], int, str]:
    t = time.perf_counter()
    moves, _ = plan(pi.twin, excluded=pi.excluded, caps=pi.caps, lots=pi.lots)
    return moves, int((time.perf_counter() - t) * 1000), "cp_sat" if cp_model else "greedy"


async def run_round(ctx: Ctx, cycle: AgentCycle, pre: tuple[PlanInput, list[PlannedMove], int, str] | None = None
                    ) -> None:
    """One planning round: detect and refuse on round 1, then plan, write moves and ask. `pre` is a plan solved
    outside the lock; the caller only passes it when nothing on the route changed since it was read."""
    s = ctx.session
    if pre is None:
        pi = await plan_input(s, ctx.route, cycle, ctx.now)
        moves, ms, solver = await asyncio.to_thread(solve, pi)
    else:
        pi, moves, ms, solver = pre
    rnd, twin = pi.rnd, pi.twin
    cycle.status, cycle.lease_until = "running", None
    if rnd == 1:
        await detect_and_refuse(ctx, cycle, twin, pi.risk)
        for msg, data in pi.memory_lines:
            ctx.step(cycle, "memory", msg, rnd, **data)
    else:
        ctx.step(cycle, "replan", f"Re-planning round {rnd} around the answers. Owners who already agreed are not "
                                  "asked again.", rnd)
    if rnd > MAX_ROUNDS:
        await finish(ctx, cycle, f"Stopped after {MAX_ROUNDS} rounds. Anything still unplaced waits for next week.")
        return
    if not moves:
        ctx.step(cycle, "plan", f"Round {rnd}: nothing more can be moved safely ({ms} ms).", rnd, solve_ms=ms)
        await finish(ctx, cycle)
        return

    prop = Proposal(distributor_id=ctx.route.distributor_id, cycle_id=cycle.id, round=rnd, solver=solver,
                    solve_ms=ms, status="asking")
    s.add(prop)
    await s.flush()
    van = next_visit(ctx.route.visit_days, ctx.today, twin.policy.lead_days)
    expires = answer_by(van, ctx.now)
    ctx.step(cycle, "plan", f"Round {rnd}: {plural(len(moves), 'move')} planned in {ms} ms ({'OR-Tools CP-SAT' if solver == 'cp_sat' else 'greedy'}"
                            "), inside each shop's weekly budget and selling speed, none expiring on the next shelf.",
             rnd, solve_ms=ms, solver=solver, moves=[m.to_dict() for m in moves])

    lot_rows = {lt.id: lt for lt in (await s.exec(select(Lot).where(
        col(Lot.id).in_([_uuid(m.lot_id) for m in moves])))).all()}
    # A receiver that already said yes to this item earlier in the cycle keeps that yes (its approved move is stock on
    # its way, so the plan is only for more); the question says "N more" and the trace says what was carried.
    agreed_take: dict[tuple[uuid.UUID, str], int] = {}
    for old in await cycle_moves(s, cycle.id):
        if old.status in LIVE_MOVES and old.approved_qty > 0:
            agreed_take[(old.to_shop_id, old.item_id)] = agreed_take.get((old.to_shop_id, old.item_id), 0) + old.approved_qty
    mem = await active_memory(s, list({_uuid(m.to_shop) for m in moves} | {_uuid(m.from_shop) for m in moves}), ctx.now)
    by_lot: dict[str, list[tuple[PlannedMove, Move]]] = {}
    for m in moves:
        row = Move(distributor_id=ctx.route.distributor_id, proposal_id=prop.id, lot_id=_uuid(m.lot_id),
                   from_shop_id=_uuid(m.from_shop), to_shop_id=_uuid(m.to_shop), item_id=m.item_id, mode=m.mode,
                   planned_qty=m.qty, unit_price_paise=m.unit_price * 100, status="proposed", run_on=van)
        s.add(row)
        by_lot.setdefault(m.lot_id, []).append((m, row))
    await s.flush()

    for lot_id, group in by_lot.items():
        m0 = group[0][0]
        total = sum(m.qty for m, _ in group)
        it = twin.items[m0.item_id]
        expiry = ctx.today + timedelta(days=m0.days_to_expiry)
        lot = lot_rows[_uuid(lot_id)]
        text, params = ask_text("give", m0.mode, total, it.label, m0.batch, expiry, it.unit_cost, m0.unit_price,
                                twin.rate(m0.from_shop, m0.item_id) * 7, van)
        params["item_id"] = m0.item_id
        give = Request(distributor_id=ctx.route.distributor_id, proposal_id=prop.id, lot_id=lot.id,
                       shop_id=lot.shop_id, kind="give", qty=total, unit_price_paise=m0.unit_price * 100,
                       message_key=f"request.give.{m0.mode}", message_params=params, lot_version=lot.version,
                       expires_at=expires, status="pending")
        holder = await ctx.shop_name(lot.shop_id)
        if pi.agreed_left.get(lot_id, 0) >= total:
            give.status = "accepted"
            # If the earlier yes was simulated from the dashboard, the carried yes says so too.
            sim_yes = (await s.exec(select(Answer.id).join(Request, Request.id == Answer.request_id)
                                    .join(Proposal, Proposal.id == Request.proposal_id)
                                    .join(AppUser, AppUser.id == Answer.user_id)
                                    .where(Proposal.cycle_id == cycle.id, Request.kind == "give",
                                           Request.lot_id == lot.id, Answer.accepted_qty > 0,
                                           AppUser.role != Role.shop_owner))).first()
            ctx.step(cycle, "memory", f"{holder} already agreed to give this {it.label}; not asking again."
                     + (" (That was a demo answer from the dashboard.)" if sim_yes is not None else ""), rnd,
                     lot_id=lot_id, **({"simulated": True} if sim_yes is not None else {}))
            s.add(give)
        else:
            s.add(give)
            await ask(ctx, cycle, give, holder, text, mem, rnd)
        for m, row in group:
            already = agreed_take.get((row.to_shop_id, m.item_id), 0)
            ttext, tparams = ask_text("take", m.mode, m.qty, it.label, m.batch, expiry, it.unit_cost, m.unit_price,
                                      twin.rate(m.to_shop, m.item_id) * 7, van, already)
            tparams["item_id"] = m.item_id
            if already:
                ctx.step(cycle, "memory", f"{await ctx.shop_name(row.to_shop_id)} already agreed to take {already} × "
                                          f"{it.label}; not asking about those again, only about {m.qty} more.", rnd,
                         shop_id=str(row.to_shop_id), item_id=m.item_id, carried_take=already)
            take = Request(distributor_id=ctx.route.distributor_id, proposal_id=prop.id, move_id=row.id,
                           lot_id=lot.id, shop_id=row.to_shop_id, kind="take", qty=m.qty,
                           unit_price_paise=m.unit_price * 100, message_key=f"request.take.{m.mode}",
                           message_params=tparams, lot_version=lot.version, expires_at=expires, status="pending")
            s.add(take)
            await ask(ctx, cycle, take, await ctx.shop_name(row.to_shop_id), ttext, mem, rnd)
    cycle.status = "waiting_answers"
    s.add(cycle)


async def ask(ctx: Ctx, cycle: AgentCycle, r: Request, shop: str, text: str, mem: list[ShopMemory],
              rnd: int | None) -> None:
    await ctx.session.flush()
    ctx.step(cycle, "ask", f"Asked {shop} in the app: {text}", rnd, request_id=str(r.id), shop_id=str(r.shop_id),
             kind=r.kind)
    ctx.event("request.created", "request", r.id, request_payload(r), shops=(r.shop_id,), version=r.version)
    if prefers_whatsapp(mem, r.shop_id):
        if await send_whatsapp(ctx, r, "preferred_channel"):
            r.whatsapp_at = ctx.now
            # The day book says once, above the feed, that WhatsApp is simulated (ADR-042); not on every line.
            ctx.step(cycle, "fallback", f"{shop} usually answers on WhatsApp: sent the same question there too.", rnd,
                     request_id=str(r.id), simulated_channel="whatsapp")
    elif whatsapp_everyone():
        if await send_whatsapp(ctx, r, "ask_all"):
            r.whatsapp_at = ctx.now
            ctx.step(cycle, "fallback", f"Sent the same question to {shop} on WhatsApp too.", rnd, request_id=str(r.id))


def whatsapp_everyone() -> bool:
    """p67 demo switch: with the bridge on, WHATSAPP_ASK_ALL, and WHATSAPP_DEMO_TO set, copy every question."""
    from messaging.whatsapp import is_live

    s = get_settings()
    return is_live() and s.whatsapp_ask_all and bool(s.whatsapp_demo_to)


async def send_whatsapp(ctx: Ctx, r: Request, reason: str) -> bool:
    """The WhatsApp fallback (**Simulated**): the same message, rendered in the owner's language, through the
    sender seam. The audit row keeps the text (the accountant's view drops it); the log line never does."""
    from messaging import templates as T
    from messaging.whatsapp import OutboundMessage, sender

    s = ctx.session
    owner = (await s.exec(select(AppUser.locale, AppUser.phone).join(UserScope, UserScope.user_id == AppUser.id).where(
        UserScope.shop_id == r.shop_id, AppUser.role == Role.shop_owner, col(AppUser.disabled_at).is_(None))
        .order_by(AppUser.id))).first()
    locale, phone = (owner[0] or "en", owner[1]) if owner else ("en", None)
    phone = get_settings().whatsapp_demo_to or phone  # demo: the seeded owners' phones are not real WhatsApp numbers
    item = await s.get(CatalogueItem, (r.distributor_id, r.message_params.get("item_id", "")))
    try:
        rendered = T.render(r.message_key, locale, r.message_params,
                            item_names=T.local_item_names(item.local_names) if item else None)
        text, locale = rendered.text, rendered.locale
        res = sender().send(OutboundMessage(shop_id=r.shop_id, request_id=r.id, key=r.message_key, locale=locale,
                                            text=text, reason=reason, to=phone))
    except Exception as exc:  # one bad row must never roll back the whole sweep
        log.warning("whatsapp.failed request=%s key=%s error=%s", r.id, r.message_key, type(exc).__name__)
        audit(s, ctx.route.distributor_id, None, "message.whatsapp_failed", "request", r.id,
              {"shop_id": r.shop_id, "reason": reason, "key": r.message_key, "error": type(exc).__name__})
        return False
    audit(s, ctx.route.distributor_id, None, "message.whatsapp_simulated", "request", r.id,
          {"shop_id": r.shop_id, "reason": reason, "key": r.message_key, "locale": locale, "text": text,
           "simulated": res.simulated, "label": res.label})
    return True


def request_payload(r: Request, reason: str | None = None) -> dict:
    out = {"request_id": str(r.id), "shop_id": str(r.shop_id), "kind": r.kind, "qty": r.qty, "status": r.status,
           "unit_price_paise": r.unit_price_paise, "message_key": r.message_key,
           "message_params": shown_params(r.kind, r.message_params),
           "expires_at": r.expires_at.isoformat(),
           "move_id": str(r.move_id) if r.move_id else None, "cancel_reason": r.cancel_reason}
    if r.kind == "give":  # a give's lot is the asked shop's own; any other shop's lot never reaches it (task 24b)
        out["lot_id"] = str(r.lot_id)
    if reason:
        out["reason"] = reason
    return out


async def detect_and_refuse(ctx: Ctx, cycle: AgentCycle, twin: RouteTwin, risk: list[dict]) -> None:
    total = sum(r["value_at_risk"] for r in risk)
    cycle.at_risk = risk
    cycle.value_at_risk_paise = total * 100
    shops = len({r["shop_id"] for r in risk})
    ctx.step(cycle, "detect", f"{plural(len(risk), 'lot')} in {plural(shops, 'shop')} will not sell before expiry: ₹{total:,} at risk.", 1,
             value_at_risk_paise=total * 100, lot_ids=[r["lot_id"] for r in risk])
    for r in risk:
        if r["mode"] not in ("claim", "expired"):
            continue
        it = twin.items[r["item_id"]]
        name = await ctx.shop_name(_uuid(r["shop_id"]))
        days = r["days_to_expiry"]
        why = "it has expired" if days <= 0 else f"{plural(days, 'day')} left, it would expire on the next shelf too"
        existing = (await ctx.session.exec(select(Document).where(
            Document.lot_id == _uuid(r["lot_id"]), Document.type == "brand_claim",
            col(Document.status).not_in(("void",))))).first()
        if existing:
            ctx.step(cycle, "refuse", f"Won't move {it.label} at {name}: {why}. Brand claim {existing.number} is "
                                      "already drafted.", 1, lot_id=r["lot_id"], document_id=str(existing.id))
            continue
        doc = await draft(ctx, "brand_claim", _uuid(r["shop_id"]), _uuid(r["lot_id"]), None, None,
                          [line(r["item_id"], it.label, r["batch"], r["unsold"], it.unit_cost)])
        ctx.step(cycle, "refuse", f"Won't move {it.label} at {name}: {why}. Drafted brand claim {doc.number} "
                                  f"(₹{r['unsold'] * it.unit_cost:,}) for the accountant instead.", 1,
                 lot_id=r["lot_id"], document_id=str(doc.id))


async def finish(ctx: Ctx, cycle: AgentCycle, why: str | None = None) -> None:
    moves = [m for m in await cycle_moves(ctx.session, cycle.id) if m.status in LIVE_MOVES]
    saved = sum(m.approved_qty * m.unit_price_paise for m in moves) // 100
    msg = why or "All owners answered. Plan complete."
    sim = (await ctx.session.exec(select(Answer.id).join(Request, Request.id == Answer.request_id)
                                  .join(Proposal, Proposal.id == Request.proposal_id)
                                  .join(AppUser, AppUser.id == Answer.user_id)
                                  .where(Proposal.cycle_id == cycle.id, Request.kind != "reschedule",
                                         AppUser.role != Role.shop_owner))).first()
    if sim is not None:
        msg = (f"{why} Some answers came from the dashboard's demo panel." if why
               else "Plan complete. Some answers came from the dashboard's demo panel.")
    ctx.step(cycle, "done", f"{msg} {plural(len(moves), 'move')} approved, ₹{saved:,} of stock moving to shops that will "
                            "sell it.", None, approved_moves=len(moves), **({"simulated": True} if sim is not None else {}))
    cycle.status, cycle.finished_at, cycle.lease_until = "done", ctx.now, None
    ctx.session.add(cycle)
    if any(line.get("data", {}).get("recovery_owed") for line in cycle.trace):
        # Moves were cancelled while this cycle was open (ADR-038): its rounds were planned with those units still
        # reserved, so plan the freed stock now.
        c = new_cycle(ctx, "recovery")
        await ctx.session.flush()
        ctx.step(c, "recover", "Planning again for stock freed while the last run was still open.", None)


# ---------------------------------------------------------------- documents


def line(item_id: str, name: str, batch: str, qty: int, unit_rupees: int) -> dict:
    return {"item_id": item_id, "name": name, "batch_code": batch, "qty": qty, "unit_price_paise": unit_rupees * 100,
            "amount_paise": qty * unit_rupees * 100}


async def draft(ctx: Ctx, kind: str, shop_id: uuid.UUID, lot_id: uuid.UUID, move_id: uuid.UUID | None,
                counterparty: uuid.UUID | None, lines: list[dict], simulated: bool = False) -> Document:
    """`simulated`: a yes behind this draft came from the dashboard's demo panel (**Simulated**, issue #60). The flag
    itself is the `move.approved` audit row written in the same transaction; see `simulated_moves`."""
    dist = await ctx.dist()
    prefix = DOC_PREFIX[kind]
    n = int(dist.doc_seq.get(prefix, 101))
    dist.doc_seq = {**dist.doc_seq, prefix: n + 1}
    ctx.session.add(dist)
    doc = Document(distributor_id=dist.id, type=kind, number=f"{prefix}-{n}", shop_id=shop_id,
                   counterparty_shop_id=counterparty, move_id=move_id, lot_id=lot_id, lines=lines,
                   amount_paise=sum(ln["amount_paise"] for ln in lines), status="draft")
    ctx.session.add(doc)
    await ctx.session.flush()
    ctx.event("document.drafted", "document", doc.id, doc_payload(doc, simulated), shops=(shop_id,),
              version=doc.version)
    if counterparty:  # the buyer of a clearance sale is the bill's recipient: it hears about it too
        ctx.event("document.drafted", "document", doc.id, {**doc_payload(doc, simulated), "shop_id": str(counterparty)},
                  shops=(counterparty,), version=doc.version, office=False)
    return doc


def doc_payload(doc: Document, simulated: bool = False) -> dict:
    return {"document_id": str(doc.id), "kind": doc.type, "number": doc.number, "status": doc.status,
            "simulated": simulated,
            "shop_id": str(doc.shop_id), "counterparty_shop_id": str(doc.counterparty_shop_id) if doc.counterparty_shop_id else None,
            "move_id": str(doc.move_id) if doc.move_id else None, "total_paise": doc.amount_paise, "lines": doc.lines}


async def simulated_moves(session: AsyncSession, distributor_id: uuid.UUID,
                          move_ids: list[uuid.UUID | None]) -> set[uuid.UUID]:
    """The moves whose approval used a Simulated answer from the dashboard's demo panel (issue #60).

    Read from the `move.approved` audit row that `approve_move` writes in the same transaction as the drafts, with
    `"simulated": true` when any yes behind the move came from a user who is not a shop owner. Audit rows are never
    updated, so this is the write-time record; no column on `document` is needed (ADR-025)."""
    ids = sorted({str(m) for m in move_ids if m})
    if not ids:
        return set()
    rows = (await session.exec(select(AuditEvent.entity_id).where(
        AuditEvent.distributor_id == distributor_id, AuditEvent.action == "move.approved",
        col(AuditEvent.entity_id).in_(ids), AuditEvent.detail["simulated"].as_boolean().is_(True)))).all()
    return {uuid.UUID(r) for r in rows}


async def void_docs(ctx: Ctx, move_id: uuid.UUID) -> list[str]:
    out = []
    sim = bool(await simulated_moves(ctx.session, ctx.route.distributor_id, [move_id]))
    for doc in (await ctx.session.exec(select(Document).where(Document.move_id == move_id,
                                                               Document.status == "draft"))).all():
        doc.status, doc.version, doc.updated_at = "void", doc.version + 1, ctx.now
        ctx.session.add(doc)
        shops = tuple(sh for sh in (doc.shop_id, doc.counterparty_shop_id) if sh is not None)
        ctx.event("document.drafted", "document", doc.id, doc_payload(doc, sim), shops=shops,
                  version=doc.version)
        out.append(doc.number)
    for doc in (await ctx.session.exec(select(Document).where(Document.move_id == move_id,
                                                              Document.status == "exported"))).all():
        # Already exported (simulated Tally): the accountant must post a reversal; never changed silently.
        audit(ctx.session, doc.distributor_id, None, "document.reversal_needed", "document", doc.id,
              {"number": doc.number, "reason": "move cancelled"})
        out.append(f"{doc.number} (exported: reversal needed)")
    return out


# ---------------------------------------------------------------- answers and lot resolution


DECLINE_WORDS = {"no_space": "no space on the shelf", "not_selling": "it doesn't sell here",
                 "price": "the price is too high", "have_enough": "they have enough"}


def record_answer(ctx: Ctx, req: Request, accepted: int, user: AppUser | None, answered_at: datetime,
                  idem_key: uuid.UUID | None, channel: str, simulated: bool, reason: str | None) -> int:
    """The answer row, its audit line and the `request.answered` event (user None: the request expired)."""
    s = ctx.session
    accepted = max(0, min(int(accepted), req.qty))
    if user is None:
        req.status, req.cancel_reason = "expired", "expired"
    else:
        req.status = "accepted" if accepted == req.qty else ("declined" if accepted == 0 else "partial")
        s.add(Answer(distributor_id=req.distributor_id, request_id=req.id, user_id=user.id, accepted_qty=accepted,
                     answered_at=answered_at, idempotency_key=idem_key or uuid.uuid4(), channel=channel,
                     reason=reason if accepted == 0 else None))
        detail = {"kind": req.kind, "qty": req.qty, "accepted_qty": accepted, "shop_id": req.shop_id,
                  "channel": channel, **({"reason": reason} if reason and accepted == 0 else {})}
        audit(s, req.distributor_id, user.id, f"request.{req.status}", "request", req.id,
              {**detail, "simulated": True} if simulated else detail)
    req.version += 1
    req.updated_at = ctx.now
    s.add(req)
    ctx.event("request.answered", "request", req.id, request_payload(req), shops=(req.shop_id,), version=req.version)
    return accepted


async def apply_answer(ctx: Ctx, req: Request, accepted: int, user: AppUser | None, answered_at: datetime,
                       idem_key: uuid.UUID | None, channel: str = "app", simulated: bool = False,
                       reason: str | None = None) -> AgentCycle | None:
    """An owner answered (or the request expired: user None). Resolves the lot when all its requests are final,
    then re-plans or finishes the cycle when the whole round is final.

    `simulated`: the demo admin answered for an owner who has no phone at hand (**Simulated**). `user` is then the
    admin, never the owner; the audit and the trace say so, and no answer habit is learnt from it.

    A `reschedule` request (a failed stop's new van day, task c3) is only recorded here and then settled by
    `settle_reschedule`: it never reserves, drafts, remembers or counts towards a planning round."""
    s = ctx.session
    if req.kind == "reschedule":
        record_answer(ctx, req, accepted, user, answered_at, idem_key, channel, simulated, reason)
        await settle_reschedule(ctx, req, simulated)
        return await trace_cycle(ctx)
    prop = await s.get(Proposal, req.proposal_id)
    assert prop is not None
    cycle = (await s.exec(select(AgentCycle).where(AgentCycle.id == prop.cycle_id).with_for_update())).one()
    rnd = prop.round
    accepted = record_answer(ctx, req, accepted, user, answered_at, idem_key, channel, simulated, reason)
    who = await ctx.shop_name(req.shop_id)
    label = req.message_params.get("item", "the item")

    why = f" Their reason: {DECLINE_WORDS[reason]}." if reason in DECLINE_WORDS and accepted == 0 else ""

    def step(kind: str, msg: str, rnd: int, **data: Any) -> None:
        if kind == "decline":
            msg += why
        if simulated:  # the day book must never read as if the owner tapped
            msg, data = f"{msg} (Demo answer from the dashboard.)", {**data, "simulated": True}
        ctx.step(cycle, kind, msg, rnd, **data)

    if user is None:
        step("expire", f"No answer from {who} about {req.qty} × {label} by the deadline. Treating it as "
             "a no and planning around it.", rnd, request_id=str(req.id))
    elif req.kind == "give":
        if req.status == "declined":
            step("decline", f"{who} wants to keep the {label}. Cancelling its offers to other shops.",
                 rnd, request_id=str(req.id))
        else:
            step("approve", f"{who} agreed to give {accepted} × {label}.", rnd, request_id=str(req.id))
    else:
        until = ctx.now + timedelta(days=DECLINE_MEMORY_DAYS)
        on = day_label(answered_at.astimezone(IST).date())
        if req.status == "declined" and req.message_params.get("reduced"):
            step("decline", f"{who} does not want the smaller amount of {label}.", rnd,
                     request_id=str(req.id))
        # A simulated answer shapes only this cycle's re-plan (which reads the cycle's requests); it is never kept
        # as the owner's habit for later cycles.
        elif req.status == "declined" and simulated:
            step("decline", f"{who} said no to {label}. Not remembered for later runs.", rnd, request_id=str(req.id))
        elif req.status == "declined":
            await remember(ctx, req.shop_id, "decline", item_for(req), {"on": on}, f"said no to {label} on {on}", until,
                           req.id)
            step("decline", f"{who} said no to {label}. Remembered: won't offer it to them for "
                 f"{DECLINE_MEMORY_DAYS} days.", rnd, request_id=str(req.id))
        elif req.status == "partial" and simulated:
            step("partial", f"{who} accepted only {accepted} of {req.qty} × {label}. Not remembered for later runs.",
                 rnd, request_id=str(req.id))
        elif req.status == "partial":
            await remember(ctx, req.shop_id, "cap", item_for(req), {"qty": accepted, "on": on},
                           f"took only {accepted} × {label} on {on}", until, req.id)
            step("partial", f"{who} accepted only {accepted} of {req.qty} × {label}. Remembered: offer "
                 f"them at most {accepted} next time.", rnd, request_id=str(req.id))
        else:
            step("approve", f"{who} accepted {accepted} × {label}.", rnd, request_id=str(req.id))
    if user is not None and not simulated:
        await learn_answer_habits(ctx, req, channel)

    await resolve_lot(ctx, cycle, prop, req.lot_id)
    await close_round_if_final(ctx, cycle, prop)
    return cycle


def item_for(req: Request) -> str | None:
    return req.message_params.get("item_id")


async def learn_answer_habits(ctx: Ctx, req: Request, channel: str) -> None:
    await ctx.session.flush()
    mins = await answer_minutes(ctx.session, req.shop_id)
    if mins is not None:
        await remember(ctx, req.shop_id, "answer_time", None, {"minutes": round(mins, 1)},
                       f"usually answers in {round(mins)} min", None, req.id)
    if channel == "whatsapp":
        await remember(ctx, req.shop_id, "channel", None, {"channel": "whatsapp"}, "answers on WhatsApp", None, req.id)


async def resolve_lot(ctx: Ctx, cycle: AgentCycle, prop: Proposal, lot_id: uuid.UUID) -> None:
    """When every request for this lot in this round is final: share the holder's yes among the receivers who
    said yes, and approve those moves. A receiver who would get less than it accepted is asked again for the
    smaller number (never a silent cut)."""
    s = ctx.session
    reqs = list((await s.exec(select(Request).where(Request.proposal_id == prop.id, Request.lot_id == lot_id)
                              .with_for_update())).all())
    give = next((r for r in reqs if r.kind == "give"), None)
    takes = [r for r in reqs if r.kind == "take" and r.cancel_reason != "superseded"]
    if give is None:
        return
    if give.status in ("declined", "expired"):
        for t in takes:
            if t.status == "pending":
                await cancel_request(ctx, t, "holder_declined")
    if give.status == "pending" and takes and all(t.status in ("declined", "expired", "cancelled") for t in takes):
        # Every receiver said no: withdraw the question to the holder rather than leave it hanging.
        await cancel_request(ctx, give, "offer_changed")
        ctx.step(cycle, "decline", f"No shop wants this {give.message_params.get('item', 'stock')} now. Withdrew the "
                                   f"question to {await ctx.shop_name(give.shop_id)}.", prop.round,
                 request_id=str(give.id))
    if any(r.status == "pending" for r in [give, *takes]):
        return
    moves = {m.id: m for m in (await s.exec(select(Move).where(Move.proposal_id == prop.id, Move.lot_id == lot_id)
                                            .with_for_update())).all()}
    if all(m.status != "proposed" for m in moves.values()):
        return  # already resolved
    supply = give.qty if give.status == "accepted" else (
        (await s.exec(select(Answer.accepted_qty).where(Answer.request_id == give.id))).first() or 0)
    if give.status in ("declined", "expired", "cancelled"):
        supply = 0
    yes = [t for t in takes if t.status in ("accepted", "partial")]
    twin_rates = await receiver_rates(s, ctx, {t.shop_id for t in yes}, moves)
    accepted = {t.id: (t.qty if t.status == "accepted" else await answered_qty(s, t)) for t in yes}
    alloc = allocate(supply, [Take(str(t.id), str(t.move_id), accepted[t.id], twin_rates.get(t.shop_id, 0.0))
                              for t in yes])
    # A receiver cut short is asked again for the smaller number; the lot waits for that answer.
    short = [t for t in yes if 0 < alloc[str(t.move_id)] < accepted[t.id]]
    for t in short:
        t.status, t.cancel_reason, t.version, t.updated_at = "cancelled", "superseded", t.version + 1, ctx.now
        s.add(t)
        ctx.event("request.updated", "request", t.id, request_payload(t, "superseded"), shops=(t.shop_id,),
                  version=t.version)
        params = {**t.message_params, "qty": alloc[str(t.move_id)], "reduced": True}
        again = Request(distributor_id=t.distributor_id, proposal_id=prop.id, move_id=t.move_id, lot_id=t.lot_id,
                        shop_id=t.shop_id, kind="take", qty=alloc[str(t.move_id)], unit_price_paise=t.unit_price_paise,
                        message_key=t.message_key, message_params=params, lot_version=t.lot_version,
                        expires_at=t.expires_at, status="pending")
        s.add(again)
        more = " more" if params.get("already_agreed") else ""  # on top of a yes carried from an earlier round
        await ask(ctx, cycle, again, await ctx.shop_name(t.shop_id),
                  f"The giving shop can spare only {again.qty}{more} × {params.get('item')}. Still want {again.qty}{more}?",
                  await active_memory(s, [t.shop_id], ctx.now), prop.round)
    if short:
        return

    approved_any = False
    for mid, m in moves.items():
        if m.status != "proposed":
            continue
        q = alloc.get(str(mid), 0)
        if q <= 0:
            await cancel_move(ctx, cycle, m, "offer_changed" if supply else "holder_declined", prop.round, quiet=True)
            continue
        if await approve_move(ctx, cycle, m, q, give, prop.round):
            approved_any = True
    if approved_any:
        await rebuild_route_plans(ctx, cycle, {m.run_on for m in moves.values() if m.run_on})


async def answered_qty(s: AsyncSession, r: Request) -> int:
    return (await s.exec(select(Answer.accepted_qty).where(Answer.request_id == r.id))).first() or 0


async def receiver_rates(s: AsyncSession, ctx: Ctx, shop_ids: set[uuid.UUID], moves: dict[uuid.UUID, Move]
                         ) -> dict[uuid.UUID, float]:
    if not shop_ids or not moves:
        return {}
    twin = await ctx.twin()
    item = next(iter(moves.values())).item_id
    return {sid: twin.rate(str(sid), item) for sid in shop_ids}


async def cancel_request(ctx: Ctx, r: Request, reason: str) -> None:
    r.status, r.cancel_reason, r.version, r.updated_at = "cancelled", reason, r.version + 1, ctx.now
    ctx.session.add(r)
    ctx.event("request.updated", "request", r.id, request_payload(r, reason), shops=(r.shop_id,), version=r.version)


def move_payload(m: Move, reason: str | None = None, docs: list[Document] | None = None) -> dict:
    """A move event. The office reads it whole; a shop gets its own side only (`projection._shop_move`): never the
    other shop's id, and only the drafts it is a party to, from `by_shop` (minimal data, AGENTS.md §5)."""
    docs = docs or []
    by_shop = {str(sid): {"document_ids": [str(d.id) for d in docs if sid in (d.shop_id, d.counterparty_shop_id)]}
               for sid in (m.from_shop_id, m.to_shop_id)}
    return {"move_id": str(m.id), "status": m.status, "from_shop_id": str(m.from_shop_id),
            "to_shop_id": str(m.to_shop_id), "item_id": m.item_id, "lot_id": str(m.lot_id), "qty": m.planned_qty,
            "approved_qty": m.approved_qty, "delivered_qty": m.delivered_qty, "document_ids": [str(d.id) for d in docs],
            "reason": reason, "run_on": m.run_on.isoformat() if m.run_on else None, "by_shop": by_shop}


async def approve_move(ctx: Ctx, cycle: AgentCycle, m: Move, q: int, give: Request, rnd: int) -> bool:
    """Both owners said yes: reserve the units and spend the receiver's budget, each by a conditional update."""
    s = ctx.session
    cost = q * m.unit_price_paise
    async with s.begin_nested() as sp:
        lot_ok = (await s.exec(update(Lot).where(Lot.id == m.lot_id, Lot.qty - Lot.reserved_qty >= q).values(
            reserved_qty=Lot.reserved_qty + q, version=Lot.version + 1, updated_at=ctx.now))).rowcount
        budget_ok = (await s.exec(update(Shop).where(
            Shop.id == m.to_shop_id, Shop.spent_this_week_paise + cost <= Shop.weekly_budget_paise).values(
            spent_this_week_paise=Shop.spent_this_week_paise + cost, version=Shop.version + 1,
            updated_at=ctx.now))).rowcount
        if not (lot_ok and budget_ok):
            await sp.rollback()
    if not (lot_ok and budget_ok):
        why = "the stock was sold meanwhile" if not lot_ok else "it would go over their weekly budget now"
        await cancel_move(ctx, cycle, m, "offer_changed", rnd, quiet=True)
        ctx.step(cycle, "replan", f"Could not commit {q} × {m.item_id} to {await ctx.shop_name(m.to_shop_id)}: {why}. "
                                  "The planner will try again.", rnd, move_id=str(m.id))
        return False
    m.status, m.approved_qty, m.version, m.updated_at = "approved", q, m.version + 1, ctx.now
    s.add(m)
    batch = (await s.exec(select(Batch.batch_code).join(Lot, Lot.batch_id == Batch.id).where(Lot.id == m.lot_id))).one()
    twin_items = (await ctx.twin()).items
    it = twin_items[m.item_id]
    # Who said yes: the receiver for this move, and the holder (this round, or an earlier round of the cycle when
    # the agent reused that yes instead of asking again). Read before drafting, so the drafts know whether a yes
    # was Simulated (issue #60).
    cycle_props = select(Proposal.id).where(Proposal.cycle_id == cycle.id)
    who = (await s.exec(select(Answer.user_id, AppUser.role).join(Request, Request.id == Answer.request_id)
                        .join(AppUser, AppUser.id == Answer.user_id)
                        .where(((Request.move_id == m.id) & (Request.kind == "take")
                                & col(Request.status).in_(("accepted", "partial")))
                               | ((Request.kind == "give") & (Request.lot_id == m.lot_id)
                                  & col(Request.proposal_id).in_(cycle_props)
                                  & (Answer.accepted_qty > 0))))).all()
    answers = sorted({str(u) for u, _ in who})
    simulated = any(role != Role.shop_owner for _, role in who)  # the demo panel answered for an owner
    if m.mode == "take_back":
        cn = await draft(ctx, "credit_note", m.from_shop_id, m.lot_id, m.id, None,
                         [line(m.item_id, it.label, batch, q, it.unit_cost)], simulated)
        inv = await draft(ctx, "invoice", m.to_shop_id, m.lot_id, m.id, None,
                          [line(m.item_id, it.label, batch, q, m.unit_price_paise // 100)], simulated)
        docs, kinds = [cn, inv], "credit note + fresh invoice"
    else:
        clr = await draft(ctx, "clearance_bill", m.from_shop_id, m.lot_id, m.id, m.to_shop_id,
                          [line(m.item_id, it.label, batch, q, m.unit_price_paise // 100)], simulated)
        docs, kinds = [clr], "clearance bill"
    detail = {"qty": q, "from_shop_id": m.from_shop_id, "to_shop_id": m.to_shop_id, "approved_by": list(answers),
              "documents": [d.number for d in docs]}
    audit(s, m.distributor_id, None, "move.approved", "move", m.id,
          {**detail, "simulated": True} if simulated else detail)
    said = ("Both answers are in (demo answers from the dashboard)" if simulated else "Both owners said yes")
    van = f"{m.run_on.strftime('%A')} {day_label(m.run_on)}" if m.run_on else "the next van"
    ctx.step(cycle, "commit", f"{q} × {it.label}: {await ctx.shop_name(m.from_shop_id)} → "
                              f"{await ctx.shop_name(m.to_shop_id)}. {said}; {kinds} drafted for the "
                              f"accountant ({', '.join(d.number for d in docs)}). On {van}'s route.", rnd,
             move_id=str(m.id), documents=[str(d.id) for d in docs], **({"simulated": True} if simulated else {}))
    ctx.event("move.committed", "move", m.id, move_payload(m, None, docs),
              shops=(m.from_shop_id, m.to_shop_id), version=m.version)
    ctx.event("stock.changed", "lot", m.lot_id, {"shop_id": str(m.from_shop_id), "lot_ids": [str(m.lot_id)],
                                                 "reason": "reserved"}, shops=(m.from_shop_id,))
    return True


async def cancel_move(ctx: Ctx, cycle: AgentCycle | None, m: Move, reason: str, rnd: int | None,
                      quiet: bool = False) -> list[str]:
    """Cancel a move. An approved one releases its reservation and budget and voids its drafts."""
    s = ctx.session
    voided: list[str] = []
    if m.status == "approved":
        await s.exec(update(Lot).where(Lot.id == m.lot_id).values(
            reserved_qty=func.greatest(0, Lot.reserved_qty - m.approved_qty), version=Lot.version + 1,
            updated_at=ctx.now))
        await s.exec(update(Shop).where(Shop.id == m.to_shop_id).values(
            spent_this_week_paise=func.greatest(0, Shop.spent_this_week_paise - m.approved_qty * m.unit_price_paise),
            version=Shop.version + 1, updated_at=ctx.now))
        voided = await void_docs(ctx, m.id)
        ctx.event("stock.changed", "lot", m.lot_id, {"shop_id": str(m.from_shop_id), "lot_ids": [str(m.lot_id)],
                                                     "reason": "released"}, shops=(m.from_shop_id,))
    if m.pending_run_on is not None:  # a new van day was being asked about: the question is moot now
        m.pending_run_on = None
        for r in (await s.exec(select(Request).where(Request.move_id == m.id, Request.kind == "reschedule",
                                                     Request.status == "pending").with_for_update())).all():
            await cancel_request(ctx, r, "offer_changed")
    m.status, m.version, m.updated_at = "cancelled", m.version + 1, ctx.now
    s.add(m)
    ctx.event("move.updated", "move", m.id, move_payload(m, reason), shops=(m.from_shop_id, m.to_shop_id),
              version=m.version)
    return voided


async def close_round_if_final(ctx: Ctx, cycle: AgentCycle, prop: Proposal) -> None:
    s = ctx.session
    await s.flush()
    # A failed stop's new-van-day question hangs off the move's proposal but is not part of its round (task c3).
    reqs = list((await s.exec(select(Request).where(Request.proposal_id == prop.id,
                                                    Request.kind != "reschedule"))).all())
    if any(r.status == "pending" for r in reqs):
        return
    prop.status = "resolved"
    s.add(prop)
    moves = list((await s.exec(select(Move).where(Move.proposal_id == prop.id))).all())
    replan = any((r.kind == "take" and r.status in ("declined", "partial", "expired"))
                 or (r.kind == "give" and r.status in ("partial", "declined", "expired")) for r in reqs) \
        or any(m.status == "cancelled" for m in moves)
    if replan and cycle.status == "waiting_answers":
        cycle.status, cycle.trigger, cycle.lease_until = "pending", "answer", None  # the worker plans round n+1
        s.add(cycle)
    elif cycle.status == "waiting_answers":
        await finish(ctx, cycle)


# ---------------------------------------------------------------- reminders, WhatsApp fallback, expiry, moves that never left


LATE_REPORT_HOURS = 12  # after the van day: a count the driver made with no network can still arrive
ASK_FROM_HOUR, ASK_UNTIL_HOUR = 8, 21  # IST: a real route frees stock (and asks owners again) by day only


def over_before(now: datetime) -> date:
    """On the real clock a van day is closed at noon the next day. A pinned demo day has no such wait (its route's
    `twin_today` is used instead)."""
    return (now - timedelta(hours=LATE_REPORT_HOURS)).astimezone(IST).date()


def never_left(now: datetime) -> list[Any]:
    """Conditions (joined with `Route`) for an approved move whose van day is over and whose goods never left the giver
    (ADR-038). Not one whose owners are still asked about a new van day, nor one the driver counted at the pick-up and
    whose owner hasn't answered: those units may be in the van. A picked-up move is no longer `approved`."""
    asked = select(Request.id).where(Request.move_id == Move.id, Request.kind == "reschedule",
                                     Request.status == "pending")
    # A count made on this van day that its owner hasn't answered (one from an earlier day can't be answered any more).
    counted = select(Delivery.id).join(Handover, Handover.id == Delivery.submission_id).where(
        Delivery.move_id == Move.id, Delivery.status == "submitted", Handover.run_on == Move.run_on)
    # On the real clock owners are never asked again at night: the recovery run asks them.
    daytime = ASK_FROM_HOUR <= now.astimezone(IST).hour < ASK_UNTIL_HOUR
    return [Move.status == "approved", col(Move.run_on) < func.coalesce(Route.twin_today, over_before(now)),
            or_(col(Route.twin_today).is_not(None), literal(daytime)), ~asked.exists(), ~counted.exists()]


async def cancel_never_left(ctx: Ctx) -> int:
    """Release what an approved move still holds when its van day passed without a pick-up: the owners refused or
    ignored the new day, or nobody reported the stop. Otherwise the units stay reserved for good, hidden from the
    at-risk list, and expire. The past day's route plan is history and is not rebuilt (ADR-031)."""
    s = ctx.session
    await s.flush()
    moves = list((await s.exec(select(Move).join(Proposal, Proposal.id == Move.proposal_id)
                               .join(AgentCycle, AgentCycle.id == Proposal.cycle_id)
                               .join(Route, Route.id == AgentCycle.route_id)
                               .where(Route.id == ctx.route.id, *never_left(ctx.now))
                               .order_by(Move.id).with_for_update(of=Move))).all())
    if not moves:
        return 0
    cycle = await trace_cycle(ctx)
    names = await item_names(s, ctx.route.distributor_id, {m.item_id for m in moves})
    changes = await route_changes(s, [m.id for m in moves])
    for m in moves:
        assert m.run_on is not None
        ch = changes.get(m.id)
        refused = ch is not None and ch.from_run_on == m.run_on and ch.state in ("declined", "expired")
        voided = await cancel_move(ctx, cycle, m, "van_day_over", None)
        audit(s, m.distributor_id, None, "move.cancelled", "move", m.id,
              {"reason": "van_day_over", "why": "new_day_not_agreed" if refused else "no_pick_up_reported",
               "run_on": m.run_on, "qty": m.approved_qty, "documents": voided, "route_id": str(ctx.route.id)})
        if cycle is not None:
            why = "the owners did not agree a new van day" if refused else "no pick-up was reported"
            ctx.step(cycle, "recover", f"{m.approved_qty} × {names.get(m.item_id, m.item_id)} never left "
                                       f"{await ctx.shop_name(m.from_shop_id)} on {van_words(m.run_on)}'s van: {why}. "
                                       "Cancelled, the units are free to plan again and the drafts are void.", None,
                     move_id=str(m.id))
    open_ = await open_cycle(s, ctx.route.id)
    if open_ is None:
        c = new_cycle(ctx, "recovery")
        await s.flush()
        ctx.step(c, "recover", "Planning again for stock that never left on its van day.", None)
    else:
        ctx.step(open_, "recover", f"{plural(len(moves), 'move')} freed; the agent plans that stock again once this run "
                                   "is done.", None, recovery_owed=True)
    return len(moves)


async def sweep(ctx: Ctx) -> int:
    """Reminders, then the (simulated) WhatsApp fallback, then expiry, for pending requests on this route.
    Each is stamped on the request in the same transaction, so a restart never sends one twice. Then the moves whose
    van day passed without a pick-up (`cancel_never_left`)."""
    s = ctx.session
    rows = list((await s.exec(select(Request, Proposal, AgentCycle).join(Proposal, Proposal.id == Request.proposal_id)
                              .join(AgentCycle, AgentCycle.id == Proposal.cycle_id)
                              .where(AgentCycle.route_id == ctx.route.id, Request.status == "pending")
                              .order_by(Request.id).with_for_update(of=Request))).all())
    mem = await active_memory(s, list({r.shop_id for r, _, _ in rows}), ctx.now)
    n = 0
    for r, prop, cycle in rows:
        if r.status != "pending":
            continue  # resolved by an earlier expiry in this sweep
        who = await ctx.shop_name(r.shop_id)
        age = ctx.now - r.created_at
        label = r.message_params.get("item", "the item")
        if ctx.now >= r.expires_at:
            await apply_answer(ctx, r, 0, None, ctx.now, None)
            n += 1
            continue
        window = r.expires_at - r.created_at  # an evening ask still gets a reminder before it expires
        if r.reminded_at is None and age >= min(reminder_after(mem, r.shop_id), window / 2):
            r.reminded_at = ctx.now
            s.add(r)
            ctx.step(cycle, "remind", f"No answer yet from {who} about {r.qty} × {label}. Sent a reminder in the "
                                      "app.", prop.round, request_id=str(r.id))
            ctx.event("request.updated", "request", r.id, request_payload(r, "reminder"), shops=(r.shop_id,),
                      version=r.version)
            n += 1
        elif r.whatsapp_at is None and age >= min(timedelta(hours=WHATSAPP_AFTER_HOURS), window * 3 / 4):
            if await send_whatsapp(ctx, r, "no_answer"):
                r.whatsapp_at = ctx.now
                s.add(r)
                ctx.step(cycle, "fallback", f"Still no answer from {who}. Sent the question on WhatsApp.", prop.round,
                         request_id=str(r.id), simulated_channel="whatsapp")
                n += 1
    return n + await cancel_never_left(ctx)  # after the expiries: an unanswered new van day ends first


# ---------------------------------------------------------------- route plan and a failed stop


async def driver_for(s: AsyncSession, route_id: uuid.UUID) -> uuid.UUID | None:
    return (await s.exec(select(AppUser.id).join(UserScope, UserScope.user_id == AppUser.id).where(
        UserScope.route_id == route_id, AppUser.role == "delivery_partner",
        col(AppUser.disabled_at).is_(None)).order_by(AppUser.id))).first()


ON_VAN_DAY = ("approved", "picked_up", "delivered", "discrepancy")
PICKED = ("picked_up", "delivered", "discrepancy")
DROPPED = ("delivered", "discrepancy")


def leg_qty(m: Move, action: str) -> int:
    """The count a leg carries: what was approved until the owner confirmed a pick-up, then what was picked."""
    if action == "drop" and m.delivered_qty is not None:
        return m.delivered_qty
    if m.picked_qty is not None:
        return m.picked_qty
    return m.approved_qty


async def rebuild_route_plans(ctx: Ctx, cycle: AgentCycle | None, days: set[date]) -> None:
    """A new route plan version for each van day: pick-ups first, then drops, nearest next from the depot."""
    s = ctx.session
    driver = await driver_for(s, ctx.route.id)
    shops = await ctx.shops()
    for day in sorted(d for d in days if d):
        # A move whose new van day is still with the owners (a failed stop, task c3) rides no van until they answer.
        # Moves on the van as well (task 26): a picked-up move keeps its drop leg, a delivered one stays on the day.
        moves = list((await s.exec(select(Move).where(Move.distributor_id == ctx.route.distributor_id,
                                                      Move.run_on == day, col(Move.status).in_(ON_VAN_DAY),
                                                      col(Move.pending_run_on).is_(None),
                                                      col(Move.from_shop_id).in_(list(shops)))
                                   .order_by(Move.id))).all())
        prev = (await s.exec(select(RoutePlan).where(RoutePlan.route_id == ctx.route.id, RoutePlan.run_on == day)
                             .order_by(col(RoutePlan.version).desc()))).first()
        if driver is None:
            if cycle is not None:
                ctx.step(cycle, "route", "No delivery partner is assigned to this route, so no route plan was made.")
            return
        version = (prev.version + 1) if prev else 1
        rp = RoutePlan(distributor_id=ctx.route.distributor_id, route_id=ctx.route.id, run_on=day, version=version,
                       driver_user_id=driver)
        s.add(rp)
        await s.flush()
        names = await item_names(s, ctx.route.distributor_id, {m.item_id for m in moves})
        stops_out, pos, seq = [], (0.0, 0.0), 0
        old_shops = set()
        if prev:
            old_shops = {st.shop_id for st in (await s.exec(select(Stop).where(Stop.route_plan_id == prev.id))).all()}
        # Each move's leg the van already finished or failed on this day, in any earlier version (task c4): a rebuild
        # keeps that state, so a failed leg never comes back as pending (a move left on its old day after a No).
        legs: dict[tuple[str, str], tuple[str, str | None]] = {}
        listed: set[tuple[str, str]] = set()  # every leg this day ever held, in any state
        for st in (await s.exec(select(Stop).join(RoutePlan, RoutePlan.id == Stop.route_plan_id).where(
                RoutePlan.route_id == ctx.route.id, RoutePlan.run_on == day)
                .order_by(col(RoutePlan.version), Stop.seq))).all():
            for i in st.items:
                if i.get("move_id"):
                    listed.add((str(i["move_id"]), st.action))
                    if st.status != "pending":
                        legs[(str(i["move_id"]), st.action)] = (st.status, st.fail_reason)
        # The move itself says which legs are done (task 26): its count was confirmed by the owner.
        for m in moves:
            if m.status in PICKED:
                legs[(str(m.id), "pick_up")] = ("done", None)
            if m.status in DROPPED:
                legs[(str(m.id), "drop")] = ("done", None)
        pick: dict[uuid.UUID, list[Move]] = {}
        drop: dict[uuid.UUID, list[Move]] = {}
        for m in moves:
            # A move picked up on an earlier van day (its drop failed and both owners moved it) has only its drop here.
            if m.status == "approved" or (str(m.id), "pick_up") in listed:
                pick.setdefault(m.from_shop_id, []).append(m)
            drop.setdefault(m.to_shop_id, []).append(m)
        for action, group in (("pick_up", pick), ("drop", drop)):
            left = set(group)
            while left:
                def dist_to(sid: uuid.UUID) -> float:
                    x, y = km_from_depot(ctx.route.depot_lat, ctx.route.depot_lng, shops[sid].lat, shops[sid].lng)
                    return math.hypot(x - pos[0], y - pos[1])
                sid = min(left, key=lambda k: (dist_to(k), str(k)))
                left.remove(sid)
                pos = km_from_depot(ctx.route.depot_lat, ctx.route.depot_lng, shops[sid].lat, shops[sid].lng)
                # Legs already finished or failed here stay a stop of their own with that state; the rest are pending.
                parts: dict[tuple[str, str | None], list[Move]] = {}
                for m in group[sid]:
                    parts.setdefault(legs.get((str(m.id), action), ("pending", None)), []).append(m)
                for (status, fail_reason), part in sorted(parts.items(), key=lambda kv: kv[0][0] == "pending"):
                    seq += 1
                    items = [{"move_id": str(m.id), "item_id": m.item_id, "name": names.get(m.item_id, m.item_id),
                              "qty": leg_qty(m, action), "lot_id": str(m.lot_id), "kind": action} for m in part]
                    st = Stop(distributor_id=ctx.route.distributor_id, route_plan_id=rp.id, seq=seq, shop_id=sid,
                              action=action, items=items, status=status, fail_reason=fail_reason,
                              changed_in_version=version)
                    s.add(st)
                    await s.flush()
                    sh = shops[sid]
                    stops_out.append({"stop_id": str(st.id), "shop_id": str(sid), "shop_name": sh.name,
                                      "address": sh.address, "lat": sh.lat, "lng": sh.lng, "order": seq,
                                      "status": status, "fail_reason": fail_reason, "items": items})
        removed = [str(x) for x in old_shops - {uuid.UUID(st["shop_id"]) for st in stops_out}]
        payload = {"plan_id": str(rp.id), "version": version, "date": day.isoformat(), "stops": stops_out,
                   "changed_stop_ids": [st["stop_id"] for st in stops_out], "removed_shop_ids": removed}
        aud_shops = tuple({uuid.UUID(st["shop_id"]) for st in stops_out} | {uuid.UUID(x) for x in removed})
        ctx.drafts.append(EventDraft(type="route.updated", entity="route_plan", entity_id=str(rp.id),
                                     audiences=[ctx.route_ch, f"delivery:{ctx.route.id}"] +
                                     [f"shop:{x}" for x in aud_shops], payload=payload, entity_version=version))
        if cycle is not None:
            ctx.step(cycle, "route", f"Route for {day.strftime('%A')} {day_label(day)} updated (version {version}): "
                                     f"{plural(len(pick), 'pick-up')}, then {plural(len(drop), 'drop')}. Sent to the delivery app.",
                     None, plan_id=str(rp.id), version=version)


async def item_names(s: AsyncSession, distributor_id: uuid.UUID, ids: set[str]) -> dict[str, str]:
    from app.models.tables import CatalogueItem
    if not ids:
        return {}
    rows = (await s.exec(select(CatalogueItem).where(CatalogueItem.distributor_id == distributor_id,
                                                     col(CatalogueItem.id).in_(list(ids))))).all()
    return {c.id: f"{c.name} {c.pack}" for c in rows}




# ---------------------------------------------------------------- a failed stop: the new van day needs both owners


RESCHEDULE_KEY = "request.reschedule"
STOP_WHY = {"shop_closed": "the shop was closed", "owner_absent": "the owner was not there",
            "owner_refused": "the owner said the count was not right"}


async def trace_cycle(ctx: Ctx) -> AgentCycle | None:
    """Where delivery lines go in the day book: the open cycle, else the route's latest."""
    s = ctx.session
    return await open_cycle(s, ctx.route.id) or (await s.exec(select(AgentCycle).where(
        AgentCycle.route_id == ctx.route.id).order_by(col(AgentCycle.created_at).desc()))).first()


def van_words(d: date) -> str:
    return f"{d.strftime('%A')} {day_label(d)}"


async def fail_stop(ctx: Ctx, stop: Stop, reason: str) -> dict:
    """The van could not finish a stop (shop closed). Recorded at once; nothing on the route moves yet (AGENTS.md §5,
    task c3). Each move on the stop that can still sell in time at the receiver gets the next van day **staged**
    (`pending_run_on`) and both its owners are asked; the day changes only after both say yes (`settle_reschedule`).
    A move that would expire before that day is cancelled now (reservation released, drafts voided): nothing new is
    promised, its stock goes back to the planner, and the failed day's route is rebuilt without its other stop. A move
    already waiting on its owners is not asked twice (it is listed as `waiting` in the audit row)."""
    s = ctx.session
    rp = await s.get(RoutePlan, stop.route_plan_id)
    assert rp is not None
    stop.status, stop.fail_reason, stop.version, stop.updated_at = "retry", reason, stop.version + 1, ctx.now
    s.add(stop)
    dist = await ctx.dist()
    min_sell = int((dist.policy or {}).get("min_sell_days", 7))
    move_ids = [uuid.UUID(i["move_id"]) for i in stop.items]
    # A failed drop of a picked-up move (task 26): the units stay in the van and its owners are asked the same way.
    ok = ("approved",) if stop.action == "pick_up" else ("approved", "picked_up")
    moves = list((await s.exec(select(Move).where(col(Move.id).in_(move_ids), col(Move.status).in_(ok))
                               .order_by(Move.id).with_for_update())).all())
    new_day = next_visit(ctx.route.visit_days, max(rp.run_on, ctx.today))  # a late report never proposes a past day
    cycle = await open_cycle(s, ctx.route.id)
    log_cycle = await trace_cycle(ctx)
    shop = await ctx.shop_name(stop.shop_id)
    why = STOP_WHY.get(reason, "of a problem")
    names = await item_names(s, ctx.route.distributor_id, {m.item_id for m in moves})
    # Moves whose owners were already asked about this van day (the other leg failed first). They are not asked
    # again, whatever they answered: a No stands until the office asks again.
    asked = set((await s.exec(select(Request.move_id).where(
        col(Request.move_id).in_([m.id for m in moves] or [uuid.uuid4()]), Request.kind == "reschedule",
        Request.message_params["from_on"].astext == rp.run_on.isoformat()))).all())
    staged, cancelled, waiting, in_van = [], [], [], []
    for m in moves:
        if m.run_on != rp.run_on:
            continue  # the owners already moved it to another van day
        if m.pending_run_on is not None or m.id in asked:
            waiting.append(m)  # the other stop of this move failed first: its owners are already asked
            # Nothing about the move changes (same version), but the office's delivery view must hear of the failure.
            ctx.event("move.updated", "move", m.id, move_payload(m, "awaiting_owners" if m.pending_run_on else
                                                                 "stop_failed"),
                      shops=(m.from_shop_id, m.to_shop_id), version=m.version)
            continue
        expiry = (await s.exec(select(Batch.expiry_on).join(Lot, Lot.batch_id == Batch.id)
                               .where(Lot.id == m.lot_id))).one()
        if (expiry - new_day).days < min_sell and m.status == "picked_up":
            in_van.append(m)  # picked up already: nothing to release; the office decides where it goes
            continue
        if (expiry - new_day).days < min_sell:
            await cancel_move(ctx, log_cycle, m, "expires_before_next_visit", None)
            cancelled.append(m)
            continue
        m.pending_run_on, m.version, m.updated_at = new_day, m.version + 1, ctx.now
        s.add(m)
        ctx.event("move.updated", "move", m.id, move_payload(m, "awaiting_owners"),
                  shops=(m.from_shop_id, m.to_shop_id), version=m.version)
        staged.append(m)
    audit(s, ctx.route.distributor_id, ctx.actor, "stop.failed", "stop", stop.id,
          {"reason": reason, "staged": [str(m.id) for m in staged], "waiting": [str(m.id) for m in waiting],
           "rescheduled": [], "cancelled": [str(m.id) for m in cancelled], "next_visit_on": new_day,
           **({"in_van": [str(m.id) for m in in_van]} if in_van else {}),
           "shop_id": str(stop.shop_id),
           "route_id": str(ctx.route.id), "run_on": rp.run_on})
    if log_cycle is not None:
        parts = [f"The van couldn't finish the stop at {shop} because {why}."]
        if staged:
            parts.append(f"{plural(len(staged), 'move')} can go on {van_words(new_day)}'s van once both owners say "
                         "yes; asked them. Until then their van day does not change.")
        if waiting:
            parts.append(f"The owners of {plural(len(waiting), 'move')} were already asked about this.")
        if in_van:
            parts.append(f"{plural(len(in_van), 'move')} would expire before then and is already in the van; "
                         "the office decides where it goes.")
        if cancelled:
            held = " and those waiting for their owners" if staged or any(m.pending_run_on for m in waiting) else ""
            parts.append(f"{plural(len(cancelled), 'move')} would expire before then, so cancelled and the drafts "
                         f"voided. {van_words(rp.run_on)}'s route was rebuilt without the cancelled moves{held}.")
        elif staged:
            parts.append("The route stays as it is.")
        ctx.step(log_cycle, "recover", " ".join(parts), None, stop_id=str(stop.id), staged=len(staged),
                 cancelled=len(cancelled), next_visit_on=new_day.isoformat(),
                 **({"recovery_owed": True} if cancelled and cycle is not None and cycle.id == log_cycle.id else {}))
    if staged:
        assert log_cycle is not None  # a move exists, so the cycle that planned it does
        mem = await active_memory(s, list({m.from_shop_id for m in staged} | {m.to_shop_id for m in staged}), ctx.now)
        for m in staged:
            await ask_reschedule(ctx, log_cycle, m, names.get(m.item_id, m.item_id), rp.run_on, new_day, mem,
                                 stop.id)
    if cancelled:
        # A cancelled move's other stop leaves the failed day's list (task c4). Staged moves ride no van while their
        # owners are asked, so the rebuild leaves them off too; their van day (`run_on`) does not change.
        await rebuild_route_plans(ctx, log_cycle, {rp.run_on})
    if cancelled and cycle is None:
        c = new_cycle(ctx, "recovery")
        await s.flush()
        ctx.step(c, "recover", "Planning again for stock freed by the failed stop.", None)
    return {"staged": [str(m.id) for m in staged], "cancelled": [str(m.id) for m in cancelled],
            "waiting": [str(m.id) for m in waiting if m.pending_run_on is not None], "next_visit_on": new_day}


async def ask_reschedule(ctx: Ctx, cycle: AgentCycle, m: Move, label: str, from_day: date, to_day: date,
                         mem: list[ShopMemory], stop_id: uuid.UUID) -> None:
    """Ask both owners of a move about its new van day. The same words for both: item, quantity and the two days,
    never the other shop's name or prices (a receiver learns nothing about the giver)."""
    change = str(uuid.uuid4())
    params = {"qty": m.approved_qty, "item": label, "item_id": m.item_id, "from_on": from_day.isoformat(),
              "van_on": to_day.isoformat(), "change": change, "stop_id": str(stop_id)}
    text = (f"{m.approved_qty} × {label} couldn't go on {van_words(from_day)}'s van. Move it to "
            f"{van_words(to_day)}'s van?")
    lot = await ctx.session.get(Lot, m.lot_id)
    for shop_id in (m.from_shop_id, m.to_shop_id):
        r = Request(distributor_id=m.distributor_id, proposal_id=m.proposal_id, move_id=m.id, lot_id=m.lot_id,
                    shop_id=shop_id, kind="reschedule", qty=m.approved_qty, unit_price_paise=0,
                    message_key=RESCHEDULE_KEY, message_params=dict(params), lot_version=lot.version if lot else 0,
                    expires_at=answer_by(to_day, ctx.now), status="pending")
        ctx.session.add(r)
        await ask(ctx, cycle, r, await ctx.shop_name(shop_id), text, mem, None)


async def listed_on(ctx: Ctx, move_id: uuid.UUID, day: date) -> bool:
    """Whether the latest route plan for `day` has a stop carrying this move."""
    s = ctx.session
    rp = (await s.exec(select(RoutePlan).where(RoutePlan.route_id == ctx.route.id, RoutePlan.run_on == day)
                       .order_by(col(RoutePlan.version).desc()))).first()
    if rp is None:
        return False
    stops = (await s.exec(select(Stop).where(Stop.route_plan_id == rp.id))).all()
    return any(i.get("move_id") == str(move_id) for st in stops for i in st.items)


async def reschedule_pair(s: AsyncSession, req: Request) -> list[Request]:
    """The two questions (giver and receiver) asked about the same new van day."""
    rows = (await s.exec(select(Request).where(Request.move_id == req.move_id, Request.kind == "reschedule")
                         .order_by(Request.id).with_for_update())).all()
    return [r for r in rows if r.message_params.get("change") == req.message_params.get("change")]


async def settle_reschedule(ctx: Ctx, req: Request, simulated: bool) -> None:
    """One owner answered (or did not, by the deadline) about a failed stop's new van day.
    Both yes → the move goes on the new day and that day's route is rebuilt and sent to the delivery app.
    A no or no answer → the staged day is dropped, the other question is withdrawn and the move keeps its old day;
    if that day passes without a pick-up, the sweep cancels the move (`cancel_never_left`).
    One yes → wait for the other owner; nothing on the route changes."""
    s = ctx.session
    m = (await s.exec(select(Move).where(Move.id == req.move_id).with_for_update()
                      .execution_options(populate_existing=True))).one()
    to_day = date.fromisoformat(req.message_params["van_on"])
    from_day = date.fromisoformat(req.message_params["from_on"])
    if m.status not in ("approved", "picked_up") or m.pending_run_on != to_day:
        return  # withdrawn meanwhile (the move was cancelled): nothing left to settle
    pair = await reschedule_pair(s, req)
    cycle = await trace_cycle(ctx)
    who = await ctx.shop_name(req.shop_id)
    label = req.message_params.get("item", "the item")
    what = f"{m.approved_qty} × {label}"
    answers = (await s.exec(select(Answer.user_id, AppUser.role).join(AppUser, AppUser.id == Answer.user_id)
                            .where(col(Answer.request_id).in_([r.id for r in pair])))).all()
    sim = simulated or any(role != Role.shop_owner for _, role in answers)
    note = " (Demo answer from the dashboard.)" if simulated else ""
    data: dict[str, Any] = {"move_id": str(m.id), "request_id": str(req.id), **({"simulated": True} if simulated else {})}

    def step(kind: str, msg: str, **more: Any) -> None:
        if cycle is not None:
            ctx.step(cycle, kind, msg, None, **{**data, **more})

    if req.status in ("declined", "expired"):
        for r in pair:
            if r.status == "pending":
                await cancel_request(ctx, r, "offer_changed")
        m.pending_run_on, m.version, m.updated_at = None, m.version + 1, ctx.now
        s.add(m)
        ctx.event("move.updated", "move", m.id, move_payload(m, "reschedule_declined"),
                  shops=(m.from_shop_id, m.to_shop_id), version=m.version)
        audit(s, m.distributor_id, None, "move.reschedule_declined", "move", m.id,
              {"by_shop_id": req.shop_id, "from_run_on": from_day, "to_run_on": to_day,
               "expired": req.status == "expired", **({"simulated": True} if simulated else {})})
        said = (f"No answer from {who} by the deadline about moving {what} to {van_words(to_day)}'s van."
                if req.status == "expired" else f"{who} said no to moving {what} to {van_words(to_day)}'s van.")
        if m.status == "picked_up":
            then = f"It stays on {van_words(from_day)}'s list, in the van; the office decides what next."
        elif from_day >= ctx.today:
            then = (f"It stays on {van_words(from_day)}'s list; if it isn't picked up that day, the agent cancels it "
                    "and plans again.")
        else:
            then = f"{van_words(from_day)}'s van is over, so the agent cancels it and plans again."
        step("decline", f"{said} {then}{note}")
        # It stays on its day: if a rebuild of that day left it off while its owners were asked, put it back
        # (its failed stop keeps its failed state, see `rebuild_route_plans`). No date moves (task c4). A day that is
        # already over is history: it is not rebuilt, so no route update or push goes out about a past van.
        if from_day >= ctx.today and not await listed_on(ctx, m.id, from_day):
            await rebuild_route_plans(ctx, cycle, {from_day})
        return
    if req.status != "accepted":
        return
    # Both owners, each once, for this very change: the giver's and the receiver's question, from the move's day.
    both = (len(pair) == 2 and {r.shop_id for r in pair} == {m.from_shop_id, m.to_shop_id}
            and m.run_on == from_day)
    if both and all(r.status == "accepted" for r in pair):
        m.run_on, m.pending_run_on, m.version, m.updated_at = to_day, None, m.version + 1, ctx.now
        s.add(m)
        ctx.event("move.updated", "move", m.id, move_payload(m, "rescheduled"),
                  shops=(m.from_shop_id, m.to_shop_id), version=m.version)
        detail = {"from_run_on": from_day, "to_run_on": to_day, "approved_by": sorted({str(u) for u, _ in answers})}
        audit(s, m.distributor_id, None, "move.rescheduled", "move", m.id,
              {**detail, "simulated": True} if sim else detail)
        said = "Both answers are in (demo answers from the dashboard)" if sim else "Both owners said yes"
        step("commit", f"{said}: {what} goes on {van_words(to_day)}'s van.", **({"simulated": True} if sim else {}))
        # Both days: the move leaves the old day's list and joins the new one, so it is never listed twice (task c4).
        # The old day only while it is not over: a past van's plan is history and gets no route update or push.
        await rebuild_route_plans(ctx, cycle, {to_day} | ({from_day} if from_day >= ctx.today else set()))
        return
    step("approve", f"{who} agreed to move {what} to {van_words(to_day)}'s van. Waiting for the other owner.{note}")


# ---------------------------------------------------------------- the staged change as the API shows it


@dataclass
class RouteChange:
    move: Move
    from_run_on: date
    to_run_on: date
    state: str  # waiting_owners | approved | declined | expired | cancelled
    asks: list[Request]
    simulated: set[uuid.UUID] = field(default_factory=set)  # request ids answered from the dashboard's demo panel


async def route_changes(s: AsyncSession, move_ids: list[uuid.UUID]) -> dict[uuid.UUID, RouteChange]:
    """The latest new-van-day question per move (task c3), from its two requests."""
    if not move_ids:
        return {}
    reqs = (await s.exec(select(Request).where(col(Request.move_id).in_(move_ids), Request.kind == "reschedule")
                         .order_by(col(Request.created_at).desc(), Request.id))).all()
    latest: dict[uuid.UUID, list[Request]] = {}
    for r in reqs:
        assert r.move_id is not None
        group = latest.setdefault(r.move_id, [])
        if not group or group[0].message_params.get("change") == r.message_params.get("change"):
            group.append(r)
    moves = {m.id: m for m in (await s.exec(select(Move).where(col(Move.id).in_(list(latest))))).all()}
    asked = [r.id for group in latest.values() for r in group]
    sim = set((await s.exec(select(Answer.request_id).join(AppUser, AppUser.id == Answer.user_id).where(
        col(Answer.request_id).in_(asked or [uuid.uuid4()]), AppUser.role != Role.shop_owner))).all())
    out: dict[uuid.UUID, RouteChange] = {}
    for mid, asks in latest.items():
        m = moves[mid]
        st = {r.status for r in asks}
        if m.status == "cancelled" and m.run_on is not None and m.run_on.isoformat() == asks[0].message_params["from_on"]:
            state = "cancelled"  # after a No it stayed on its day and was then cancelled (ADR-038)
        elif m.pending_run_on is not None and "pending" in st:
            state = "waiting_owners"
        elif "declined" in st:
            state = "declined"
        elif "expired" in st:
            state = "expired"
        elif st == {"accepted"}:
            state = "approved"
        else:
            state = "cancelled"
        p = asks[0].message_params
        out[mid] = RouteChange(m, date.fromisoformat(p["from_on"]), date.fromisoformat(p["van_on"]), state,
                               sorted(asks, key=lambda r: (r.shop_id != m.from_shop_id, r.id)),
                               {r.id for r in asks if r.id in sim})
    return out
