"""The route twin for the dashboard (prompt 27, ADR-019): every lot by batch and expiry at every shop, each shop's
selling rate per item, days of cover, what is at risk, and 14 days of item totals for the sparkline.

Read-only. Built from the same `twin.store.load_twin` the agent plans with, so the dashboard and the agent always
agree. Who sees what (ARCHITECTURE §8.1): the admin gets rates and daily item totals (never bill lines); the
accountant gets stock and expiry only (no rates, no totals). Shops without a live data-use consent are listed but
carry no lots or rates: their sales stay on their own phone.
"""
from __future__ import annotations

import uuid
from datetime import date, timedelta
from typing import Literal

from fastapi import APIRouter, Depends
from pydantic import BaseModel, Field
from sqlalchemy import func
from sqlmodel import select

from app.authz import ADMIN, OFFICE, Principal, get_route, principal
from app.errors import not_found, responses
from app.models.tables import Sale, SaleLine, Shop
from app.schemas import Policy
from twin.store import IST, RATE_STATUSES, ist_midnight, load_twin, route_today

router = APIRouter(prefix="/v1", tags=["twin"])

RUNNING_OUT_DAYS = 3  # "Runs out within 3 days" (design/screens/dashboard, twin legend)
SPARK_DAYS = 14

RiskMode = Literal["take_back", "clearance", "claim", "expired"]


class TwinShopOut(BaseModel):
    shop_id: uuid.UUID
    name: str
    sharing: bool = Field(description="False: no live data-use consent, so no lots, rates or offers for this shop")


class TwinLotOut(BaseModel):
    lot_id: uuid.UUID
    shop_id: uuid.UUID
    item_id: str
    item_name: str
    pack: str
    batch_code: str
    expiry_on: date
    days_to_expiry: int
    qty: int
    reserved_qty: int
    unsold_before_expiry: int | None = Field(None, description="Units still on the shelf at expiry; null without rates")
    risk: RiskMode | None = Field(None, description="Set when the lot won't sell before expiry (twin.at_risk)")
    value_at_risk_paise: int = 0


class TwinCellOut(BaseModel):
    shop_id: uuid.UUID
    item_id: str
    stock: int
    rate_per_day: float | None = Field(None, description="Units a day over the policy window; null for the accountant")
    days_of_cover: float | None = Field(None, description="Stock / rate; null when the item doesn't sell or no rates")
    running_out: bool = False


class TwinDayOut(BaseModel):
    shop_id: uuid.UUID
    item_id: str
    day: date
    qty: int


class RouteTwinOut(BaseModel):
    route_id: uuid.UUID
    today: date
    policy: Policy
    shops: list[TwinShopOut]
    lots: list[TwinLotOut]
    cells: list[TwinCellOut]
    daily: list[TwinDayOut] = Field(description="Item totals per shop per IST day, last 14 days (admin only)")
    value_at_risk_paise: int
    rates_shown: bool


def _running_out(rate: float | None, cover: float | None, lead_days: int) -> bool:
    """3 days of cover or less, and at least one sale expected before the next van: a real lost sale, not a jar of
    Horlicks that sells once a fortnight."""
    return bool(rate) and cover is not None and cover <= RUNNING_OUT_DAYS and rate * lead_days >= 1


async def _daily(p: Principal, shop_ids: list[uuid.UUID], today: date) -> list[TwinDayOut]:
    if not shop_ids:
        return []
    day = func.date(func.timezone(str(IST), Sale.client_created_at))
    rows = (await p.session.exec(
        select(SaleLine.shop_id, SaleLine.item_id, day, func.sum(SaleLine.qty))
        .join(Sale, (Sale.id == SaleLine.sale_id) & (Sale.distributor_id == SaleLine.distributor_id))
        .where(SaleLine.distributor_id == p.distributor_id, SaleLine.shop_id.in_(shop_ids),
               Sale.status.in_(RATE_STATUSES), Sale.client_created_at >= ist_midnight(today - timedelta(days=SPARK_DAYS - 1)))
        .group_by(SaleLine.shop_id, SaleLine.item_id, day))).all()
    # In demo mode the route's day is pinned; a sale saved later on the wall clock still counts as today.
    out: dict[tuple[uuid.UUID, str, date], int] = {}
    for shop, item, d, qty in rows:
        k = (shop, item, min(d, today))
        out[k] = out.get(k, 0) + int(qty)
    return [TwinDayOut(shop_id=s, item_id=i, day=d, qty=q) for (s, i, d), q in sorted(out.items())]


@router.get("/routes/{route_id}/twin", response_model=RouteTwinOut, operation_id="get_route_twin",
            responses=responses(401, 404))
async def route_twin(route_id: uuid.UUID, p: Principal = Depends(principal)) -> RouteTwinOut:
    """The route twin as the agent sees it now (office only)."""
    route = await get_route(p, route_id)
    if p.role not in OFFICE:
        raise not_found("route")
    rates_shown = p.role == ADMIN
    twin = await load_twin(p.session, route.id)
    today = route_today(route)
    shops = (await p.session.exec(select(Shop).where(Shop.route_id == route.id,
                                                     Shop.distributor_id == p.distributor_id)
                                  .order_by(Shop.name))).all()

    risk = {r["lot_id"]: r for r in twin.at_risk()} if rates_shown else {}
    lots: list[TwinLotOut] = []
    for lt in twin.lots:
        if lt.qty <= 0:
            continue
        it = twin.items[lt.item_id]
        r = risk.get(lt.id)
        lots.append(TwinLotOut(
            lot_id=uuid.UUID(lt.id), shop_id=uuid.UUID(lt.shop_id), item_id=lt.item_id, item_name=it.name,
            pack=it.pack, batch_code=lt.batch, expiry_on=today + timedelta(days=lt.expiry_day),
            days_to_expiry=lt.expiry_day, qty=lt.qty, reserved_qty=lt.reserved_qty,
            unsold_before_expiry=twin.unsold_before_expiry(lt) if rates_shown else None,
            risk=r["mode"] if r else None, value_at_risk_paise=r["value_at_risk"] * 100 if r else 0))

    pairs = {(lt.shop_id, lt.item_id) for lt in twin.lots if lt.qty > 0}
    if rates_shown:
        pairs |= {k for k, v in twin.rates.items() if v > 0}
    cells = []
    for shop_id, item_id in sorted(pairs):
        rate = twin.rate(shop_id, item_id) if rates_shown else None
        stock = twin.stock(shop_id, item_id)
        cover = (stock / rate) if rate else None
        cells.append(TwinCellOut(shop_id=uuid.UUID(shop_id), item_id=item_id, stock=stock,
                                 rate_per_day=round(rate, 3) if rate is not None else None,
                                 days_of_cover=round(cover, 1) if cover is not None else None,
                                 running_out=_running_out(rate, cover, twin.policy.lead_days)))

    sharing = set(twin.shops)
    return RouteTwinOut(
        route_id=route.id, today=today, policy=Policy(**twin.policy.__dict__),
        shops=[TwinShopOut(shop_id=s.id, name=s.name, sharing=str(s.id) in sharing) for s in shops],
        lots=lots, cells=cells,
        daily=await _daily(p, [uuid.UUID(s) for s in sharing], today) if rates_shown else [],
        value_at_risk_paise=sum(lt.value_at_risk_paise for lt in lots), rates_shown=rates_shown)
