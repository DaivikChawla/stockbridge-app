"""The shop's own books: the weekly reorder suggestion and the khata (udhaar) ledger (prompt 15).

Reorder: the agent suggests, the owner edits and sends, the distributor sees what was sent. Sending re-checks
the owner's weekly budget with the same conditional update the agent uses for moves, so a reorder and a
clearance offer together can never overspend it.

Khata: only the shop's owner and its counter helpers; the distributor and JanAI Café helpers never see it.
"""
from __future__ import annotations

import uuid
from datetime import timedelta

from fastapi import APIRouter, Depends, Query, Request, status
from sqlalchemy import update
from sqlmodel import col, select

from agent import khata as khata_rules
from agent import reorder as reorder_rules
from agent.rules import next_visit
from app.agent.service import load_route_twin
from app.api.agent import shop_for_own_data
from app.authz import ADMIN, OFFICE, OWNER, Principal, get_route, principal
from app.errors import ApiError, forbidden, not_found, responses
from app.models.base import utcnow
from app.models.tables import KhataEntry, ReorderSuggestion, Route, Shop
from app.schemas_agent import (
    KhataBalance,
    KhataBook,
    KhataCreate,
    KhataEntryOut,
    KhataHeard,
    ReorderOut,
    ReorderPage,
    ReorderSend,
)
from app.writes import IdempotencyKey, audit, begin_idempotent, body_hash, commit_idempotent
from twin.store import route_today

router = APIRouter(prefix="/v1")


# ---------------------------------------------------------------- reorder


def _reorder_out(r: ReorderSuggestion) -> ReorderOut:
    return ReorderOut(id=r.id, shop_id=r.shop_id, for_on=r.for_on, lines=r.lines, budget_left_paise=r.budget_left_paise,
                      total_paise=sum(ln["amount_paise"] for ln in r.lines), status=r.status, created_at=r.created_at)


@router.post("/shops/{shop_id}/reorder-suggestions", response_model=ReorderOut, status_code=status.HTTP_201_CREATED,
             operation_id="create_reorder_suggestion", tags=["reorder"], responses=responses(401, 403, 404, 409))
async def create_reorder(shop_id: uuid.UUID, request: Request, idempotency_key: IdempotencyKey = None,
                         p: Principal = Depends(principal)) -> ReorderOut:
    """This week's suggested order for the next van day, from the shop's selling rate and days of cover, inside
    the owner's weekly budget. Take-back stock from nearby shops comes before fresh stock."""
    shop = await shop_for_own_data(p, shop_id)
    if p.role not in (OWNER, ADMIN):
        raise forbidden()
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(str(shop_id)))
    route = await p.session.get(Route, shop.route_id)
    assert route is not None
    twin = await load_route_twin(p.session, route)
    if str(shop.id) not in twin.shops:
        raise ApiError(409, "consent_required", "The shop has not agreed to share sales data",
                       "A reorder suggestion needs the shop's data_use consent.")
    today = route_today(route)
    van = next_visit(route.visit_days, today, twin.policy.lead_days)
    budget_left = max(0, shop.weekly_budget_paise - shop.spent_this_week_paise)
    lines = reorder_rules.suggest(twin, str(shop.id), budget_left // 100, (van - today).days)
    row = ReorderSuggestion(distributor_id=p.distributor_id, shop_id=shop.id, for_on=van, budget_left_paise=budget_left,
                            status="suggested",
                            lines=[{"item_id": ln.item_id, "name": ln.name, "qty": ln.qty,
                                    "unit_price_paise": ln.unit_price * 100, "amount_paise": ln.amount * 100,
                                    "source": ln.source, "lot_id": ln.lot_id, "days_of_cover": ln.days_of_cover,
                                    "reason": ln.reason} for ln in lines])
    p.session.add(row)
    await p.session.flush()
    out = _reorder_out(row)
    await commit_idempotent(p, idem, out, 201)
    return out


@router.get("/shops/{shop_id}/reorder-suggestions", response_model=ReorderPage, operation_id="list_reorder_suggestions",
            tags=["reorder"], responses=responses(401, 404))
async def list_reorders(shop_id: uuid.UUID, p: Principal = Depends(principal)) -> ReorderPage:
    shop = await shop_for_own_data(p, shop_id)
    rows = (await p.session.exec(select(ReorderSuggestion).where(ReorderSuggestion.shop_id == shop.id)
                                 .order_by(col(ReorderSuggestion.created_at).desc()).limit(20))).all()
    return ReorderPage(items=[_reorder_out(r) for r in rows])


@router.get("/routes/{route_id}/reorders", response_model=ReorderPage, operation_id="list_route_reorders",
            tags=["reorder"], responses=responses(401, 404))
async def route_reorders(route_id: uuid.UUID, status_: str = Query("sent", alias="status"),
                         p: Principal = Depends(principal)) -> ReorderPage:
    """The distributor's view: orders the owners sent for this route."""
    await get_route(p, route_id)
    if p.role not in OFFICE:
        raise not_found("route")
    rows = (await p.session.exec(select(ReorderSuggestion).join(Shop, Shop.id == ReorderSuggestion.shop_id).where(
        Shop.route_id == route_id, ReorderSuggestion.status == status_)
        .order_by(col(ReorderSuggestion.updated_at).desc()).limit(200))).all()
    return ReorderPage(items=[_reorder_out(r) for r in rows])


@router.post("/reorder-suggestions/{suggestion_id}/send", response_model=ReorderOut, operation_id="send_reorder",
             tags=["reorder"], responses=responses(401, 403, 404, 409, 422))
async def send_reorder(suggestion_id: uuid.UUID, body: ReorderSend, request: Request,
                       idempotency_key: IdempotencyKey = None, p: Principal = Depends(principal)) -> ReorderOut:
    """The owner sends the (edited) order to the distributor. Lines are the suggested items with the owner's
    quantities (0 drops a line). Nothing is ordered before this; over the weekly budget → 409."""
    row = await p.session.get(ReorderSuggestion, suggestion_id)
    if row is None or row.distributor_id != p.distributor_id:
        raise not_found("suggestion")
    shop = await shop_for_own_data(p, row.shop_id)
    if p.role != OWNER:
        raise forbidden("Only the shop's owner sends an order.")
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))
    fresh = (await p.session.exec(select(ReorderSuggestion).where(ReorderSuggestion.id == suggestion_id)
                                  .with_for_update().execution_options(populate_existing=True))).one()
    if fresh.status not in ("suggested", "edited"):
        raise ApiError(409, "already_sent", "This order was already sent")
    route = await p.session.get(Route, shop.route_id)
    if route is not None and fresh.for_on <= route_today(route):
        raise ApiError(409, "suggestion_stale", "This suggestion is for a van day that has passed",
                       "Ask for a new suggestion.")
    wanted = {ln.item_id: ln.qty for ln in body.lines}
    by_item: dict[str, list[dict]] = {}
    for ln in fresh.lines:
        by_item.setdefault(ln["item_id"], []).append(ln)
    unknown = sorted(set(wanted) - set(by_item))
    if unknown:
        raise ApiError(422, "validation_error", "Only suggested items can be ordered", ", ".join(unknown))
    new_lines = []
    for item, lns in by_item.items():
        q = wanted.get(item, sum(x["qty"] for x in lns))
        for ln in lns:  # take-back first, then fresh, as suggested
            last_fresh = ln is lns[-1] and ln["source"] == "fresh"
            take = q if last_fresh else min(q, ln["qty"])
            q -= take
            if take > 0:
                new_lines.append({**ln, "qty": take, "amount_paise": take * ln["unit_price_paise"]})
        if q > 0:  # more than the take-back stock covers: the rest is fresh stock
            ln = lns[-1]
            new_lines.append({**ln, "qty": q, "amount_paise": q * ln["unit_price_paise"], "source": "fresh",
                              "lot_id": None})
    total = sum(ln["amount_paise"] for ln in new_lines)
    ok = (await p.session.exec(update(Shop).where(
        Shop.id == shop.id, Shop.spent_this_week_paise + total <= Shop.weekly_budget_paise).values(
        spent_this_week_paise=Shop.spent_this_week_paise + total, version=Shop.version + 1,
        updated_at=utcnow()))).rowcount
    if not ok:
        await p.session.rollback()
        raise ApiError(409, "over_budget", "This order is over this week's budget",
                       "Lower a quantity, or raise the weekly budget in settings.")
    edited = new_lines != fresh.lines
    fresh.lines, fresh.status = new_lines, "sent"
    fresh.version, fresh.updated_at = fresh.version + 1, utcnow()
    p.session.add(fresh)
    audit(p.session, p.distributor_id, p.id, "reorder.sent", "reorder_suggestion", fresh.id,
          {"shop_id": shop.id, "total_paise": total, "edited": edited, "lines": len(new_lines)})
    out = _reorder_out(fresh)
    await commit_idempotent(p, idem, out, 200)
    return out


# ---------------------------------------------------------------- khata


async def _khata_shop(p: Principal, shop_id: uuid.UUID) -> Shop:
    shop = await shop_for_own_data(p, shop_id)
    if p.role in OFFICE:
        raise not_found("shop")  # the distributor never sees a shop's khata
    return shop


@router.get("/shops/{shop_id}/khata", response_model=KhataBook, operation_id="get_khata", tags=["khata"],
            responses=responses(401, 404))
async def get_khata(shop_id: uuid.UUID, p: Principal = Depends(principal)) -> KhataBook:
    """The udhaar book: entries (newest first) and what each customer owes."""
    shop = await _khata_shop(p, shop_id)
    rows = (await p.session.exec(select(KhataEntry).where(KhataEntry.shop_id == shop.id)
                                 .order_by(col(KhataEntry.noted_at).desc(), col(KhataEntry.id).desc()))).all()
    bal: dict[str, int] = {}
    for r in rows:
        bal[r.customer_label] = bal.get(r.customer_label, 0) + r.amount_paise
    balances = [KhataBalance(customer_label=k, balance_paise=v) for k, v in sorted(bal.items(), key=lambda kv: -kv[1])]
    return KhataBook(entries=[KhataEntryOut.model_validate(r) for r in rows[:200]], balances=balances,
                     total_due_paise=sum(max(0, v) for v in bal.values()))


async def _add_khata(p: Principal, request: Request, shop: Shop, label: str, amount: int, source: str,
                     noted_at, idem_key, digest: str) -> KhataEntryOut:
    idem = await begin_idempotent(p, request, idem_key, digest)
    now = utcnow()
    if noted_at is not None and noted_at > now + timedelta(minutes=5):
        raise ApiError(422, "validation_error", "Check the request", "noted_at is in the future")
    row = KhataEntry(distributor_id=p.distributor_id, shop_id=shop.id, customer_label=label.strip(),
                     amount_paise=amount, noted_at=noted_at or now, source=source, created_by_user_id=p.id)
    p.session.add(row)
    await p.session.flush()
    out = KhataEntryOut.model_validate(row)
    await commit_idempotent(p, idem, out, 201)
    return out


@router.post("/shops/{shop_id}/khata", response_model=KhataEntryOut, status_code=status.HTTP_201_CREATED,
             operation_id="create_khata_entry", tags=["khata"], responses=responses(401, 404, 422))
async def add_khata(shop_id: uuid.UUID, body: KhataCreate, request: Request, idempotency_key: IdempotencyKey = None,
                    p: Principal = Depends(principal)) -> KhataEntryOut:
    shop = await _khata_shop(p, shop_id)
    if body.amount_paise == 0:
        raise ApiError(422, "validation_error", "Check the request", "amount_paise can't be 0")
    return await _add_khata(p, request, shop, body.customer_label, body.amount_paise, "tap", body.noted_at,
                            idempotency_key, body_hash(body.model_dump_json()))


@router.post("/shops/{shop_id}/khata/heard", response_model=KhataEntryOut, status_code=status.HTTP_201_CREATED,
             operation_id="create_khata_entry_from_voice", tags=["khata"], responses=responses(401, 404, 422))
async def add_khata_heard(shop_id: uuid.UUID, body: KhataHeard, request: Request,
                          idempotency_key: IdempotencyKey = None, p: Principal = Depends(principal)) -> KhataEntryOut:
    """Add an entry from what the owner said ("Sharma ji 120 udhaar", "Sharma ji ne 50 diye"). The text is
    parsed by rules and not stored. 422 `not_understood` when the name or amount is missing."""
    shop = await _khata_shop(p, shop_id)
    line = khata_rules.parse(body.text)
    if line is None:
        raise ApiError(422, "not_understood", "Say the name and the amount", "e.g. 'Sharma ji 120 udhaar'")
    return await _add_khata(p, request, shop, line.customer_label, line.amount_rupees * 100, "voice", body.noted_at,
                            idempotency_key, body_hash(body.model_dump_json()))
