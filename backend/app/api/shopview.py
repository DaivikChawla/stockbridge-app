"""The shop's own stock view and its weekly report (task 23).

- `GET /shops/{id}/stock`: each item on the shelf with its lots, this shop's own selling rate, days of cover and the
  fate of every lot (sells in time, cutting close, will expire here, claim), most urgent first. Built from this shop's
  lots and sales only: no other shop's stock or rate is read, so nothing about another shop can leak into it.
- `GET /shops/{id}/weekly-report`: the last 7 IST days of this shop's bills, what sold most and least, the stock
  that was saved from expiring (its own credit notes, clearance bills and claims) and one suggestion.

The office reads stock through `/lots` and the twin; these two are the shop's own screens, so the office gets 404.
"""
from __future__ import annotations

import math
import uuid
from datetime import date, datetime, timedelta

from fastapi import APIRouter, Depends, Query
from fastapi import Request as HttpRequest
from sqlalchemy import func
from sqlalchemy.exc import DBAPIError
from sqlmodel import col, select

from app.agent.service import offered_by_lot
from app.api.stock import lot_views
from app.authz import HELPER, OFFICE, OWNER, Principal, get_shop, principal
from app.capture_flow import consent_live
from app.errors import ApiError, not_found, responses
from app.models.base import utcnow
from app.models.tables import (
    Batch,
    CatalogueItem,
    Distributor,
    Document,
    KhataEntry,
    Lot,
    Request,
    Route,
    Sale,
    SaleLine,
    Shop,
    ShopMemory,
)
from app.schemas_agent import (
    LotOfferIn,
    LotOfferOut,
    ReportDay,
    ReportItem,
    ReportSaved,
    ReportSuggestion,
    ShopStockOut,
    StockItemOut,
    StockLotOut,
    WeeklyReportOut,
)
from app.writes import IdempotencyKey, audit, begin_idempotent, body_hash, commit_idempotent
from twin.store import IST, ist_midnight, new_items, rolling_rates, route_today
from twin.twin import Lot as TwinLot
from twin.twin import Policy, RouteTwin

router = APIRouter(prefix="/v1")

SOLD = ("saved", "cash_confirmed")
CLOSE_DAYS = 3  # sells out with fewer days than this to spare: "cutting close"
LOW_EXTRA_DAYS = 2  # running low: lasts less than the next van day plus this
WEEK = 7
TOP_N = 3

FATE_ORDER = {"will_expire": 0, "claim": 0, "cutting_close": 1}
WORST = {"claim": 3, "will_expire": 2, "cutting_close": 1, "sells_in_time": 0}


async def _policy(p: Principal) -> tuple[Policy, bool]:
    dist = await p.session.get(Distributor, p.distributor_id)
    assert dist is not None
    return (Policy(**dist.policy) if dist.policy else Policy()), dist.is_synthetic


def lot_fate(twin: RouteTwin, lot: TwinLot, claimed: bool) -> tuple[str | None, int | None]:
    """One lot's fate at this shop's own pace, and the units left when it expires."""
    dte = lot.days_to_expiry(twin.today)
    if dte <= 0:
        return "claim", lot.qty  # past its date here: no shop can sell it (the agent drafts a claim for it)
    # Units already approved to leave on a move are not at risk here (as RouteTwin.at_risk counts them).
    unsold = twin.at_risk_units(lot)
    if unsold > 0 and dte > twin.policy.horizon_days:
        return None, None  # p87: as the agent, too far out to call: its pace will change before then
    if unsold > 0:
        too_late = dte - twin.policy.lead_days < twin.policy.min_sell_days
        return ("claim" if (too_late or claimed) else "will_expire"), unsold
    rate = twin.rate(lot.shop_id, lot.item_id)
    ahead = sum(x.free_qty for x in twin.shop_lots(lot.shop_id, lot.item_id) if x.expiry_day < lot.expiry_day
                or (x.expiry_day == lot.expiry_day and x.id < lot.id))
    if lot.free_qty == 0:
        return "sells_in_time", 0  # every unit is leaving on an approved move: nothing here to cut close
    sold_out_in = (ahead + lot.free_qty) / rate if rate > 0 else math.inf
    return ("cutting_close" if dte - sold_out_in < CLOSE_DAYS else "sells_in_time"), 0


def _urgency(it: StockItemOut) -> tuple:
    soonest = min((ln.days_to_expiry for ln in it.lots if ln.fate in ("will_expire", "claim")), default=10**6)
    if it.fate in ("will_expire", "claim"):
        return (0, soonest, it.name)
    if it.fate == "cutting_close":
        return (1, min(ln.days_to_expiry for ln in it.lots), it.name)
    if it.running_low and it.on_shelf > 0:
        return (2, it.days_of_cover or 0, it.name)
    if it.on_shelf == 0:
        return (3, 0, it.name)
    return (4, 0, it.name)


@router.get("/shops/{shop_id}/stock", response_model=ShopStockOut, operation_id="get_shop_stock", tags=["lots"],
            responses=responses(401, 403, 404))
async def shop_stock(shop_id: uuid.UUID, p: Principal = Depends(principal)) -> ShopStockOut:
    """The shop's shelf, most urgent first, with this shop's own selling rate and the fate of each lot. The owner
    and the shop's helpers; a JanAI Café helper sees the stock and fates but no sales figures."""
    shop = await get_shop(p, shop_id, OWNER, HELPER)
    route = await p.session.get(Route, shop.route_id)
    assert route is not None
    today = route_today(route)
    policy, synthetic = await _policy(p)
    views = [v for v in await lot_views(p, shop.id, today) if v.qty > 0 or v.reserved_qty > 0]
    sid = str(shop.id)
    rates = await rolling_rates(p.session, p.distributor_id, [shop.id], today, policy.rate_window_days)
    fresh = await new_items(p.session, p.distributor_id, [shop.id])
    history = bool(rates)
    twin = RouteTwin(route_name=route.name, depot=(0.0, 0.0), shops={}, policy=policy, rates=rates,
                     lots=[TwinLot(id=str(v.id), shop_id=sid, item_id=v.item_id, batch=v.batch_code, qty=v.qty,
                                   expiry_day=v.days_to_expiry, reserved_qty=v.reserved_qty) for v in views])
    sales = p.reads_bill_lines  # a café helper counts the shelf; the shop's sales are not theirs to read
    sold30 = await _sold(p, shop.id, ist_midnight(today - timedelta(days=30)), ist_midnight(today)) if sales else {}
    # A café helper gets a count-only view: lots, quantities and expiry. No fate (it comes from sales), no offer and
    # no claim (they are the owner's business).
    claims = dict((await p.session.exec(select(Document.lot_id, Document.id).where(
        Document.shop_id == shop.id, Document.distributor_id == p.distributor_id, Document.type == "brand_claim",
        col(Document.status).not_in(("void",))))).all()) if sales else {}
    waiting = (await p.session.exec(select(Request.lot_id, Request.id, Request.kind).where(
        Request.shop_id == shop.id, Request.distributor_id == p.distributor_id, Request.status == "pending",
        Request.expires_at > utcnow()).order_by(col(Request.created_at).desc()))).all() if sales else []
    by_lot_request = {}
    for lot_id, rid, kind in waiting:
        by_lot_request.setdefault(lot_id, (rid, kind))
    # A take offer is for another shop's lot: tie it to the item through the lot's batch.
    lot_items = await _lot_items(p, [lot_id for lot_id, _, _ in waiting])
    by_item_request: dict[str, tuple[uuid.UUID, str]] = {}
    for lot_id, rid, kind in waiting:
        item = lot_items.get(lot_id)
        if item is not None:
            by_item_request.setdefault(item, (rid, kind))
    cat = {c.id: c for c in (await p.session.exec(select(CatalogueItem).where(
        CatalogueItem.distributor_id == p.distributor_id))).all()}
    tl = {lt.id: lt for lt in twin.lots}
    offered = await offered_by_lot(p.session, [shop.id], utcnow()) if sales else {}

    grouped: dict[str, list] = {}
    for v in views:
        grouped.setdefault(v.item_id, []).append(v)
    items: list[StockItemOut] = []
    for item_id, vs in grouped.items():
        rate = twin.rate(sid, item_id) if sales else 0.0
        # With a sales history, an item that sold nothing is "not selling" (its stock will expire here). With no
        # history at all (a new shop) there is no pace to judge by: no fate, never a guess.
        # p87: an item the shop took in under a week ago, with no week of its own sales, gets no prediction either.
        has_rate = sales and history and (sid, item_id) not in fresh
        lots: list[StockLotOut] = []
        for v in vs:
            fate, unsold = lot_fate(twin, tl[str(v.id)], v.id in claims) if has_rate else (None, None)
            if sales and not has_rate and (v.id in claims or v.days_to_expiry <= 0):
                fate = "claim"  # no pace to judge by, but a claim is drafted or the date has passed
            lots.append(StockLotOut(lot_id=v.id, batch_code=v.batch_code, expiry_on=v.expiry_on,
                                    days_to_expiry=v.days_to_expiry, qty=v.qty, reserved_qty=v.reserved_qty,
                                    version=v.version, stock_changed_at=v.stock_changed_at, fate=fate,
                                    unsold_at_expiry=unsold, offered_qty=offered.get(str(v.id)) or None))
        on_shelf = sum(v.qty for v in vs)
        cover = round(on_shelf / rate, 1) if rate > 0 else None
        fates = [ln.fate for ln in lots if ln.fate]
        worst = max(fates, key=lambda f: WORST[f]) if fates else None
        claim_doc = next((claims[v.id] for v in vs if v.id in claims), None)
        req = next((by_lot_request[v.id] for v in vs if v.id in by_lot_request), None) or by_item_request.get(item_id)
        c = cat.get(item_id)
        items.append(StockItemOut(
            item_id=item_id, name=vs[0].item_name, pack=vs[0].pack, mrp_paise=c.mrp_paise if c else 0,
            on_shelf=on_shelf, per_day=round(rate, 2) if has_rate else None,
            days_of_cover=cover if sales else None, sold_30d=sold30.get(item_id, 0) if sales else None,
            fate=worst, running_low=cover is not None and cover < policy.lead_days + LOW_EXTRA_DAYS,
            waiting_request_id=req[0] if req else None, waiting_request_kind=req[1] if req else None,
            claim_document_id=claim_doc, lots=lots))
    # An item with a waiting take offer but nothing on the shelf: "sold out, an offer is waiting" (board).
    for item_id, (rid, kind) in by_item_request.items():
        if item_id not in grouped and kind == "take" and item_id in cat:
            c = cat[item_id]
            items.append(StockItemOut(item_id=item_id, name=c.name, pack=c.pack, mrp_paise=c.mrp_paise, on_shelf=0,
                                      sold_30d=sold30.get(item_id, 0) if sales else None, running_low=True,
                                      waiting_request_id=rid, waiting_request_kind=kind, lots=[]))
    items.sort(key=_urgency)
    return ShopStockOut(shop_id=shop.id, today=today, synthetic=synthetic, lead_days=policy.lead_days, items=items,
                        offer_min_days=policy.lead_days + policy.min_sell_days)


@router.post("/shops/{shop_id}/lots/{lot_id}/offer", response_model=LotOfferOut, operation_id="offer_lot",
             tags=["lots"], responses=responses(401, 403, 404, 409, 422))
async def offer_lot(shop_id: uuid.UUID, lot_id: uuid.UUID, body: LotOfferIn, request: HttpRequest,
                    idempotency_key: IdempotencyKey = None, p: Principal = Depends(principal)) -> LotOfferOut:
    """The owner asks the agent to move units of this lot to another shop on the route (p68). Nothing moves now: the
    agent plans it on its next run, other owners still say yes or no, and this owner still confirms the give. The
    offer lasts until the lot expires; 0 withdraws it. Only the shop's owner, and only while the shop shares stock."""
    shop = await get_shop(p, shop_id, OWNER)
    lot = await p.session.get(Lot, lot_id)
    if lot is None or lot.shop_id != shop.id or lot.distributor_id != p.distributor_id:
        raise not_found("lot")
    batch = await p.session.get(Batch, lot.batch_id)
    assert batch is not None
    free = lot.qty - lot.reserved_qty
    if body.qty:
        route = await p.session.get(Route, shop.route_id)
        assert route is not None
        policy, _ = await _policy(p)
        dte = (batch.expiry_on - route_today(route)).days
        if dte - policy.lead_days < policy.min_sell_days:  # the agent can't land it in time (with_offers skips it)
            raise ApiError(422, "too_close_to_expiry", "Too close to expiry to move",
                           f"A move needs {policy.lead_days + policy.min_sell_days} days; this batch has {dte}.")
    if body.qty > free:
        raise ApiError(422, "validation_error", "More than the shop can offer", f"at most {free} of this lot are free")
    if body.qty and not await consent_live(p.session, shop.id, "data_use"):
        raise ApiError(409, "not_sharing", "This shop doesn't share stock with the route yet",
                       "Turn on stock sharing in Settings first.")
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(f"{lot_id}:{body.qty}"))
    row = (await p.session.exec(select(ShopMemory).where(
        ShopMemory.shop_id == shop.id, ShopMemory.kind == "offer", ShopMemory.item_id == batch.item_id)
        .with_for_update())).first()
    lots = dict((row.value or {}).get("lots", {})) if row else {}
    if body.qty:
        lots[str(lot.id)] = body.qty
    else:
        lots.pop(str(lot.id), None)
    expires = ist_midnight(batch.expiry_on)
    note = f"asked to move {body.qty} of batch {batch.batch_code}" if body.qty else "withdrew an offer"
    try:
        if row is None and lots:
            p.session.add(ShopMemory(distributor_id=p.distributor_id, shop_id=shop.id, kind="offer",
                                     item_id=batch.item_id, value={"lots": lots}, note=note, expires_at=expires))
        elif row is not None and lots:
            row.value, row.note = {"lots": lots}, note
            row.expires_at = max(row.expires_at or expires, expires)
            row.version += 1
            row.updated_at = utcnow()
            p.session.add(row)
        elif row is not None:
            await p.session.delete(row)
        audit(p.session, p.distributor_id, p.id, "lot.offered", "lot", lot.id,
              {"shop_id": shop.id, "item_id": batch.item_id, "qty": body.qty})
        await p.session.flush()
    except DBAPIError as exc:  # the database hasn't had migration 0015 yet
        await p.session.rollback()
        raise ApiError(409, "not_available", "Offering stock isn't switched on yet", "Run migration 0015.") from exc
    out = LotOfferOut(lot_id=lot.id, offered_qty=body.qty,
                      note=("The agent will look for a shop that can sell these on its next run. You'll be asked to "
                            "confirm before anything leaves.") if body.qty else "Offer withdrawn.")
    await commit_idempotent(p, idem, out, 200)
    return out


async def _lot_items(p: Principal, lot_ids: list[uuid.UUID]) -> dict[uuid.UUID, str]:
    if not lot_ids:
        return {}
    rows = (await p.session.exec(select(Lot.id, Batch.item_id).join(Batch, Batch.id == Lot.batch_id).where(
        col(Lot.id).in_(lot_ids), Lot.distributor_id == p.distributor_id))).all()
    return dict(rows)


async def _sold(p: Principal, shop_id: uuid.UUID, start: datetime, end: datetime) -> dict[str, int]:
    rows = (await p.session.exec(
        select(SaleLine.item_id, func.sum(SaleLine.qty))
        .join(Sale, (Sale.id == SaleLine.sale_id) & (Sale.distributor_id == SaleLine.distributor_id))
        .where(SaleLine.shop_id == shop_id, SaleLine.distributor_id == p.distributor_id,
               col(Sale.status).in_(SOLD), Sale.client_created_at >= start, Sale.client_created_at < end)
        .group_by(SaleLine.item_id))).all()
    return {item: int(n) for item, n in rows}


# ---------------------------------------------------------------- weekly report


@router.get("/shops/{shop_id}/weekly-report", response_model=WeeklyReportOut, operation_id="get_weekly_report",
            tags=["reports"], responses=responses(401, 404, 422))
async def weekly_report(shop_id: uuid.UUID, end: date | None = Query(None, description="Last IST day (default today)"),
                        p: Principal = Depends(principal)) -> WeeklyReportOut:
    """The shop owner's week: sales, bills, UPI and cash, one total per day, what sold most and least, the stock
    saved from expiring, and one suggestion. Only the shop's owner (it holds the shop's money)."""
    shop = await p.session.get(Shop, shop_id)
    if shop is None or shop.distributor_id != p.distributor_id or p.role in OFFICE or p.role != OWNER \
            or shop.id not in p.shop_ids:
        raise not_found("shop")
    route = await p.session.get(Route, shop.route_id)
    today = route_today(route) if route else datetime.now(IST).date()  # the twin's day, as the stock screen uses
    last = end or today
    if last > today:
        raise ApiError(422, "validation_error", "Check the request", "end is in the future")
    start = last - timedelta(days=WEEK - 1)
    t0, t1 = ist_midnight(start), ist_midnight(last + timedelta(days=1))
    _, synthetic = await _policy(p)

    bills = (await p.session.exec(select(Sale).where(
        Sale.shop_id == shop.id, Sale.distributor_id == p.distributor_id,
        Sale.client_created_at >= t0, Sale.client_created_at < t1))).all()
    settled = [b for b in bills if b.status in SOLD]
    per_day = {start + timedelta(days=i): [0, 0] for i in range(WEEK)}
    for b in settled:
        d = b.client_created_at.astimezone(IST).date()
        if d in per_day:
            per_day[d][0] += b.total_paise
            per_day[d][1] += 1
    on_khata = set((await p.session.exec(select(KhataEntry.sale_id).where(
        KhataEntry.shop_id == shop.id, col(KhataEntry.sale_id).in_([b.id for b in settled] or [uuid.uuid4()])))).all())
    upi = sum(b.total_paise for b in settled if b.payment_source != "cash")
    khata = sum(b.total_paise for b in settled if b.payment_source == "cash" and b.id in on_khata)
    cash = sum(b.total_paise for b in settled if b.payment_source == "cash" and b.id not in on_khata)
    earlier = (await p.session.exec(select(func.count()).select_from(Sale).where(
        Sale.shop_id == shop.id, col(Sale.status).in_(SOLD), Sale.client_created_at < t0))).one()

    sold = await _sold(p, shop.id, t0, t1)
    shelf: dict[str, int] = {}
    for v in await lot_views(p, shop.id, today):
        shelf[v.item_id] = shelf.get(v.item_id, 0) + v.qty
    cat = {c.id: c for c in (await p.session.exec(select(CatalogueItem).where(
        CatalogueItem.distributor_id == p.distributor_id))).all()}

    def item(i: str) -> ReportItem:
        c = cat.get(i)
        return ReportItem(item_id=i, name=c.name if c else i, pack=c.pack if c else "", sold=sold.get(i, 0),
                          on_shelf=shelf.get(i, 0))

    top = [item(i) for i, _ in sorted(sold.items(), key=lambda kv: (-kv[1], kv[0]))[:TOP_N]]
    top_ids = {t.item_id for t in top}
    slow = [item(i) for i in sorted((i for i, q in shelf.items() if q > 0 and i not in top_ids),
                                    key=lambda i: (sold.get(i, 0), -shelf[i], i))[:TOP_N]]

    docs = (await p.session.exec(select(Document).where(
        Document.shop_id == shop.id, col(Document.type).in_(("credit_note", "clearance_bill", "brand_claim")),
        col(Document.status).not_in(("void",)), Document.created_at >= t0, Document.created_at < t1)
        .order_by(col(Document.created_at)))).all()
    saved = [ReportSaved(document_id=d.id, type=d.type, item_name=(d.lines[0].get("name", "") if d.lines else ""),
                         qty=sum(int(ln.get("qty", 0)) for ln in d.lines), amount_paise=d.amount_paise) for d in docs]

    waiting = (await p.session.exec(select(Request).where(
        Request.shop_id == shop.id, Request.status == "pending", Request.expires_at > utcnow(),
        Request.kind != "reschedule").order_by(col(Request.created_at).desc()))).first()
    suggestion = ReportSuggestion(kind="none")
    if waiting is not None:
        name = await _lot_name(p, waiting.lot_id)
        suggestion = ReportSuggestion(kind="answer_offer", request_id=waiting.id, item_name=name)
    elif slow and slow[0].sold == 0:
        suggestion = ReportSuggestion(kind="order_less", item_id=slow[0].item_id, item_name=slow[0].name)
    elif top:
        lead = (await _policy(p))[0].lead_days
        t = top[0]
        if t.on_shelf < (t.sold / WEEK) * (lead + LOW_EXTRA_DAYS):
            suggestion = ReportSuggestion(kind="order_more", item_id=t.item_id, item_name=t.name)

    return WeeklyReportOut(
        shop_id=shop.id, start=start, end=last, synthetic=synthetic, first_week=not settled and earlier == 0,
        simulated=any(b.payment_source == "simulated_upi" for b in settled),
        sales_paise=sum(b.total_paise for b in settled), bills=len(settled), upi_paise=upi, cash_paise=cash, khata_paise=khata,
        days=[ReportDay(day=d, sales_paise=v[0], bills=v[1]) for d, v in sorted(per_day.items())],
        top=top, slow=slow, saved=saved,
        saved_paise=sum(s.amount_paise for s in saved if s.type != "brand_claim"),
        claimed_paise=sum(s.amount_paise for s in saved if s.type == "brand_claim"),
        tapped=sum(1 for b in bills if b.taps > 0), flagged=sum(1 for b in bills if b.status == "flagged"),
        suggestion=suggestion)


async def _lot_name(p: Principal, lot_id: uuid.UUID) -> str | None:
    row = (await p.session.exec(select(CatalogueItem.name).join(Batch, Batch.item_id == CatalogueItem.id).join(
        Lot, Lot.batch_id == Batch.id).where(Lot.id == lot_id, CatalogueItem.distributor_id == p.distributor_id))).first()
    return row


__all__ = ["router", "lot_fate"]
