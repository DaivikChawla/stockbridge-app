"""Reading sales. Writing them (the counter flow) is prompt 14.

Bills belong to the shop: only its owner and its counter helpers read them. For anyone else, including the
distributor, bills don't exist (404), as in ARCHITECTURE §8.1. The distributor gets item totals per day
from the route snapshot (prompt 13), never bill lines.
"""
from __future__ import annotations

import uuid

from fastapi import APIRouter, Depends, Query
from sqlalchemy import tuple_
from sqlmodel import select

from app.api.stock import _cursor
from app.authz import Principal, principal, sees_shop
from app.errors import ApiError, not_found, responses
from app.models.tables import Sale, SaleLine, Shop
from app.schemas import SaleLineOut, SaleOut, SalePage

router = APIRouter(prefix="/v1", tags=["sales"])


async def _shop_for_sales(p: Principal, shop_id: uuid.UUID) -> Shop:
    shop = await p.session.get(Shop, shop_id)
    if shop is None or shop.distributor_id != p.distributor_id or not p.reads_bill_lines or not sees_shop(p, shop):
        raise not_found("shop")
    return shop


async def _out(p: Principal, sales: list[Sale]) -> list[SaleOut]:
    ids = [s.id for s in sales]
    lines: dict[uuid.UUID, list[SaleLine]] = {i: [] for i in ids}
    if ids:
        for ln in (await p.session.exec(select(SaleLine).where(SaleLine.sale_id.in_(ids))
                                        .order_by(SaleLine.id))).all():
            lines[ln.sale_id].append(ln)
    return [SaleOut(id=s.id, shop_id=s.shop_id, mode=s.mode, status=s.status, paid_paise=s.paid_paise,
                    total_paise=s.total_paise, payment_source=s.payment_source, parser=s.parser,
                    checksum_result=s.checksum_result, client_created_at=s.client_created_at,
                    question=s.question if s.status == "needs_answer" else None,
                    lines=[SaleLineOut.model_validate(ln) for ln in lines[s.id]]) for s in sales]


@router.get("/sales", response_model=SalePage, operation_id="list_sales", responses=responses(401, 404, 422))
async def list_sales(shop_id: uuid.UUID, limit: int = Query(50, ge=1, le=200), cursor: str | None = None,
                     p: Principal = Depends(principal)) -> SalePage:
    """A shop's bills, newest first. Cursor = the last id of the previous page."""
    shop = await _shop_for_sales(p, shop_id)
    q = select(Sale).where(Sale.shop_id == shop.id, Sale.distributor_id == p.distributor_id)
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
    return (await _out(p, [sale]))[0]
