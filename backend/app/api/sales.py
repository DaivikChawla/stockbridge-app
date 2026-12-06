"""Reading sales. Writing them (the counter flow) is prompt 14.

Bills belong to the shop: only its owner and its counter helpers read them. For anyone else, including the
distributor, bills don't exist (404), as in ARCHITECTURE §8.1. The distributor gets item totals per day
from the route snapshot (prompt 13), never bill lines.
"""
from __future__ import annotations

import uuid
from datetime import datetime, timedelta

from fastapi import APIRouter, Depends, Query
from pydantic import AwareDatetime
from sqlalchemy import tuple_
from sqlmodel import col, select

from app.api.stock import _cursor
from app.authz import HELPER, Principal, principal, sees_shop
from app.errors import ApiError, not_found, responses
from app.models.base import utcnow
from app.models.tables import AppUser, KhataEntry, PaymentEvent, Sale, SaleEdit, SaleLine, Shop
from app.schemas import SaleEditOut, SaleLineOut, SaleOut, SalePage

EDIT_WINDOW = timedelta(minutes=10)  # a saved or cash bill can be changed this long after it was made (task 21)
EDITABLE_ANY_TIME = ("flagged",)     # a bill that doesn't add up is the owner's to fix, whenever they get to it
EDITABLE_IN_WINDOW = ("saved", "cash_confirmed")


def edit_window(sale: Sale, now: datetime) -> tuple[bool, datetime | None]:
    """Whether the bill can be changed now, and until when (None: no limit, or not at all)."""
    if sale.status in EDITABLE_ANY_TIME:
        return True, None
    if sale.status in EDITABLE_IN_WINDOW:
        until = (sale.settled_at or sale.created_at) + EDIT_WINDOW
        return (True, until) if now < until else (False, None)
    return False, None

router = APIRouter(prefix="/v1", tags=["sales"])


async def _shop_for_sales(p: Principal, shop_id: uuid.UUID) -> Shop:
    shop = await p.session.get(Shop, shop_id)
    if shop is None or shop.distributor_id != p.distributor_id or not p.reads_bill_lines or not sees_shop(p, shop):
        raise not_found("shop")
    return shop


async def _out(p: Principal, sales: list[Sale], *, history: bool = False) -> list[SaleOut]:
    ids = [s.id for s in sales]
    lines: dict[uuid.UUID, list[SaleLine]] = {i: [] for i in ids}
    edits: dict[uuid.UUID, list[SaleEdit]] = {i: [] for i in ids}
    apps: dict[uuid.UUID, str] = {}
    helpers: set[uuid.UUID] = set()
    khata: set = set()
    if ids:
        ses = p.session
        for ln in (await ses.exec(select(SaleLine).where(col(SaleLine.sale_id).in_(ids)).order_by(SaleLine.id))).all():
            lines[ln.sale_id].append(ln)
        for e in [] if not history else (await ses.exec(select(SaleEdit).where(col(SaleEdit.sale_id).in_(ids))
                                 .order_by(col(SaleEdit.at).desc(), col(SaleEdit.id).desc()))).all():
            edits[e.sale_id].append(e)
        for sid, app in (await ses.exec(select(PaymentEvent.sale_id, PaymentEvent.upi_app)
                                        .where(col(PaymentEvent.sale_id).in_(ids)))).all():
            apps[sid] = app  # type: ignore[index]
        khata = set((await ses.exec(select(KhataEntry.sale_id).where(col(KhataEntry.sale_id).in_(ids)))).all())
        makers = {s.created_by_user_id for s in sales}
        helpers = set((await ses.exec(select(AppUser.id).where(col(AppUser.id).in_(makers),
                                                                AppUser.role == HELPER))).all())
    now = utcnow()
    out = []
    for s in sales:
        editable, until = edit_window(s, now)
        out.append(SaleOut(
            id=s.id, shop_id=s.shop_id, mode=s.mode, status=s.status, paid_paise=s.paid_paise,
            total_paise=s.total_paise, payment_source=s.payment_source, parser=s.parser,
            checksum_result=s.checksum_result, client_created_at=s.client_created_at,
            question=s.question if s.status == "needs_answer" else None,
            lines=[SaleLineOut.model_validate(ln) for ln in lines[s.id]],
            version=s.version, created_at=s.created_at, settled_at=s.settled_at,
            captured_by="helper" if s.created_by_user_id in helpers else "owner",
            upi_app=apps.get(s.id), taps=s.taps, on_khata=s.id in khata, editable=editable, editable_until=until,
            edits=[SaleEditOut(at=e.at, editor_role="helper" if e.editor_role == HELPER else "owner",
                               before=[SaleLineOut(item_id=b["item_id"], qty=b["qty"],
                                                   unit_price_paise=b["unit_price_paise"], heard=None)
                                       for b in e.before],
                               before_total_paise=e.before_total_paise, before_status=e.before_status,
                               after_total_paise=e.after_total_paise, after_status=e.after_status)
                   for e in edits[s.id]]))
    return out


@router.get("/sales", response_model=SalePage, operation_id="list_sales", responses=responses(401, 404, 422))
async def list_sales(shop_id: uuid.UUID, limit: int = Query(50, ge=1, le=200), cursor: str | None = None,
                     since: AwareDatetime | None = Query(None, description="Only bills made at or after this time"),
                     p: Principal = Depends(principal)) -> SalePage:
    """A shop's bills, newest first. Cursor = the last id of the previous page."""
    shop = await _shop_for_sales(p, shop_id)
    q = select(Sale).where(Sale.shop_id == shop.id, Sale.distributor_id == p.distributor_id)
    if since is not None:
        q = q.where(Sale.client_created_at >= since)
    if cursor:
        # The cursor is the last sale of the previous page; it must be one of this shop's sales.
        last = await p.session.get(Sale, _cursor(cursor))
        if last is None or last.shop_id != shop.id:
            raise ApiError(422, "cursor_invalid", "Bad cursor")
        q = q.where(tuple_(Sale.client_created_at, Sale.id) < tuple_(last.client_created_at, last.id))
    rows = list((await p.session.exec(q.order_by(Sale.client_created_at.desc(), Sale.id.desc())
                                      .limit(limit + 1))).all())
    nxt = str(rows[limit - 1].id) if len(rows) > limit else None
    return SalePage(items=await _out(p, rows[:limit]), next_cursor=nxt)


@router.get("/sales/{sale_id}", response_model=SaleOut, operation_id="get_sale", responses=responses(401, 404))
async def get_sale(sale_id: uuid.UUID, p: Principal = Depends(principal)) -> SaleOut:
    sale = await p.session.get(Sale, sale_id)
    if sale is None or sale.distributor_id != p.distributor_id:
        raise not_found("sale")
    await _shop_for_sales(p, sale.shop_id)
    return (await _out(p, [sale], history=True))[0]
