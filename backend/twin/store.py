"""Load the route twin from the database and write stock changes back.

`twin.twin` stays pure (no I/O); this module is the only bridge. Conversions:
- batch expiry dates → day offsets from the route's "today" (`route.twin_today` in the demo, else the real date);
- selling rates → a true rolling window over saved and cash-confirmed sale lines (policy.rate_window_days);
- shop lat/lng → km east/north of the depot (equirectangular, fine at route scale);
- paise → whole rupees for the pure core (the catalogue's MRPs are whole rupees).
"""
from __future__ import annotations

import math
import uuid
from datetime import UTC, date, datetime, time, timedelta
from zoneinfo import ZoneInfo

from sqlalchemy import func
from sqlmodel import select
from sqlmodel.ext.asyncio.session import AsyncSession

from app.models.base import utcnow
from app.models.tables import Batch, CatalogueItem, Consent, Distributor, Lot, Route, Sale, SaleLine, Shop
from app.seed.catalogue import Item
from twin.twin import Lot as TwinLot
from twin.twin import Policy, RouteTwin
from twin.twin import Shop as TwinShop

IST = ZoneInfo("Asia/Kolkata")
KM_PER_DEG_LAT = 110.574
KM_PER_DEG_LNG_EQUATOR = 111.320
RATE_STATUSES = ("saved", "cash_confirmed")
NEW_ITEM_DAYS = 7  # p87: a shop's item is "new" until it has been on the shelf and selling here for a week


def km_from_depot(depot_lat: float, depot_lng: float, lat: float, lng: float) -> tuple[float, float]:
    x = (lng - depot_lng) * KM_PER_DEG_LNG_EQUATOR * math.cos(math.radians(depot_lat))
    y = (lat - depot_lat) * KM_PER_DEG_LAT
    return x, y


def latlng_from_km(depot_lat: float, depot_lng: float, x: float, y: float) -> tuple[float, float]:
    lat = depot_lat + y / KM_PER_DEG_LAT
    lng = depot_lng + x / (KM_PER_DEG_LNG_EQUATOR * math.cos(math.radians(depot_lat)))
    return round(lat, 6), round(lng, 6)


def ist_midnight(d: date) -> datetime:
    return datetime.combine(d, time(0, 0), tzinfo=IST).astimezone(UTC)


def route_today(route: Route) -> date:
    return route.twin_today or datetime.now(IST).date()


async def load_twin(session: AsyncSession, route_id: uuid.UUID) -> RouteTwin:
    route = await session.get(Route, route_id)
    if route is None:
        raise LookupError(f"route {route_id} not found")
    dist = await session.get(Distributor, route.distributor_id)
    assert dist is not None
    policy = Policy(**dist.policy) if dist.policy else Policy()
    today = route_today(route)

    items = {c.id: Item(id=c.id, name=c.name, pack=c.pack, price=c.mrp_paise // 100, category=c.category,
                        shelf_life_days=c.shelf_life_days, unit_cost=c.unit_cost_paise // 100,
                        aliases=tuple(c.aliases))
             for c in (await session.exec(select(CatalogueItem).where(
                 CatalogueItem.distributor_id == route.distributor_id))).all()}

    route_shops = (await session.exec(select(Shop).where(Shop.route_id == route.id,
                                                         Shop.distributor_id == route.distributor_id))).all()
    # Only shops with a live data_use consent are in the twin: without it, a shop's sales stay on its own
    # phone, are never used for rates, and it neither gives nor receives offers (ARCHITECTURE §8.3).
    sharing = set((await session.exec(select(Consent.shop_id).where(
        Consent.shop_id.in_([s.id for s in route_shops]), Consent.kind == "data_use",
        Consent.revoked_at.is_(None)))).all()) if route_shops else set()
    shop_rows = [s for s in route_shops if s.id in sharing]
    shop_ids = [s.id for s in shop_rows]
    shops = {}
    for s in shop_rows:
        x, y = km_from_depot(route.depot_lat, route.depot_lng, s.lat, s.lng)
        shops[str(s.id)] = TwinShop(id=str(s.id), name=s.name, x=x, y=y, weekly_budget=s.weekly_budget_paise // 100,
                                    spent_this_week=s.spent_this_week_paise // 100, consent_share_sales=True)

    fresh = await new_items(session, route.distributor_id, shop_ids)
    lots = [TwinLot(id=str(lot.id), shop_id=str(lot.shop_id), item_id=b.item_id, batch=b.batch_code, qty=lot.qty,
                    expiry_day=(b.expiry_on - today).days, reserved_qty=lot.reserved_qty,
                    new=(str(lot.shop_id), b.item_id) in fresh)
            for lot, b in (await session.exec(
                select(Lot, Batch).join(Batch, (Batch.id == Lot.batch_id) & (Batch.distributor_id == Lot.distributor_id))
                .where(Lot.shop_id.in_(shop_ids), Lot.distributor_id == route.distributor_id)
                .order_by(Batch.expiry_on, Lot.id))).all()] if shop_ids else []

    rates = await rolling_rates(session, route.distributor_id, shop_ids, today, policy.rate_window_days)
    return RouteTwin(route_name=route.name, depot=(0.0, 0.0), shops=shops, lots=lots, rates=rates, policy=policy,
                     items=items)


async def new_items(session: AsyncSession, distributor_id: uuid.UUID, shop_ids: list[uuid.UUID],
                    now: datetime | None = None) -> set[tuple[str, str]]:
    """(shop, item) pairs the shop took in less than NEW_ITEM_DAYS ago and has not sold for that long: stock added by
    Excel, voice note, bill photo or by hand. With no pace of its own yet, nothing predicts its fate. Real time, not
    the demo day: stock and sales arrive in real time."""
    if not shop_ids:
        return set()
    since = (now or utcnow()) - timedelta(days=NEW_ITEM_DAYS)
    first_lot = (await session.exec(
        select(Lot.shop_id, Batch.item_id, func.min(Lot.created_at))
        .join(Batch, (Batch.id == Lot.batch_id) & (Batch.distributor_id == Lot.distributor_id))
        .where(Lot.distributor_id == distributor_id, Lot.shop_id.in_(shop_ids))
        .group_by(Lot.shop_id, Batch.item_id))).all()
    recent = {(str(shop), item) for shop, item, first in first_lot if first > since}
    if not recent:
        return set()
    sold_before = {(str(shop), item) for shop, item in (await session.exec(
        select(SaleLine.shop_id, SaleLine.item_id)
        .join(Sale, (Sale.id == SaleLine.sale_id) & (Sale.distributor_id == SaleLine.distributor_id))
        .where(SaleLine.distributor_id == distributor_id, SaleLine.shop_id.in_(shop_ids),
               Sale.status.in_(RATE_STATUSES), Sale.client_created_at <= since)
        .distinct())).all()}
    return recent - sold_before


async def rolling_rates(session: AsyncSession, distributor_id: uuid.UUID, shop_ids: list[uuid.UUID], today: date,
                        window_days: int) -> dict[tuple[str, str], float]:
    """Units per day per (shop, item) over [today − window, today), IST days. A true window: old sales drop out."""
    if not shop_ids:
        return {}
    start, end = ist_midnight(today - timedelta(days=window_days)), ist_midnight(today)
    rows = (await session.exec(
        select(SaleLine.shop_id, SaleLine.item_id, func.sum(SaleLine.qty))
        .join(Sale, (Sale.id == SaleLine.sale_id) & (Sale.distributor_id == SaleLine.distributor_id))
        .where(SaleLine.distributor_id == distributor_id, SaleLine.shop_id.in_(shop_ids),
               Sale.status.in_(RATE_STATUSES), Sale.client_created_at >= start, Sale.client_created_at < end)
        .group_by(SaleLine.shop_id, SaleLine.item_id))).all()
    return {(str(shop), item): int(units) / window_days for shop, item, units in rows}


async def persist_lots(session: AsyncSession, distributor_id: uuid.UUID, twin: RouteTwin) -> int:
    """Write changed lot quantities back (the caller commits, inside route_write). Returns how many changed.

    Only lots that already exist are updated; creating lots at a receiving shop is the delivery flow (prompt 15).
    """
    by_id = {uuid.UUID(lt.id): lt for lt in twin.lots if _is_uuid(lt.id)}
    if not by_id:
        return 0
    changed = 0
    now = utcnow()
    for lot in (await session.exec(select(Lot).where(Lot.id.in_(list(by_id)), Lot.distributor_id == distributor_id)
                                   .with_for_update().execution_options(populate_existing=True))).all():
        t = by_id[lot.id]
        if lot.qty != t.qty or lot.reserved_qty != t.reserved_qty:
            if lot.qty != t.qty:
                lot.stock_changed_at = now
            lot.qty, lot.reserved_qty = t.qty, t.reserved_qty
            lot.version += 1
            lot.updated_at = now
            session.add(lot)
            changed += 1
    return changed


def _is_uuid(s: str) -> bool:
    try:
        uuid.UUID(s)
        return True
    except ValueError:
        return False
