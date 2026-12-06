"""The delivery app's day (prompt 25): the route plan with shop names, places, batches and papers to hand over."""
from __future__ import annotations

import uuid
from datetime import date

from fastapi import APIRouter, Depends
from sqlmodel import col, select

from app.authz import ADMIN, DRIVER, Principal, get_route, principal
from app.errors import not_found, responses
from app.models.tables import Batch, Distributor, Document, Lot, RoutePlan, Shop, Stop
from app.schemas_delivery import DeliveryDocument, DeliveryItem, DeliveryPlanOut, DeliveryStop

router = APIRouter(prefix="/v1", tags=["delivery"])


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
        papers = [DeliveryDocument(id=d.id, type=d.type, number=d.number) for d in docs  # type: ignore[arg-type]
                  if str(d.move_id) in moves and st.shop_id in (d.shop_id, d.counterparty_shop_id)]
        out.append(DeliveryStop(id=st.id, seq=st.seq, shop_id=st.shop_id, shop_name=sh.name, address=sh.address,
                                lat=sh.lat, lng=sh.lng, action=st.action, status=st.status,  # type: ignore[arg-type]
                                fail_reason=st.fail_reason, changed_in_version=st.changed_in_version,
                                items=items, documents=papers))
    return DeliveryPlanOut(plan_id=rp.id, route_id=route.id, route_name=route.name, run_on=rp.run_on,
                           version=rp.version, depot_lat=route.depot_lat, depot_lng=route.depot_lng,
                           synthetic=bool(dist and dist.is_synthetic), stops=out)
