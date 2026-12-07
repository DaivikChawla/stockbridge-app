"""Manual mode's tiles and changing a bill (task 21).

- `GET /shops/{id}/top-items`: the shop's most-sold items for the Manual tiles. Counted over the 30 days before
  today (IST), so the order is fixed for the day and hands learn the positions (board 04).
- `POST /sales/{id}/edit`: the owner (or the counter helper) changes a bill's items. Saved and cash bills within
  10 minutes; a flagged bill at any time. The same checksum runs again: a UPI bill is saved only if the new items
  add up to the amount paid. The old lines go back to their lots before the new ones are taken. Each change keeps
  the lines it replaced (`sale_edit`, shop data) and one `audit_event` row with totals only.

Only the shop's owner and its counter helpers (bills belong to the shop, ARCHITECTURE §8.1).
"""
from __future__ import annotations

import uuid
from datetime import datetime, time, timedelta

from fastapi import APIRouter, Depends, Query, Request
from sqlalchemy import func
from sqlmodel import col, select

from app import capture_flow as cf
from app.api.counter import counter_shop
from app.api.sales import _out, edit_window
from app.authz import Principal, principal
from app.errors import ApiError, not_found, responses
from app.models.base import utcnow
from app.models.tables import AuditEvent, Batch, KhataEntry, Lot, Route, Sale, SaleEdit, SaleLine, StockCount
from app.schemas import SaleEditIn, SaleOut, TopItemOut
from app.writes import EventDraft, IdempotencyKey, begin_idempotent, body_hash, route_write
from capture import checksum
from capture.capture import Line
from twin.store import IST

router = APIRouter(prefix="/v1", tags=["counter"])

TOP_DAYS = 30
SOLD = ("saved", "cash_confirmed")


def _start_of_today_ist(now: datetime) -> datetime:
    return datetime.combine(now.astimezone(IST).date(), time.min, tzinfo=IST)


@router.get("/shops/{shop_id}/top-items", response_model=list[TopItemOut], operation_id="list_top_items",
            responses=responses(401, 403, 404))
async def top_items(shop_id: uuid.UUID, limit: int = Query(12, ge=1, le=30),
                    p: Principal = Depends(principal)) -> list[TopItemOut]:
    """The shop's most-sold items (units, then bills, then name) over the 30 days before today, for the Manual tiles.
    A shop with little history gets the rest from its catalogue (cheapest first), with `units` 0."""
    shop = await counter_shop(p, shop_id)
    s = p.session
    end = _start_of_today_ist(utcnow())
    start = end - timedelta(days=TOP_DAYS)
    rows = (await s.exec(
        select(SaleLine.item_id, func.sum(SaleLine.qty), func.count(func.distinct(SaleLine.sale_id)))
        .join(Sale, Sale.id == SaleLine.sale_id)
        .where(SaleLine.shop_id == shop.id, col(Sale.status).in_(SOLD),
               Sale.client_created_at >= start, Sale.client_created_at < end)
        .group_by(SaleLine.item_id))).all()
    cat = await cf.load_catalogue(s, p.distributor_id)
    sold = [(item, int(units), int(bills)) for item, units, bills in rows if item in cat.by_id]
    sold.sort(key=lambda r: (-r[1], -r[2], cat.by_id[r[0]].label))
    out = [TopItemOut(item_id=i, units=u, bills=b) for i, u, b in sold[:limit]]
    if len(out) < limit:
        have = {o.item_id for o in out}
        rest = sorted((it for it in cat.by_id.values() if it.id not in have), key=lambda it: (it.price, it.label))
        out += [TopItemOut(item_id=it.id, units=0, bills=0) for it in rest[:limit - len(out)]]
    return out


@router.post("/sales/{sale_id}/edit", response_model=SaleOut, operation_id="edit_sale",
             responses=responses(401, 403, 404, 409, 422))
async def edit_sale(request: Request, sale_id: uuid.UUID, body: SaleEditIn, idempotency_key: IdempotencyKey = None,
                    p: Principal = Depends(principal)) -> SaleOut:
    """Change a bill's items. Saved and cash bills: within 10 minutes of being settled. A flagged bill: any time.
    A UPI bill keeps its amount paid: the new items must add up to it (422 `does_not_add_up`), except that a flagged
    bill may stay flagged. A cash bill takes the new total the owner confirmed (`confirmed_total_paise`). 409:
    `version_conflict` (changed meanwhile), `edit_window_closed`, `not_editable` (needs an answer or voided),
    `stock_counted` (the shelf was counted since). A cash bill on khata may change its total: the difference is
    added to the customer's khata as a line linked to the bill."""
    sale = await p.session.get(Sale, sale_id)
    if sale is None or sale.distributor_id != p.distributor_id:
        raise not_found("sale")
    shop = await counter_shop(p, sale.shop_id)
    cat = await cf.load_catalogue(p.session, p.distributor_id)
    unknown = [i.item_id for i in body.items if i.item_id not in cat.by_id]
    if unknown:
        raise ApiError(422, "unknown_item", "Not in this shop's catalogue", ", ".join(unknown))
    new_lines = [Line(i.qty, [i.item_id], "") for i in body.items]
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))

    async def mutate(route: Route) -> tuple[SaleOut, list[EventDraft]]:
        s = p.session
        fresh = (await s.exec(select(Sale).where(Sale.id == sale_id).with_for_update()
                              .execution_options(populate_existing=True))).one()
        await s.refresh(shop)
        if shop.route_id != route.id:
            raise ApiError(409, "route_changed", "The shop moved to another route; try again")
        cf.refuse_simulated_off(source=fresh.payment_source)  # a Simulated bill is not settled outside demo mode
        if fresh.version != body.version:
            raise ApiError(409, "version_conflict", "This bill changed; show it again")
        now = utcnow()
        editable, _ = edit_window(fresh, now)
        if not editable:
            if fresh.status in ("saved", "cash_confirmed"):
                raise ApiError(409, "edit_window_closed", "Bills can be changed for 10 minutes after they are saved")
            raise ApiError(409, "not_editable", "This bill can't be changed now")
        cash = fresh.payment_source == "cash"
        if cash:
            if not body.owner_confirmed:
                raise ApiError(422, "owner_confirmation_required", "A cash bill needs the owner's confirmation")
            res = checksum.reconcile(new_lines, None, catalogue=cat)
            if res.status != "cash_confirm" or body.confirmed_total_paise != res.heard_total:
                raise ApiError(409, "total_changed", "The total changed; check the bill again")
        else:
            res = checksum.reconcile(new_lines, fresh.paid_paise, catalogue=cat)
            if res.status != "match" and fresh.status == "saved":
                raise ApiError(422, "does_not_add_up", "These items don't add up to the amount paid",
                               f"items {res.heard_total} paise, paid {fresh.paid_paise} paise")
        # A cash bill on khata: the customer owes the new total. The change goes in as its own linked line (the
        # ledger is corrected by a new entry, never by rewriting an old one), in this same transaction.
        khata = (await s.exec(select(KhataEntry).where(KhataEntry.sale_id == fresh.id)
                              .order_by(col(KhataEntry.created_at)))).first()
        khata_change = res.heard_total - fresh.total_paise if khata is not None else 0
        old = list((await s.exec(select(SaleLine).where(SaleLine.sale_id == fresh.id)
                                 .order_by(SaleLine.id))).all())
        await _not_counted_since(s, fresh, {ln.item_id for ln in old} | {i.item_id for i in body.items})
        returned = await _give_back(s, fresh, old, now)
        before = [{"item_id": ln.item_id, "qty": ln.qty, "unit_price_paise": ln.unit_price_paise} for ln in old]
        before_total, before_status = fresh.total_paise, fresh.status
        events = await cf.write_bill(s, route, fresh, res, new_lines, update=True)
        if fresh.status == "flagged":
            fresh.question = {"owner_edited": True}  # the late-words retry never overwrites the owner's lines
            s.add(fresh)
        if returned:
            taken = next((e for e in events if e.type == "stock.changed"), None)
            if taken is None:
                events.append(EventDraft(type="stock.changed", entity="shop", entity_id=str(fresh.shop_id),
                                         audiences=[f"route:{route.id}", f"shop:{fresh.shop_id}"],
                                         payload={"shop_id": fresh.shop_id, "lot_ids": returned,
                                                  "reason": "sale_edit"}))
            else:
                taken.payload["lot_ids"] = list(dict.fromkeys([*returned, *taken.payload["lot_ids"]]))
        if khata is not None and khata_change != 0:
            s.add(KhataEntry(distributor_id=p.distributor_id, shop_id=fresh.shop_id,
                             customer_label=khata.customer_label, amount_paise=khata_change, sale_id=fresh.id,
                             noted_at=now, source="tap", created_by_user_id=p.id))
        s.add(SaleEdit(distributor_id=p.distributor_id, sale_id=fresh.id, shop_id=fresh.shop_id,
                       editor_user_id=p.id, editor_role=p.role, at=now, before=before,
                       before_total_paise=before_total, before_status=before_status,
                       after_total_paise=fresh.total_paise, after_status=fresh.status))
        # Office roles read audit detail: no amounts and no lines here, only what happened.
        s.add(AuditEvent(distributor_id=p.distributor_id, actor_user_id=p.id, action="sale.edited", entity="sale",
                         entity_id=str(fresh.id), at=now,
                         detail={"version": fresh.version, "before_status": before_status,
                                 "after_status": fresh.status}))
        await s.flush()
        return (await _out(p, [fresh], history=True))[0], events

    return await route_write(request, p, shop.route_id, mutate, idem)


async def _not_counted_since(s, sale: Sale, items: set[str]) -> None:
    """Refused if any of this shop's lots of the bill's items, before or after the change, was counted since the bill
    was made: the count already holds the truth, so giving units back would invent stock and taking them again (a
    flagged bill being fixed, or a new item) would take them twice. A person reconciles it from Stock."""
    since = sale.settled_at or sale.created_at
    counted = (await s.exec(
        select(StockCount.id).join(Lot, Lot.id == StockCount.lot_id).join(Batch, Batch.id == Lot.batch_id)
        .where(Lot.shop_id == sale.shop_id, col(Batch.item_id).in_(items), StockCount.status == "applied",
               StockCount.created_at > since))).first()
    if counted is not None:
        raise ApiError(409, "stock_counted", "The shelf was counted after this bill; it can't be changed here")


async def _give_back(s, sale: Sale, old: list[SaleLine], now: datetime) -> list[uuid.UUID]:
    """Put a settled bill's units back on the lots they came from, in lot id order."""
    took = sorted({ln.lot_id for ln in old if ln.lot_id is not None})
    if not took:
        return []
    lots = {lot.id: lot for lot in (await s.exec(select(Lot).where(col(Lot.id).in_(took)).order_by(Lot.id)
                                                 .with_for_update())).all()}
    for ln in old:
        lot = lots.get(ln.lot_id) if ln.lot_id is not None else None
        if lot is None:
            continue
        lot.qty += ln.qty
        lot.version += 1
        lot.stock_changed_at = lot.updated_at = now
        s.add(lot)
    await s.flush()
    return took
