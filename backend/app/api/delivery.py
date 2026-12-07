"""The delivery app's day (prompt 25): the route plan with shop names, places, batches and papers to hand over."""
from __future__ import annotations

import uuid
from datetime import date

from fastapi import APIRouter, Depends, Request
from sqlalchemy import text
from sqlmodel import col, select
from sqlmodel.ext.asyncio.session import AsyncSession

from app.agent import handoff, worker
from app.agent.service import Ctx
from app.authz import ADMIN, DRIVER, OWNER, Principal, forbidden, get_route, principal
from app.errors import ApiError, not_found, responses
from app.models.base import utcnow
from app.models.tables import Batch, Delivery, Distributor, Document, Handover, Lot, Route, RoutePlan, Shop, Stop
from app.schemas_delivery import (
    CountLine,
    DeliveryDocument,
    DeliveryItem,
    DeliveryPlanOut,
    DeliveryStop,
    StopCount,
    StopCountOut,
    StopOwnerAnswer,
    StopOwnerAnswerOut,
    WaitingCount,
    WaitingCountPage,
    WaitingLine,
)
from app.writes import IdempotencyKey, begin_idempotent, body_hash, make_record, route_write

router = APIRouter(prefix="/v1", tags=["delivery"])


async def snapshot(s: AsyncSession) -> None:
    """Read what follows as one snapshot (REPEATABLE READ, read only): the plan, its stops, batches, papers and counts
    agree even when a re-plan commits halfway through the read. Ends the auth read's transaction first."""
    if s.in_transaction():
        await s.commit()
    await s.exec(text("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ READ ONLY"))  # type: ignore[call-overload]


@router.get("/routes/{route_id}/delivery-plan", response_model=DeliveryPlanOut, operation_id="get_delivery_plan",
            responses=responses(401, 403, 404))
async def delivery_plan(route_id: uuid.UUID, run_on: date | None = None,
                        p: Principal = Depends(principal)) -> DeliveryPlanOut:
    """The latest plan version for a van day (default: the next day with a plan), for the plan's own delivery partner
    or a distributor admin. Other roles that can see the route get 403; another driver scoped to the route gets 404,
    as if there were no plan. Each stop carries its shop's name and place, each item its batch, and the drafts to hand over
    there (type and number). No prices."""
    route = await get_route(p, route_id)
    p.require(ADMIN, DRIVER)
    s = p.session
    await snapshot(s)
    q = select(RoutePlan).where(RoutePlan.route_id == route.id)
    if run_on:
        q = q.where(RoutePlan.run_on == run_on)
    else:
        from twin.store import route_today
        q = q.where(RoutePlan.run_on >= route_today(route))
    rp = (await s.exec(q.order_by(RoutePlan.run_on, col(RoutePlan.version).desc()))).first()
    if rp is None or (p.role == DRIVER and rp.driver_user_id != p.user.id):
        raise not_found("plan")
    stops = (await s.exec(select(Stop).where(Stop.route_plan_id == rp.id).order_by(Stop.seq))).all()
    shop_ids = {st.shop_id for st in stops}
    shops = {sh.id: sh for sh in (await s.exec(select(Shop).where(col(Shop.id).in_(shop_ids)))).all()} if shop_ids else {}
    lot_ids = {uuid.UUID(str(it["lot_id"])) for st in stops for it in st.items}
    batches: dict[uuid.UUID, Batch] = {}
    if lot_ids:
        rows = (await s.exec(select(Lot.id, Batch).join(Batch, Batch.id == Lot.batch_id)
                             .where(col(Lot.id).in_(lot_ids), Lot.distributor_id == route.distributor_id))).all()
        batches = {lot_id: b for lot_id, b in rows}
    move_ids = {uuid.UUID(str(it["move_id"])) for st in stops for it in st.items}
    docs: list[Document] = []
    if move_ids:
        docs = list((await s.exec(select(Document).where(col(Document.move_id).in_(move_ids),
                                                         Document.distributor_id == route.distributor_id,
                                                         Document.status != "void")
                                  .order_by(Document.number))).all())
    dist = await s.get(Distributor, route.distributor_id)
    # The counts on this day (task 26): waiting for the owner, or confirmed; and which papers went with which leg.
    counted: dict[tuple[str, str], int] = {}
    waiting: dict[tuple[str, str], uuid.UUID] = {}  # (move, action) -> the count waiting for its owner
    handed: set[tuple[str, str, str]] = set()  # (move, action, document)
    if move_ids:
        for d in (await s.exec(select(Delivery).where(col(Delivery.move_id).in_(move_ids),
                                                      col(Delivery.status).in_(("submitted", "confirmed"))))).all():
            counted[(str(d.move_id), d.kind)] = d.counted_qty
            handed |= {(str(d.move_id), d.kind, str(x)) for x in d.paper_ids}
            if d.status == "submitted" and d.submission_id:
                waiting[(str(d.move_id), d.kind)] = d.submission_id

    out: list[DeliveryStop] = []
    for st in stops:
        sh = shops[st.shop_id]
        moves = {str(it.get("move_id")) for it in st.items}
        items = []
        for it in st.items:
            b = batches.get(uuid.UUID(str(it["lot_id"])))
            items.append(DeliveryItem(move_id=it["move_id"], item_id=it["item_id"], name=it.get("name") or it["item_id"],
                                      qty=int(it["qty"]), kind=it.get("kind") or st.action, lot_id=it["lot_id"],
                                      batch_code=b.batch_code if b else None, expiry_on=b.expiry_on if b else None))
        # A paper goes with a stop when it is for one of the stop's moves and the stop's shop is on it: a credit note
        # at the giver's pick-up, an invoice at the taker's drop, a clearance bill at both ends (seller and buyer).
        papers = [DeliveryDocument(id=d.id, type=d.type, number=d.number,  # type: ignore[arg-type]
                                   handed_over=(str(d.move_id), st.action, str(d.id)) in handed) for d in docs
                  if str(d.move_id) in moves and st.shop_id in (d.shop_id, d.counterparty_shop_id)]
        mine = {m: counted[(m, st.action)] for m in moves if (m, st.action) in counted}
        shown = mine if st.status in ("awaiting_owner", "done") and mine else None
        subs = {waiting[(m, st.action)] for m in moves if (m, st.action) in waiting}
        sub = next(iter(subs)) if st.status == "awaiting_owner" and len(subs) == 1 else None
        out.append(DeliveryStop(id=st.id, seq=st.seq, shop_id=st.shop_id, shop_name=sh.name, address=sh.address,
                                lat=sh.lat, lng=sh.lng, action=st.action, status=st.status,  # type: ignore[arg-type]
                                fail_reason=st.fail_reason, changed_in_version=st.changed_in_version,
                                counted=shown, submission_id=sub, items=items, documents=papers))
    return DeliveryPlanOut(plan_id=rp.id, route_id=route.id, route_name=route.name, run_on=rp.run_on,
                           version=rp.version, depot_lat=route.depot_lat, depot_lng=route.depot_lng,
                           synthetic=bool(dist and dist.is_synthetic), stops=out)


# ---------------------------------------------------------------- the hand-over (task 26)

async def _stop(p: Principal, stop_id: uuid.UUID) -> tuple[Stop, RoutePlan]:
    stop = await p.session.get(Stop, stop_id)
    if stop is None or stop.distributor_id != p.distributor_id:
        raise not_found("stop")
    rp = await p.session.get(RoutePlan, stop.route_plan_id)
    assert rp is not None
    return stop, rp


async def _driver_stop(p: Principal, stop_id: uuid.UUID) -> tuple[Stop, RoutePlan]:
    """The stop, for the plan's own driver only: the count is the driver's word, so an admin can't write or replace
    it (403). Another driver on the route gets 404, as for the plan."""
    stop, rp = await _stop(p, stop_id)
    await get_route(p, rp.route_id)
    p.require(DRIVER)
    if rp.driver_user_id != p.user.id:
        raise not_found("stop")
    return stop, rp


async def _latest(s: AsyncSession, route: Route, rp: RoutePlan) -> None:
    latest = (await s.exec(select(RoutePlan.version).where(RoutePlan.route_id == route.id,
                                                           RoutePlan.run_on == rp.run_on)
                           .order_by(col(RoutePlan.version).desc()))).first()
    if latest != rp.version:
        raise ApiError(409, "plan_changed", "The route changed; refresh it", f"latest version {latest}")


@router.post("/stops/{stop_id}/count", response_model=StopCountOut, operation_id="submit_stop_count",
             responses=responses(401, 403, 404, 409, 422))
async def submit_stop_count(stop_id: uuid.UUID, body: StopCount, request: Request,
                            idempotency_key: IdempotencyKey = None, p: Principal = Depends(principal)) -> StopCountOut:
    """The driver's count at a stop: every line, the batch checked, the papers handed over. Nothing moves in stock yet:
    the count waits for the stop's owner, who taps Confirm on their phone or reads out the code it shows. Counting
    again before the owner answers replaces the last count (and its code). A drop needs its pick-up done first.
    Moves whose van day is with their owners (a failed stop, task c3) or on another day are refused (422)."""
    stop, rp = await _driver_stop(p, stop_id)
    if body.plan_version != rp.version:
        raise ApiError(409, "plan_changed", "The route changed; refresh it", f"stop is on version {rp.version}")
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))
    counts = {line.move_id: line.counted_qty for line in body.lines}
    if len(counts) != len(body.lines):
        raise ApiError(422, "lines_mismatch", "Count every line on this stop once")

    async def mutate(route: Route) -> tuple[StopCountOut, list]:
        s = p.session
        fresh = (await s.exec(select(Stop).where(Stop.id == stop_id).with_for_update()
                              .execution_options(populate_existing=True))).one()
        if fresh.status not in ("pending", "awaiting_owner"):
            raise ApiError(409, "stop_closed", "This stop is already closed", f"status {fresh.status}")
        await _latest(s, route, rp)
        ctx = Ctx(session=s, route=route, now=utcnow(), actor=p.id)
        rows = await handoff.submit_count(ctx, fresh, rp, counts, body.handed_over_document_ids,
                                          idempotency_key or uuid.uuid4())
        assert rows[0].submission_id is not None
        return StopCountOut(stop_id=fresh.id, status="awaiting_owner", submission_id=rows[0].submission_id,
                            lines=[CountLine(move_id=k, counted_qty=v) for k, v in sorted(counts.items(),
                                                                                         key=lambda kv: str(kv[0]))]), \
            ctx.drafts

    return await route_write(request, p, rp.route_id, mutate, idem)


@router.post("/stops/{stop_id}/owner-answer", response_model=StopOwnerAnswerOut, operation_id="answer_stop_count",
             responses=responses(401, 403, 404, 409, 422, 429))
async def answer_stop_count(stop_id: uuid.UUID, body: StopOwnerAnswer, request: Request,
                            idempotency_key: IdempotencyKey = None,
                            p: Principal = Depends(principal)) -> StopOwnerAnswerOut:
    """The owner's answer to the driver's count (AGENTS.md §5: the owner approves every stock step).

    Every answer names the count it answers (`submission_id`). A count that is no longer the stop's current one (a
    recount, another door's count) is 409 `count_changed`; an answered one is 409 `not_waiting`.

    - The stop's own **shop owner** taps Confirm (`accept: true`) or Not right (`accept: false`).
    - The plan's **driver** sends `accept: true` with the four digits the owner read out from their phone. A wrong
      code is 422 `wrong_code`. The code lives 30 minutes (then 409 `code_expired`: the owner can still tap) and a
      door takes five tries a van day, over every recount (then 429). The driver reports a refusal through
      `POST /stops/{id}/fail` with `owner_refused`.

    Yes: stock moves (pick-up leaves the giver's lot, drop lands in the receiver's), the stop is done. A short pick-up
    re-plans the day so the drop carries what was picked. No: the count is disputed and the stop fails as
    `owner_refused`; both owners are asked about the next van day (task c3). 409 `not_waiting` when there is no
    count waiting."""
    stop, rp = await _stop(p, stop_id)
    by_code = False
    if p.role == OWNER:
        if stop.shop_id not in p.shop_ids:
            raise not_found("stop")
    elif p.role == DRIVER:
        await get_route(p, rp.route_id)
        if rp.driver_user_id != p.user.id:
            raise not_found("stop")
        if not body.accept:
            raise ApiError(422, "use_fail", "Report a refusal as a failed stop (owner_refused)")
        if body.code is None:
            raise ApiError(422, "code_required", "Type the code the owner reads out")
        by_code = True
    else:
        raise forbidden()
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))

    async def mutate(route: Route) -> tuple[StopOwnerAnswerOut, list]:
        s = p.session
        fresh = (await s.exec(select(Stop).where(Stop.id == stop_id).execution_options(populate_existing=True))).one()
        now = utcnow()
        h, rows = await handoff.open_handover(s, fresh, rp, body.submission_id, now)
        if by_code:
            if now >= h.code_expires_at:
                raise ApiError(409, "code_expired", "That code has expired",
                               "Ask the owner to tap Confirm on their phone, or count again for a new code.")
            if await handoff.door_attempts(s, h) >= handoff.CODE_MAX_ATTEMPTS:
                raise ApiError(429, "too_many_codes", "Too many wrong codes", "Ask the owner to tap Confirm on their phone.")
            h.code_attempts, h.version, h.updated_at = h.code_attempts + 1, h.version + 1, now
            s.add(h)
            if body.code != handoff.owner_code(h.id):
                wrong = ApiError(422, "wrong_code", "That code is not right", "Ask the owner to read it again.")
                # The try counts even though the answer fails, kept in the database. Its 422 is stored with the
                # same key in the same commit (task 24): a retry of this very request replays it, spending no try.
                if idem is not None:
                    s.add(make_record(idem, 422, wrong.problem.model_dump(exclude_none=True)))
                await s.commit()
                raise wrong
        elif body.code is not None and body.code != handoff.owner_code(h.id):
            raise ApiError(409, "count_changed", "The driver counted again", "Check the new count before you answer.")
        handoff.close_handover(s, h, "confirmed" if body.accept else "refused", now)
        ctx = Ctx(session=s, route=route, now=now, actor=p.id)
        if body.accept:
            res = await handoff.confirm(ctx, fresh, rp, rows, None if by_code else p.id, by_code)
            return StopOwnerAnswerOut(stop_id=fresh.id, status="done", replanned=res["replanned"]), ctx.drafts
        res = await handoff.refuse(ctx, fresh, rp, rows)
        return StopOwnerAnswerOut(stop_id=fresh.id, status="retry",
                                  awaiting_owners=bool(res["staged"] or res["waiting"])), ctx.drafts

    out = await route_write(request, p, rp.route_id, mutate, idem)
    worker.wake(request.app.state)
    return out


@router.get("/shops/{shop_id}/deliveries", response_model=WaitingCountPage, operation_id="list_shop_deliveries",
            responses=responses(401, 404))
async def shop_deliveries(shop_id: uuid.UUID, p: Principal = Depends(principal)) -> WaitingCountPage:
    """Counts at this shop waiting for its owner: the shop's own lines (item, batch, agreed and counted), the papers
    that go with the stop, and the code to read out to the driver. The shop's owner only."""
    shop = await p.session.get(Shop, shop_id)
    if shop is None or shop.distributor_id != p.distributor_id or p.role != OWNER or shop.id not in p.shop_ids:
        raise not_found("shop")
    s = p.session
    await snapshot(s)
    rows = (await s.exec(select(Delivery, Stop, Handover).join(Stop, Stop.id == Delivery.stop_id)
                         .join(Handover, Handover.id == Delivery.submission_id).where(
        Handover.shop_id == shop.id, Handover.status == "open", Delivery.status == "submitted")
        .order_by(Delivery.created_at))).all()
    by_sub: dict[uuid.UUID, tuple[Stop, Handover, list[Delivery]]] = {}
    for d, st, h in rows:
        by_sub.setdefault(h.id, (st, h, []))[2].append(d)
    out = []
    for st, h, ds in by_sub.values():
        names = {str(i["move_id"]): (i.get("name") or i["item_id"], i["item_id"], i["lot_id"]) for i in st.items}
        lots = {str(lid): b for lid, b in (await s.exec(select(Lot.id, Batch).join(Batch, Batch.id == Lot.batch_id)
                                                       .where(col(Lot.id).in_([uuid.UUID(str(v[2]))
                                                                               for v in names.values()])))).all()}
        lines = []
        for d in sorted(ds, key=lambda d: str(d.move_id)):
            name, item_id, lot_id = names.get(str(d.move_id), ("", "", ""))
            b = lots.get(str(lot_id))
            lines.append(WaitingLine(move_id=d.move_id, item_id=item_id, name=name,
                                     batch_code=b.batch_code if b else None, expected_qty=d.expected_qty,
                                     counted_qty=d.counted_qty))
        papers = [DeliveryDocument(id=x.id, type=x.type, number=x.number,  # type: ignore[arg-type]
                                   handed_over=any(str(x.id) in d.paper_ids for d in ds))
                  for x in await handoff.stop_papers(s, st)]
        out.append(WaitingCount(stop_id=st.id, submission_id=h.id, action=st.action, lines=lines,  # type: ignore[arg-type]
                                documents=papers, code=handoff.owner_code(h.id), code_expires_at=h.code_expires_at,
                                submitted_at=min(d.created_at for d in ds)))
    return WaitingCountPage(items=out)
