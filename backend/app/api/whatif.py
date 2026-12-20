"""What-if for the dashboard (prompt 29): what would expire on a route without and with the agent, under a scenario.

Read-only: a dry run of the agent's own planner on an in-memory copy of the route twin (`twin.whatif`). Nothing is
written, nobody is asked. Admin only: per-lot forecasts come from selling rates, which the accountant never sees
(ARCHITECTURE §8.1). **Indicative**: "with the agent" assumes every owner says yes. Units already approved on a Simulated yes are
counted apart (`simulated_approved_qty`) so the page labels them (issue #60, AGENTS.md §5).
"""
from __future__ import annotations

import asyncio
import uuid
from datetime import date, timedelta

from fastapi import APIRouter, Depends
from pydantic import BaseModel, Field
from sqlmodel import col, select

from app.agent.service import active_memory, load_route_twin, simulated_moves
from app.authz import ADMIN, Principal, get_route, principal
from app.errors import ApiError, forbidden, responses
from app.limits import WHATIF_GATE, WHATIF_PER_USER
from app.models.base import utcnow
from app.models.tables import CatalogueItem, Distributor, Move, Shop
from twin.store import route_today
from twin.whatif import Scenario, what_if

router = APIRouter(prefix="/v1", tags=["twin"])


class WhatIfIn(BaseModel):
    demand_pct: int = Field(0, ge=-50, le=50, description="Change every shop's selling rate by this percent")
    delay_days: int = Field(0, ge=0, le=7, description="The van comes this many days late")
    closed_shop_id: uuid.UUID | None = Field(None, description="This shop sells nothing, takes nothing, gives nothing")


class WhatIfReceiver(BaseModel):
    shop_id: uuid.UUID
    name: str
    qty: int


class WhatIfLot(BaseModel):
    lot_id: uuid.UUID
    shop_id: uuid.UUID
    shop_name: str
    item_id: str
    item_name: str
    pack: str
    batch_code: str
    expiry_on: date
    days_to_expiry: int
    unit_cost_paise: int
    without_qty: int = Field(description="Still on the shelf at expiry if nothing moves from today")
    moved_qty: int = Field(description="With the agent: moved to shops that sell it in time (already approved + planned)")
    approved_qty: int = Field(0, description="Of moved_qty: already approved to move before this dry run")
    simulated_approved_qty: int = Field(0, description="Of approved_qty: approved on a Simulated yes from the "
                                                       "dashboard's demo panel, not by the owner (issue #60)")
    claim_qty: int = Field(description="With the agent: too late to move, a brand claim would be drafted; still expires")
    lost_qty: int = Field(description="With the agent: still expires with nothing done")
    receivers: list[WhatIfReceiver]


class WhatIfOut(BaseModel):
    route_id: uuid.UUID
    today: date
    horizon_days: int
    lead_days: int = Field(description="Days until the van, including the scenario's delay")
    scenario: WhatIfIn
    lots: list[WhatIfLot]
    solve_ms: int = Field(description="CP-SAT planner wall time for this dry run")
    synthetic: bool = Field(description="The route's data is synthetic (the demo seed)")


async def simulated_reservations(p: Principal, lot_ids: list[str]) -> dict[str, int]:
    """Lot id -> units reserved on it by approved moves whose yes was Simulated (`simulated_moves`, ADR-025).
    A reservation is held by a move in `approved` (released on cancel), so only those count."""
    ids = [uuid.UUID(i) for i in lot_ids if not i.startswith("in:")]
    if not ids:
        return {}
    rows = (await p.session.exec(select(Move.id, Move.lot_id, Move.approved_qty).where(
        Move.distributor_id == p.distributor_id, Move.status == "approved", col(Move.lot_id).in_(ids)))).all()
    sim = await simulated_moves(p.session, p.distributor_id, [r[0] for r in rows])
    out: dict[str, int] = {}
    for move_id, lot_id, qty in rows:
        if move_id in sim:
            out[str(lot_id)] = out.get(str(lot_id), 0) + (qty or 0)
    return out


def memory_limits(rows: list) -> tuple[set[tuple[str, str]], dict[tuple[str, str], int]]:
    """The shops' remembered noes and "only N", as the agent's planner reads them (agent.service.plan_input)."""
    excluded: set[tuple[str, str]] = set()
    caps: dict[tuple[str, str], int] = {}
    for m in rows:
        key = (str(m.shop_id), m.item_id)
        if m.kind == "decline" and m.item_id:
            excluded.add(key)
        elif m.kind == "cap" and m.item_id:
            n = int(m.value.get("qty", 0))
            caps[key] = min(caps.get(key, n), n)
    return excluded, caps


@router.post("/routes/{route_id}/what-if", response_model=WhatIfOut, operation_id="route_what_if",
             responses=responses(401, 403, 404, 422))
async def route_what_if(route_id: uuid.UUID, body: WhatIfIn, p: Principal = Depends(principal)) -> WhatIfOut:
    """Dry run: units and ₹ at cost that would expire on the route without the agent and with it. Writes nothing."""
    if p.role != ADMIN:
        raise forbidden("Only the distributor admin runs what-if: it is built on shops' selling rates.")
    WHATIF_PER_USER.hit(str(p.id))  # p88: 10 a minute per user
    route = await get_route(p, route_id)
    if body.closed_shop_id is not None:
        shop = await p.session.get(Shop, body.closed_shop_id)
        if shop is None or shop.distributor_id != p.distributor_id or shop.route_id != route.id:
            raise ApiError(422, "shop_not_on_route", "That shop is not on this route")
    twin = await load_route_twin(p.session, route)
    excluded, caps = memory_limits(await active_memory(p.session, [uuid.UUID(s) for s in twin.shops], utcnow()))
    sim = await simulated_reservations(p, [lt.id for lt in twin.lots if lt.reserved_qty > 0])
    # CP-SAT runs off the event loop, as the agent's own solve does, so sales and live updates never wait on it.
    # p88: at most two solves at once, and no database connection held while one runs.
    await p.session.commit()
    scenario = Scenario(body.demand_pct, body.delay_days, str(body.closed_shop_id) if body.closed_shop_id else None)
    res = await WHATIF_GATE.run(lambda: asyncio.to_thread(what_if, twin, scenario, excluded, caps, sim))
    cost = dict((await p.session.exec(select(CatalogueItem.id, CatalogueItem.unit_cost_paise).where(
        CatalogueItem.distributor_id == p.distributor_id))).all())
    dist = await p.session.get(Distributor, p.distributor_id)
    today = route_today(route)
    name = lambda sid: twin.shops[sid].name if sid in twin.shops else ""  # noqa: E731
    lots = []
    for o in res.lots:
        it = twin.items[o.item_id]
        lots.append(WhatIfLot(
            lot_id=uuid.UUID(o.lot_id), shop_id=uuid.UUID(o.shop_id), shop_name=name(o.shop_id), item_id=o.item_id,
            item_name=it.name, pack=it.pack, batch_code=o.batch, expiry_on=today + timedelta(days=o.days_to_expiry),
            days_to_expiry=o.days_to_expiry, unit_cost_paise=int(cost.get(o.item_id, it.unit_cost * 100)),
            without_qty=o.without, moved_qty=o.moved, approved_qty=o.approved,
            simulated_approved_qty=o.simulated_approved, claim_qty=o.claimed, lost_qty=o.lost,
            receivers=[WhatIfReceiver(shop_id=uuid.UUID(s), name=name(s), qty=q) for s, q in sorted(o.receivers.items())]))
    return WhatIfOut(route_id=route.id, today=today, horizon_days=twin.policy.horizon_days,
                     lead_days=twin.policy.lead_days + body.delay_days, scenario=body, lots=lots,
                     solve_ms=res.solve_ms, synthetic=bool(dist and dist.is_synthetic))
