"""The agent: run a cycle, owners' answers, memory, recovery, the route plan and the audit log (prompt 15).

Who sees what (ARCHITECTURE §8.1): the office reads cycles and moves; the accountant without the trace (it quotes
selling rates). A shop reads only its own requests and memory, and only its owner answers. Every answer and
approval is in the audit log.
"""
from __future__ import annotations

import json
import uuid
from collections.abc import Sequence
from datetime import date
from typing import Literal

from fastapi import APIRouter, Depends, Query, Request, Response, status
from fastapi.responses import JSONResponse
from sqlmodel import col, select
from sqlmodel.ext.asyncio.session import AsyncSession

from agent.rules import shown_params
from app.agent import handoff, service, worker
from app.agent.service import Ctx
from app.authz import (
    ACCOUNTANT,
    ADMIN,
    DRIVER,
    OFFICE,
    OWNER,
    SHOP_ROLES,
    Principal,
    get_route,
    lot_stand_in,
    principal,
    sees_shop,
)
from app.config import get_settings
from app.errors import ApiError, forbidden, not_found, responses
from app.models.base import utcnow
from app.models.enums import Role
from app.models.tables import (
    AgentCycle,
    Answer,
    AppUser,
    AuditEvent,
    Document,
    Event,
    Lot,
    Move,
    Proposal,
    Route,
    RoutePlan,
    Shop,
    ShopMemory,
    Stop,
)
from app.models.tables import (
    Request as AskRow,
)
from app.realtime.events import SHOP_APP_REQUEST_KINDS
from app.schemas_agent import (
    AgentCycleDetail,
    AgentCycleOut,
    AnswerCreate,
    AuditEventOut,
    AuditPage,
    ChangeAnswerOut,
    CyclePage,
    MoveOut,
    MovePage,
    ProposalOut,
    RecoveryOut,
    RecoveryPage,
    RequestOut,
    RequestPage,
    RouteChangeOut,
    RoutePlanOut,
    ShopMemoryOut,
    ShopMemoryPage,
    SimulatedAnswerIn,
    StopChangeOut,
    StopFail,
    StopFailOut,
    StopOut,
    TickIn,
    TickOut,
)
from app.seed.load import DISTRIBUTOR_ID
from app.writes import (
    EventDraft,
    IdempotencyKey,
    IdempotentReplay,
    audit,
    begin_idempotent,
    body_hash,
    commit_idempotent,
    route_write,
)

router = APIRouter(prefix="/v1", tags=["agent"])


async def shop_for_own_data(p: Principal, shop_id: uuid.UUID) -> Shop:
    """The office, or the shop's own owner and counter helpers. Anyone else: 404."""
    shop = await p.session.get(Shop, shop_id)
    if shop is None or shop.distributor_id != p.distributor_id:
        raise not_found("shop")
    if p.role in OFFICE or (p.reads_bill_lines and sees_shop(p, shop)):
        return shop
    raise not_found("shop")


async def _office_route(p: Principal, route_id: uuid.UUID) -> Route:
    route = await get_route(p, route_id)
    if p.role not in OFFICE:
        raise not_found("route")
    return route


# ---------------------------------------------------------------- cycles


@router.post("/routes/{route_id}/agent-cycles", response_model=AgentCycleOut, status_code=status.HTTP_202_ACCEPTED,
             operation_id="start_agent_cycle", responses=responses(401, 403, 404, 409))
async def start_cycle(route_id: uuid.UUID, request: Request, idempotency_key: IdempotencyKey = None,
                      p: Principal = Depends(principal)) -> AgentCycleOut:
    """Run agent. Queues a cycle; progress arrives as `agent.*` events on `route:{route_id}`. 409
    `cycle_in_progress` while another cycle on the route is not finished."""
    await _office_route(p, route_id)
    p.require(ADMIN)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(str(route_id)))

    async def mutate(route: Route) -> tuple[AgentCycleOut, list[EventDraft]]:
        if await service.open_cycle(p.session, route.id) is not None:
            raise ApiError(409, "cycle_in_progress", "The agent is already working on this route")
        ctx = Ctx(session=p.session, route=route, now=utcnow(), actor=p.id)
        cycle = service.new_cycle(ctx, "manual")
        await p.session.flush()
        audit(p.session, p.distributor_id, p.id, "agent.cycle_started", "agent_cycle", cycle.id, {"route_id": route.id})
        return AgentCycleOut.model_validate(cycle), ctx.drafts

    out = await route_write(request, p, route_id, mutate, idem, status_code=202)
    worker.wake(request.app.state)
    return out


@router.get("/routes/{route_id}/agent-cycles", response_model=CyclePage, operation_id="list_agent_cycles",
            responses=responses(401, 404))
async def list_cycles(route_id: uuid.UUID, limit: int = Query(20, ge=1, le=100),
                      p: Principal = Depends(principal)) -> CyclePage:
    await _office_route(p, route_id)
    rows = (await p.session.exec(select(AgentCycle).where(AgentCycle.route_id == route_id)
                                 .order_by(col(AgentCycle.created_at).desc()).limit(limit))).all()
    return CyclePage(items=[AgentCycleOut.model_validate(c) for c in rows])


@router.get("/routes/{route_id}/recoveries", response_model=RecoveryPage, operation_id="list_recoveries",
            responses=responses(401, 404))
async def list_recoveries(route_id: uuid.UUID, limit: int = Query(20, ge=1, le=100),
                          p: Principal = Depends(principal)) -> RecoveryPage:
    """The newest recoveries on the route, for the agent page: the LLM or Sarvam fell back, nothing was heard, a
    bill took one tap, an offline sale arrived from a phone's outbox (task 31 drills). Office roles only."""
    await _office_route(p, route_id)
    rows = (await p.session.exec(select(Event).where(Event.route_id == route_id, Event.type == "agent.step",
                                                     col(Event.payload)["step"].astext == "fallback",
                                                     # Only capture recoveries carry a stage; the WhatsApp
                                                     # escalations share the step name but are not recoveries.
                                                     col(Event.payload)["stage"].astext != "")
                                 .order_by(col(Event.seq).desc()).limit(limit))).all()
    ids = {uuid.UUID(str(e.payload["shop_id"])) for e in rows if e.payload.get("shop_id")}
    names = {s.id: s.name for s in (await p.session.exec(select(Shop).where(col(Shop.id).in_(ids)))).all()} \
        if ids else {}
    items = []
    for e in rows:
        sid = uuid.UUID(str(e.payload["shop_id"])) if e.payload.get("shop_id") else None
        items.append(RecoveryOut(seq=e.seq, occurred_at=e.occurred_at, shop_id=sid, shop_name=names.get(sid),
                                 stage=str(e.payload.get("stage", "")), fell_back_from=str(e.payload.get("from", "")),
                                 to=str(e.payload.get("to", "")), reason=str(e.payload.get("reason", ""))))
    return RecoveryPage(items=items)


@router.get("/agent-cycles/{cycle_id}", response_model=AgentCycleDetail, operation_id="get_agent_cycle",
            responses=responses(401, 404))
async def get_cycle(cycle_id: uuid.UUID, p: Principal = Depends(principal)) -> AgentCycleDetail:
    """One cycle with its rounds, moves, requests and the full trace (the accountant: no trace, no at-risk list)."""
    cycle = await p.session.get(AgentCycle, cycle_id)
    if cycle is None or cycle.distributor_id != p.distributor_id or p.role not in OFFICE:
        raise not_found("cycle")
    props = (await p.session.exec(select(Proposal).where(Proposal.cycle_id == cycle.id).order_by(Proposal.round))).all()
    moves = await service.cycle_moves(p.session, cycle.id)
    reqs = [r for r, _ in await service.cycle_requests(p.session, cycle.id)]
    full = p.role == ADMIN
    return AgentCycleDetail(**AgentCycleOut.model_validate(cycle).model_dump(),
                            at_risk=cycle.at_risk if full else [], trace=cycle.trace if full else [],
                            proposals=[ProposalOut.model_validate(x) for x in props],
                            moves=await moves_out(p.session, cycle.distributor_id, sorted(moves, key=lambda m: m.id)),
                            requests=[_for_viewer(p, r) for r in await requests_out(p.session, reqs, p)])


async def requests_out(session: AsyncSession, rows: Sequence[AskRow], viewer: Principal | None = None
                       ) -> list[RequestOut]:
    """Requests with their answers (accepted qty and time), one query for the lot. A shop viewer never gets another
    shop's lot id (minimal data, task 24b): a take's lot is the giver's, so it gets a stable stand-in instead."""
    ids = [r.id for r in rows]
    foreign: set[uuid.UUID] = set()
    if viewer is not None and viewer.role in SHOP_ROLES and rows:
        lot_shop = dict((await session.exec(select(Lot.id, Lot.shop_id).where(
            col(Lot.id).in_({r.lot_id for r in rows})))).all())
        foreign = {r.id for r in rows if lot_shop.get(r.lot_id) != r.shop_id}
    answers = {a.request_id: (a, role) for a, role in (await session.exec(
        select(Answer, AppUser.role).join(AppUser, AppUser.id == Answer.user_id)
        .where(col(Answer.request_id).in_(ids)))).all()} if ids else {}
    # A give the agent carried into a later round (no answer of its own) is as simulated as the yes it reused.
    sim_gives = {(r.proposal_id, r.lot_id) for r in rows
                 if r.kind == "give" and r.id in answers and answers[r.id][1] != Role.shop_owner}
    props = {r.proposal_id for r in rows}
    cycle_of = {pid: cid for pid, cid in (await session.exec(
        select(Proposal.id, Proposal.cycle_id).where(col(Proposal.id).in_(props)))).all()} if props else {}
    sim_lots = {(cycle_of.get(pid), lot) for pid, lot in sim_gives}
    docs = await _request_documents(session, rows)
    out = []
    for r in rows:
        a, role = answers.get(r.id, (None, None))
        carried_sim = a is None and r.kind == "give" and r.status == "accepted" \
            and (cycle_of.get(r.proposal_id), r.lot_id) in sim_lots
        out.append(RequestOut.model_validate(r).model_copy(update={
            "accepted_qty": a.accepted_qty if a else None, "answered_at": a.answered_at if a else None,
            "decline_reason": a.reason if a else None, "document_ids": docs.get(r.id, []),
            "message_params": shown_params(r.kind, r.message_params),
            "lot_id": lot_stand_in(r.id) if r.id in foreign else r.lot_id,
            "simulated": (a is not None and role != Role.shop_owner) or carried_sim}))
    return out


async def _request_documents(session: AsyncSession, rows: Sequence[AskRow]) -> dict[uuid.UUID, list[uuid.UUID]]:
    """Each request's drafts: a take's move; a give's moves of the same round and lot. Only drafts issued to the
    asked shop itself (`shop_id`): a receiver gets its invoice, never the giver's credit note or clearance bill, whose
    PDF names the giving shop (task 22 review)."""
    answered = [r for r in rows if r.status in ("accepted", "partial") and r.kind != "reschedule"]
    if not answered:
        return {}
    props = {r.proposal_id for r in answered}
    moves = (await session.exec(select(Move.id, Move.proposal_id, Move.lot_id)
                                .where(col(Move.proposal_id).in_(props)))).all()
    move_ids = [m for m, _, _ in moves]
    found = (await session.exec(select(Document).where(col(Document.move_id).in_(move_ids))
                                .order_by(col(Document.created_at)))).all() if move_ids else []
    by_move: dict[uuid.UUID, list[Document]] = {}
    for d in found:
        by_move.setdefault(d.move_id, []).append(d)  # type: ignore[arg-type]
    out: dict[uuid.UUID, list[uuid.UUID]] = {}
    for r in answered:
        if r.kind == "take":
            mine = [r.move_id] if r.move_id else []
        else:
            mine = [m for m, pid, lot in moves if pid == r.proposal_id and lot == r.lot_id]
        out[r.id] = [d.id for m in mine for d in by_move.get(m, [])
                     if d.shop_id == r.shop_id]
    return out


async def _masked_replay(p: Principal, role: Role, resp: Response) -> Response:
    """A stored request reply as a shop viewer may see it: another shop's lot id becomes the stand-in (task 24b).
    `role` is read before the write: the rollback before a replay expires `p.user`, and it can't be read after."""
    if role not in SHOP_ROLES or not isinstance(resp, JSONResponse):
        return resp
    body = json.loads(bytes(resp.body))
    if not isinstance(body, dict) or not {"id", "lot_id", "shop_id"} <= body.keys():
        return resp
    try:
        lot = await p.session.get(Lot, uuid.UUID(str(body["lot_id"])))
        own = lot is not None and lot.shop_id == uuid.UUID(str(body["shop_id"]))
        stand_in = str(lot_stand_in(uuid.UUID(str(body["id"]))))
    except ValueError:
        return resp
    if own:
        return resp
    return JSONResponse({**body, "lot_id": stand_in}, status_code=resp.status_code,
                        headers={"Idempotent-Replayed": "true"})


def _for_viewer(p: Principal, r: RequestOut) -> RequestOut:
    """The accountant never sees selling rates: drop the owner's message parameters (they quote them)."""
    return r if p.role != ACCOUNTANT else r.model_copy(update={"message_params": {}})


@router.post("/routes/{route_id}/agent/tick", response_model=TickOut, operation_id="agent_tick",
             responses=responses(401, 403, 404))
async def tick(route_id: uuid.UUID, body: TickIn, request: Request, idempotency_key: IdempotencyKey = None,
               p: Principal = Depends(principal)) -> TickOut:
    """Run the agent worker once on this route now: reminders, the WhatsApp fallback (Simulated), expiries and any
    queued round. The worker also does this by itself every few seconds. `now` is honoured only in demo mode."""
    await _office_route(p, route_id)
    p.require(ADMIN)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))
    simulated = body.now is not None and get_settings().demo_mode
    if body.now is not None and not simulated:
        raise forbidden("A simulated clock works only in demo mode.")
    await p.session.commit()
    steps = await worker.run_once(request.app.state, body.now if simulated else None, route_id)
    if simulated:
        audit(p.session, p.distributor_id, p.id, "agent.simulated_clock", "route", route_id, {"now": body.now})
    out = TickOut(steps=steps, simulated_clock=simulated)
    await commit_idempotent(p, idem, out, 200)
    return out


@router.get("/routes/{route_id}/moves", response_model=MovePage, operation_id="list_moves",
            responses=responses(401, 404))
async def list_moves(route_id: uuid.UUID, status_: str | None = Query(None, alias="status"),
                     p: Principal = Depends(principal)) -> MovePage:
    route = await _office_route(p, route_id)
    shop_ids = list((await p.session.exec(select(Shop.id).where(Shop.route_id == route_id))).all())
    q = select(Move).where(col(Move.from_shop_id).in_(shop_ids or [uuid.uuid4()]))
    if status_:
        q = q.where(Move.status == status_)
    # Newest van days first, and within a day the newest moves (ids are UUIDv7), so the 500-row cap drops old history,
    # never the coming week's moves (the weekly figure). Moves with no van day yet come last.
    rows = (await p.session.exec(q.order_by(col(Move.run_on).desc().nulls_last(), col(Move.id).desc())
                                 .limit(500))).all()
    return MovePage(items=await moves_out(p.session, route.distributor_id, rows))


async def moves_out(session: AsyncSession, distributor_id: uuid.UUID, rows: Sequence[Move]) -> list[MoveOut]:
    """Moves as the API shows them, each with its write-time Simulated flag (ADR-025), the same on every endpoint."""
    sim = await service.simulated_moves(session, distributor_id, [m.id for m in rows])
    return [MoveOut.model_validate(m).model_copy(update={"simulated": m.id in sim}) for m in rows]


# ---------------------------------------------------------------- requests and answers


@router.get("/shops/{shop_id}/requests", response_model=RequestPage, operation_id="list_shop_requests",
            responses=responses(401, 404))
async def shop_requests(shop_id: uuid.UUID, status_: str | None = Query("pending", alias="status"),
                        kind: Literal["give", "take", "reschedule", "all"] | None = Query(
                            None, description="Default: every kind the shop app shows (give, take and, since task "
                                              "24, a failed stop's new-van-day question `reschedule`)"),
                        p: Principal = Depends(principal)) -> RequestPage:
    """The shop's inbox: what the agent is asking it. Only this shop's own requests and numbers. `status=all` (or
    an empty value) lists every state, newest first: the app's past offers."""
    shop = await shop_for_own_data(p, shop_id)
    if p.role == ACCOUNTANT:
        raise not_found("shop")  # requests quote the shop's selling rate
    q = select(AskRow).where(AskRow.shop_id == shop.id)
    # By default the kinds the shop app renders: give and take offers and the reschedule Yes/No card (task 24).
    if kind is None:
        q = q.where(col(AskRow.kind).in_(sorted(SHOP_APP_REQUEST_KINDS)))
    elif kind != "all":
        q = q.where(AskRow.kind == kind)
    if status_ and status_ != "all":
        q = q.where(AskRow.status == status_)
    rows = (await p.session.exec(q.order_by(col(AskRow.created_at).desc()).limit(100))).all()
    return RequestPage(items=await requests_out(p.session, rows, p))


@router.get("/requests/{request_id}", response_model=RequestOut, operation_id="get_request", tags=["requests"],
            responses=responses(401, 404))
async def get_request(request_id: uuid.UUID, p: Principal = Depends(principal)) -> RequestOut:
    """One request, for a push notification or a deep link: the same access as the shop's inbox (its own owner and
    counter helpers, and the office admin). The accountant gets 404 (requests quote the shop's selling rate)."""
    req = await p.session.get(AskRow, request_id)
    if req is None or req.distributor_id != p.distributor_id or p.role == ACCOUNTANT:
        raise not_found("request")
    await shop_for_own_data(p, req.shop_id)
    return (await requests_out(p.session, [req], p))[0]


@router.post("/requests/{request_id}/answer", response_model=RequestOut, operation_id="answer_request",
             tags=["requests"], responses=responses(401, 403, 404, 409, 422))
async def answer(request_id: uuid.UUID, body: AnswerCreate, request: Request, idempotency_key: IdempotencyKey = None,
                 p: Principal = Depends(principal)) -> RequestOut:
    """Approve (accepted_qty = qty), Only N, or Decline (0). Only the asked shop's owner answers. 409
    `request_closed` when the request was cancelled, expired or superseded meanwhile."""
    role = p.role
    try:
        return await _answer(request_id, body, request, idempotency_key, p)
    except IdempotentReplay as replay:  # a stored reply is masked too, even one saved before task 24b
        raise IdempotentReplay(await _masked_replay(p, role, replay.response)) from None


async def _answer(request_id: uuid.UUID, body: AnswerCreate, request: Request, idempotency_key: IdempotencyKey,
                  p: Principal) -> RequestOut:
    req = await p.session.get(AskRow, request_id)
    if req is None or req.distributor_id != p.distributor_id:
        raise not_found("request")
    shop = await shop_for_own_data(p, req.shop_id)
    if p.role != OWNER:
        raise forbidden("Only the shop's owner approves an offer.")
    if body.accepted_qty > req.qty:
        raise ApiError(422, "validation_error", "Check the request", f"accepted_qty is at most {req.qty}")
    if body.reason is not None and body.accepted_qty != 0:
        raise ApiError(422, "validation_error", "Check the request", "a reason goes only with a Decline (accepted_qty 0)")
    _yes_or_no(req, body.accepted_qty)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))

    async def mutate(route: Route) -> tuple[RequestOut, list[EventDraft]]:
        fresh = (await p.session.exec(select(AskRow).where(AskRow.id == request_id).with_for_update()
                                      .execution_options(populate_existing=True))).one()
        if fresh.status != "pending":
            raise ApiError(409, "request_closed", "This offer changed", f"status {fresh.status}"
                           + (f" ({fresh.cancel_reason})" if fresh.cancel_reason else ""))
        now = utcnow()
        if now >= fresh.expires_at:  # past its deadline: the worker's sweep will close it; a late tap can't take it
            raise ApiError(409, "request_closed", "This offer changed", "expired")
        # A device clock (or an old outbox item) can't stretch the shop's learned answer time.
        tapped = min(max(body.answered_at or now, fresh.created_at), now)
        ctx = Ctx(session=p.session, route=route, now=now, actor=p.id)
        await service.apply_answer(ctx, fresh, body.accepted_qty, p.user, tapped, idempotency_key, body.channel,
                                   reason=body.reason)
        await p.session.flush()
        return (await requests_out(p.session, [fresh], p))[0], ctx.drafts

    out = await route_write(request, p, shop.route_id, mutate, idem)
    worker.wake(request.app.state)
    return out


@router.post("/demo/requests/{request_id}/answer", response_model=RequestOut, operation_id="simulate_answer",
             tags=["demo"], responses=responses(401, 403, 404, 409, 422))
async def simulate_answer(request_id: uuid.UUID, body: SimulatedAnswerIn, request: Request,
                          idempotency_key: IdempotencyKey = None, p: Principal = Depends(principal)) -> RequestOut:
    """**Simulated** owner answer, for a demo without the owner's phone at hand. Demo mode only, the demo
    distributor's admin only. The answer is recorded as the admin's (never as the owner's consent), the audit and
    the trace say "simulated", and no answer habit is learnt from it."""
    if not get_settings().demo_mode or p.distributor_id != DISTRIBUTOR_ID:
        raise not_found("endpoint")
    p.require(ADMIN)
    req = await p.session.get(AskRow, request_id)
    if req is None or req.distributor_id != p.distributor_id:
        raise not_found("request")
    shop = await p.session.get(Shop, req.shop_id)
    if shop is None:
        raise not_found("request")
    if body.accepted_qty > req.qty:
        raise ApiError(422, "validation_error", "Check the request", f"accepted_qty is at most {req.qty}")
    _yes_or_no(req, body.accepted_qty)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))

    async def mutate(route: Route) -> tuple[RequestOut, list[EventDraft]]:
        fresh = (await p.session.exec(select(AskRow).where(AskRow.id == request_id).with_for_update()
                                      .execution_options(populate_existing=True))).first()
        if fresh is None:  # a demo reset removed it meanwhile
            raise not_found("request")
        now = utcnow()
        if fresh.status != "pending" or (fresh.expires_at is not None and now >= fresh.expires_at):
            raise ApiError(409, "request_closed", "This offer changed", f"status {fresh.status}")
        ctx = Ctx(session=p.session, route=route, now=now, actor=p.id)
        audit(p.session, p.distributor_id, p.id, "demo.answer_simulated", "request", fresh.id,
              {"shop_id": fresh.shop_id, "accepted_qty": body.accepted_qty, "simulated": True})
        await service.apply_answer(ctx, fresh, body.accepted_qty, p.user, now, idempotency_key, "app",
                                   simulated=True)
        await p.session.flush()
        return (await requests_out(p.session, [fresh], p))[0], ctx.drafts

    out = await route_write(request, p, shop.route_id, mutate, idem)
    worker.wake(request.app.state)
    return out


def _yes_or_no(req: AskRow, accepted_qty: int) -> None:
    """A new van day (task c3) is a yes or a no: there is no "only some" of a day."""
    if req.kind == "reschedule" and accepted_qty not in (0, req.qty):
        raise ApiError(422, "validation_error", "Check the request",
                       f"a new van day is a yes (accepted_qty {req.qty}) or a no (0)")


# ---------------------------------------------------------------- memory


@router.get("/shops/{shop_id}/memory", response_model=ShopMemoryPage, operation_id="list_shop_memory",
            responses=responses(401, 404))
async def shop_memory(shop_id: uuid.UUID, p: Principal = Depends(principal)) -> ShopMemoryPage:
    """What the agent remembers about this shop: declines and caps (with expiry), usual answer time, channel."""
    shop = await shop_for_own_data(p, shop_id)
    if p.role == ACCOUNTANT:
        raise not_found("shop")
    # An owner's offer (p68) shows on the stock screen, not here: apps built before it know only these four kinds.
    rows = [m for m in await service.active_memory(p.session, [shop.id], utcnow()) if m.kind != "offer"]
    return ShopMemoryPage(items=[ShopMemoryOut.model_validate(m) for m in sorted(rows, key=lambda m: m.created_at)])


@router.delete("/shop-memory/{memory_id}", status_code=status.HTTP_204_NO_CONTENT, operation_id="forget_shop_memory",
               responses=responses(401, 403, 404))
async def forget(memory_id: uuid.UUID, request: Request, idempotency_key: IdempotencyKey = None,
                 p: Principal = Depends(principal)) -> Response:
    """Forget one memory (a mis-tapped "no", say). The admin or the shop's own owner."""
    row = await p.session.get(ShopMemory, memory_id)
    if row is None or row.distributor_id != p.distributor_id:
        raise not_found("memory")
    await shop_for_own_data(p, row.shop_id)
    if p.role not in (ADMIN, OWNER):
        raise forbidden()
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(str(memory_id)))
    audit(p.session, p.distributor_id, p.id, "memory.forgotten", "shop_memory", row.id,
          {"shop_id": row.shop_id, "kind": row.kind, "item_id": row.item_id, "note": row.note})
    await p.session.delete(row)
    await commit_idempotent(p, idem, None, 204)
    return Response(status_code=204)


# ---------------------------------------------------------------- route plan and a failed stop


@router.get("/routes/{route_id}/plan", response_model=RoutePlanOut, operation_id="get_route_plan",
            responses=responses(401, 404))
async def route_plan(route_id: uuid.UUID, run_on: date | None = None,
                     p: Principal = Depends(principal)) -> RoutePlanOut:
    """The latest route plan version for a van day (default: the next day with a plan)."""
    route = await get_route(p, route_id)
    q = select(RoutePlan).where(RoutePlan.route_id == route.id)
    if run_on:
        q = q.where(RoutePlan.run_on == run_on)
    else:
        from twin.store import route_today
        q = q.where(RoutePlan.run_on >= route_today(route))
    rp = (await p.session.exec(q.order_by(RoutePlan.run_on, col(RoutePlan.version).desc()))).first()
    if rp is None:
        raise not_found("plan")
    stops = (await p.session.exec(select(Stop).where(Stop.route_plan_id == rp.id).order_by(Stop.seq))).all()
    # New van days asked after a failed stop (task c3): the moves on this plan, and those proposed onto this day.
    shop_ids = list((await p.session.exec(select(Shop.id).where(Shop.route_id == route.id))).all())
    onto = (await p.session.exec(select(Move.id).where(Move.distributor_id == route.distributor_id,
                                                       Move.pending_run_on == rp.run_on,
                                                       col(Move.from_shop_id).in_(shop_ids or [uuid.uuid4()])))).all()
    # And any move asked about this day, even after a No left it on neither list (so a decided change never reads
    # as waiting on the next day's plan).
    asked = (await p.session.exec(select(AskRow.move_id).where(
        AskRow.distributor_id == route.distributor_id, AskRow.kind == "reschedule",
        col(AskRow.shop_id).in_(shop_ids or [uuid.uuid4()]),
        (AskRow.message_params["from_on"].astext == rp.run_on.isoformat())
        | (AskRow.message_params["van_on"].astext == rp.run_on.isoformat())))).all()
    ids = {uuid.UUID(i["move_id"]) for st in stops for i in st.items if i.get("move_id")} | set(onto)
    ids |= {m for m in asked if m is not None}
    found = await service.route_changes(p.session, sorted(ids))
    changes = [c for c in found.values() if rp.run_on in (c.from_run_on, c.to_run_on)]
    return RoutePlanOut(id=rp.id, route_id=rp.route_id, run_on=rp.run_on, version=rp.version,
                        driver_user_id=rp.driver_user_id,
                        stops=[StopOut.model_validate(s).model_copy(update={"change": _stop_change(s, found, rp.run_on)})
                               for s in stops],
                        changes=[_change_out(c) for c in sorted(changes, key=lambda c: c.move.id)],
                        awaiting_owners=any(c.state == "waiting_owners" for c in changes))


def _change_out(c: service.RouteChange) -> RouteChangeOut:
    m = c.move
    return RouteChangeOut(move_id=m.id, from_shop_id=m.from_shop_id, to_shop_id=m.to_shop_id, item_id=m.item_id,
                          qty=m.approved_qty, from_run_on=c.from_run_on, to_run_on=c.to_run_on, state=c.state,
                          answers=[ChangeAnswerOut(shop_id=r.shop_id, request_id=r.id, status=r.status,
                                                   simulated=r.id in c.simulated) for r in c.asks])


STATE_ORDER = ("waiting_owners", "declined", "expired", "cancelled", "approved")


def _stop_change(stop: Stop, found: dict[uuid.UUID, service.RouteChange], day: date) -> StopChangeOut | None:
    """A stop on the day it failed: where its moves' new van day stands, the most pressing state first."""
    mine = [found[m] for m in {uuid.UUID(i["move_id"]) for i in stop.items if i.get("move_id")}
            if m in found and found[m].from_run_on == day]
    if not mine:
        return None
    mine.sort(key=lambda c: (STATE_ORDER.index(c.state), c.move.id))
    top = mine[0]
    waiting = sorted({r.shop_id for c in mine if c.state == "waiting_owners" for r in c.asks if r.status == "pending"})
    declined = sorted({r.shop_id for c in mine for r in c.asks if r.status in ("declined", "expired")})
    return StopChangeOut(state=top.state, to_run_on=top.to_run_on, waiting_on_shop_ids=waiting,
                         declined_by_shop_ids=declined)


@router.post("/stops/{stop_id}/fail", response_model=StopFailOut, operation_id="fail_stop", tags=["delivery"],
             responses=responses(401, 403, 404, 409))
async def fail_stop(stop_id: uuid.UUID, body: StopFail, request: Request, idempotency_key: IdempotencyKey = None,
                    p: Principal = Depends(principal)) -> StopFailOut:
    """The van could not finish this stop (shop closed). Recorded at once. Each of its moves gets the next van day
    proposed and both its owners are asked; the route changes only after both say yes (AGENTS.md §5). A move that
    would expire before that day is cancelled and its stock planned again. Repeat with the same Idempotency-Key for
    the same answer; a second report without one is 409 `stop_closed`."""
    stop = await p.session.get(Stop, stop_id)
    if stop is None or stop.distributor_id != p.distributor_id:
        raise not_found("stop")
    rp = await p.session.get(RoutePlan, stop.route_plan_id)
    assert rp is not None
    await get_route(p, rp.route_id)
    if p.role not in (ADMIN, DRIVER):
        raise forbidden()
    if p.role == DRIVER and rp.driver_user_id != p.user.id:
        raise not_found("stop")  # only the plan's own driver (task 26), as for reading the plan
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))

    async def mutate(route: Route) -> tuple[StopFailOut, list[EventDraft]]:
        fresh = (await p.session.exec(select(Stop).where(Stop.id == stop_id).with_for_update()
                                      .execution_options(populate_existing=True))).one()
        if fresh.status == "awaiting_owner":
            # A count was waiting for the owner (task 26): it no longer stands.
            await handoff.supersede(p.session, await handoff.leg_deliveries(
                p.session, handoff.legs(fresh), fresh.action, lock=True), utcnow())
            fresh.status = "pending"
        if fresh.status != "pending":
            raise ApiError(409, "stop_closed", "This stop is already closed", f"status {fresh.status}")
        latest = (await p.session.exec(select(RoutePlan.version).where(
            RoutePlan.route_id == route.id, RoutePlan.run_on == rp.run_on).order_by(col(RoutePlan.version).desc()))).first()
        if latest != rp.version:
            raise ApiError(409, "plan_changed", "The route changed; refresh it", f"latest version {latest}")
        ctx = Ctx(session=p.session, route=route, now=utcnow(), actor=p.id)
        res = await service.fail_stop(ctx, fresh, body.reason)
        return StopFailOut(stop_id=fresh.id, status=fresh.status, rescheduled_move_ids=[],
                           cancelled_move_ids=[uuid.UUID(x) for x in res["cancelled"]],
                           next_visit_on=res["next_visit_on"],
                           pending_move_ids=[uuid.UUID(x) for x in res["staged"] + res["waiting"]],
                           awaiting_owners=bool(res["staged"] or res["waiting"])), ctx.drafts

    out = await route_write(request, p, rp.route_id, mutate, idem)
    worker.wake(request.app.state)
    return out


# ---------------------------------------------------------------- audit


@router.get("/audit-events", response_model=AuditPage, operation_id="list_audit_events", tags=["audit"],
            responses=responses(401, 403))
async def audit_events(entity: str | None = None, action: str | None = None, limit: int = Query(100, ge=1, le=500),
                       p: Principal = Depends(principal)) -> AuditPage:
    """Who approved, answered, exported, forgot or reported what, and when. Admin and accountant."""
    p.require(ADMIN, ACCOUNTANT)
    q = select(AuditEvent).where(AuditEvent.distributor_id == p.distributor_id)
    if entity:
        q = q.where(AuditEvent.entity == entity)
    if action:
        q = q.where(AuditEvent.action == action)
    rows = (await p.session.exec(q.order_by(col(AuditEvent.at).desc(), col(AuditEvent.id).desc()).limit(limit))).all()
    out = [AuditEventOut.model_validate(a) for a in rows]
    if p.role == ACCOUNTANT:  # a message text can quote a shop's selling rate: the accountant never sees those
        out = [a.model_copy(update={"detail": {k: v for k, v in a.detail.items() if k != "text"}})
               if "text" in a.detail else a for a in out]
    return AuditPage(items=out)
