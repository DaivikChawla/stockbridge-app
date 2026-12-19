"""The shop's own books: the weekly reorder suggestion and the khata (udhaar) ledger (prompt 15).

Reorder: the agent suggests, the owner edits and sends, the distributor sees what was sent. Sending re-checks
the owner's weekly budget with the same conditional update the agent uses for moves, so a reorder and a
clearance offer together can never overspend it.

Khata: only the shop's owner and its counter helpers; the distributor and JanAI Café helpers never see it.
"""
from __future__ import annotations

import uuid
from datetime import date, timedelta

from fastapi import APIRouter, Depends, Query, Request, status
from sqlalchemy import update
from sqlalchemy.exc import IntegrityError
from sqlmodel import col, select

from agent import khata as khata_rules
from agent import reorder as reorder_rules
from agent.rules import next_visit
from app import capture_flow as cf
from app.agent.service import load_route_twin
from app.api.agent import shop_for_own_data
from app.authz import ACCOUNTANT, ADMIN, OFFICE, OWNER, Principal, get_route, principal
from app.errors import ApiError, forbidden, not_found, responses
from app.models.base import utcnow
from app.models.enums import Role
from app.models.tables import KhataEntry, ReorderSuggestion, Route, Shop
from app.schemas_agent import (
    KhataBalance,
    KhataBook,
    KhataCreate,
    KhataEntryOut,
    KhataHeard,
    KhataHeardSave,
    KhataParsed,
    ReorderOut,
    ReorderPage,
    ReorderSend,
)
from app.writes import IdempotencyKey, audit, begin_idempotent, body_hash, commit_idempotent
from messaging.templates import rupees
from twin.store import route_today

router = APIRouter(prefix="/v1")


# ---------------------------------------------------------------- reorder


def _reorder_out(r: ReorderSuggestion, role: Role) -> ReorderOut:
    total = sum(ln["amount_paise"] for ln in r.lines)
    # A take-back line's lot is another shop's: only the office sees which one (minimal data).
    lines = r.lines if role in OFFICE else [{**ln, "lot_id": None} for ln in r.lines]
    if role == ACCOUNTANT:  # the reason quotes the shop's selling rate, which the accountant never sees (§8.1)
        lines = [{**ln, "reason": "", "days_of_cover": None} for ln in lines]
    return ReorderOut(id=r.id, shop_id=r.shop_id, for_on=r.for_on, lines=lines, budget_left_paise=r.budget_left_paise,
                      total_paise=total, status=r.status, created_at=r.created_at,
                      over_budget_paise=max(0, total - r.budget_left_paise) if r.status == "sent" else 0)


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
    out = _reorder_out(row, p.role)
    await commit_idempotent(p, idem, out, 201)
    return out


@router.get("/shops/{shop_id}/reorder-suggestions", response_model=ReorderPage, operation_id="list_reorder_suggestions",
            tags=["reorder"], responses=responses(401, 404))
async def list_reorders(shop_id: uuid.UUID,
                        for_on: date | None = Query(None, description="Only this van day's orders (task 24: the "
                                                                       "receipt after `already_sent`, whatever the age)"),
                        status_: str | None = Query(None, alias="status", description="Only this status, e.g. sent"),
                        p: Principal = Depends(principal)) -> ReorderPage:
    shop = await shop_for_own_data(p, shop_id)
    q = select(ReorderSuggestion).where(ReorderSuggestion.shop_id == shop.id)
    if for_on is not None:
        q = q.where(ReorderSuggestion.for_on == for_on)
    if status_:
        q = q.where(ReorderSuggestion.status == status_)
    rows = (await p.session.exec(q.order_by(col(ReorderSuggestion.created_at).desc()).limit(20))).all()
    return ReorderPage(items=[_reorder_out(r, p.role) for r in rows])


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
    return ReorderPage(items=[_reorder_out(r, p.role) for r in rows])


@router.post("/reorder-suggestions/{suggestion_id}/send", response_model=ReorderOut, operation_id="send_reorder",
             tags=["reorder"], responses=responses(401, 403, 404, 409, 422))
async def send_reorder(suggestion_id: uuid.UUID, body: ReorderSend, request: Request,
                       idempotency_key: IdempotencyKey = None, p: Principal = Depends(principal)) -> ReorderOut:
    """The owner sends the (edited) order to the distributor. Lines are the suggested items with the owner's
    quantities (0 drops a line). Nothing is ordered before this. Over the weekly budget → 409 `over_budget`, unless
    the owner explicitly chose "Send anyway" for exactly this overage (`over_budget_accepted_paise`); the overspend
    is then recorded in the audit row. An all-zero order → 422."""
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
    if total == 0:
        raise ApiError(422, "validation_error", "Order at least one pack", "every line is 0")
    # The shop row is locked while the budget is checked and spent, so two sends (or a send and the agent's own
    # conditional update for a move) can't both pass on the same rupees.
    locked = (await p.session.exec(select(Shop).where(Shop.id == shop.id).with_for_update()
                                   .execution_options(populate_existing=True))).one()
    # One sent order per shop and van day. Checked under the shop lock that every send takes, so a second
    # suggestion for the same day (after a lost answer) can never be sent and charged as well.
    other = (await p.session.exec(select(ReorderSuggestion.id).where(
        ReorderSuggestion.shop_id == shop.id, ReorderSuggestion.for_on == fresh.for_on,
        ReorderSuggestion.status == "sent", ReorderSuggestion.id != fresh.id))).first()
    if other is not None:
        await p.session.rollback()
        raise ApiError(409, "already_sent", "This van day's order was already sent", str(other))
    left = max(0, locked.weekly_budget_paise - locked.spent_this_week_paise)
    over = max(0, total - left)
    # The owner's yes covers exactly the overage the dialog showed; any other overage needs a fresh yes.
    if over > 0 and over != body.over_budget_accepted_paise:
        await p.session.rollback()
        raise ApiError(409, "over_budget", "This order is over this week's budget",
                       f"over by {over} paise. Lower a quantity, or accept the overage (over_budget_accepted_paise).")
    await p.session.exec(update(Shop).where(Shop.id == shop.id).values(
        spent_this_week_paise=Shop.spent_this_week_paise + total, version=Shop.version + 1, updated_at=utcnow()))
    edited = new_lines != fresh.lines
    fresh.budget_left_paise = left  # what this order was checked against, so over_budget_paise reads true
    fresh.lines, fresh.status = new_lines, "sent"
    fresh.version, fresh.updated_at = fresh.version + 1, utcnow()
    p.session.add(fresh)
    audit(p.session, p.distributor_id, p.id, "reorder.sent", "reorder_suggestion", fresh.id,
          {"shop_id": shop.id, "total_paise": total, "edited": edited, "lines": len(new_lines),
           "over_budget": bool(over), "over_paise": over})
    out = _reorder_out(fresh, p.role)
    await commit_idempotent(p, idem, out, 200)
    copy_order_to_whatsapp(shop, fresh.id, fresh.for_on, new_lines, total)
    return out


def order_text(shop_name: str, for_on: date, lines: list[dict], total_paise: int) -> str:
    """The distributor's copy of a sent order, as one WhatsApp message (p67)."""
    rows = [f"{ln['qty']} × {ln.get('name') or ln['item_id']}" for ln in lines if ln["qty"] > 0]
    return (f"New order from {shop_name} for the van on {for_on.strftime('%a %d %b')}:\n" + "\n".join(rows)
            + f"\nTotal {rupees(total_paise)}. Sent from Stockbridge.")


def copy_order_to_whatsapp(shop: Shop, order_id: uuid.UUID, for_on: date, lines: list[dict], total_paise: int) -> None:
    """After the order is committed: a copy to the distributor's order desk on WhatsApp, when one is set and the
    bridge is on. Never fails the send: the order already stands in the app."""
    from app.config import get_settings
    from messaging.whatsapp import OutboundMessage, is_live, sender

    to = get_settings().whatsapp_order_to
    if not to or not is_live():
        return
    sender().send(OutboundMessage(shop_id=shop.id, request_id=order_id, key="order.sent", locale="en",
                                  text=order_text(shop.name, for_on, lines, total_paise), reason="order", to=to))


# ---------------------------------------------------------------- khata


async def _khata_shop(p: Principal, shop_id: uuid.UUID) -> Shop:
    shop = await shop_for_own_data(p, shop_id)
    if p.role in OFFICE:
        raise not_found("shop")  # the distributor never sees a shop's khata
    return shop


@router.get("/shops/{shop_id}/khata", response_model=KhataBook, operation_id="get_khata", tags=["khata"],
            responses=responses(401, 404))
async def get_khata(shop_id: uuid.UUID, customer: str | None = Query(None, max_length=60,
                                                                      description="Only this customer's entries"),
                    p: Principal = Depends(principal)) -> KhataBook:
    """The udhaar book: entries (newest first, at most 200; pass `customer` for one customer's ledger) and what
    each customer owes, with the date the current due started."""
    shop = await _khata_shop(p, shop_id)
    rows = (await p.session.exec(select(KhataEntry).where(KhataEntry.shop_id == shop.id)
                                 .order_by(col(KhataEntry.noted_at).desc(), col(KhataEntry.id).desc()))).all()
    return khata_book(rows, customer)


def khata_book(rows: list[KhataEntry], customer: str | None = None) -> KhataBook:
    """Balances and dues from every entry (newest first in `rows`). Pure, so the math is tested on its own."""
    bal: dict[str, int] = {}
    since: dict[str, object] = {}
    for r in reversed(rows):  # oldest first: the due starts again each time the balance goes above zero
        before = bal.get(r.customer_label, 0)
        after = before + r.amount_paise
        bal[r.customer_label] = after
        if after <= 0:
            since[r.customer_label] = None
        elif before <= 0:
            since[r.customer_label] = r.noted_at
    balances = [KhataBalance(customer_label=k, balance_paise=v, since=since.get(k) if v > 0 else None)
                for k, v in sorted(bal.items(), key=lambda kv: (-kv[1], kv[0]))]
    shown = [r for r in rows if customer is None or r.customer_label == customer.strip()]
    return KhataBook(entries=[KhataEntryOut.model_validate(r) for r in shown[:200]], balances=balances,
                     total_due_paise=sum(max(0, v) for v in bal.values()))


async def _add_khata(p: Principal, request: Request, shop: Shop, label: str, amount: int, source: str,
                     noted_at, idem_key, digest: str) -> KhataEntryOut:
    idem = await begin_idempotent(p, request, idem_key, digest)
    shop_id = shop.id  # read now: a rollback below expires the row
    now = utcnow()
    if noted_at is not None and noted_at > now + timedelta(minutes=5):
        raise ApiError(422, "validation_error", "Check the request", "noted_at is in the future")
    # The entry itself keeps the key (task 24): a replay after the idempotency record expired finds it here.
    if idem_key is not None and (kept := await _kept_khata(p, shop.id, idem_key, digest)) is not None:
        return kept
    row = KhataEntry(distributor_id=p.distributor_id, shop_id=shop.id, customer_label=label.strip(),
                     amount_paise=amount, noted_at=noted_at or now, source=source, created_by_user_id=p.id,
                     client_key=idem_key, client_hash=digest if idem_key is not None else None)
    p.session.add(row)
    try:
        await p.session.flush()
    except IntegrityError:
        # A concurrent retry with the same key won: answer with its entry.
        await p.session.rollback()
        kept = await _kept_khata(p, shop_id, idem_key, digest) if idem_key is not None else None
        if kept is None:
            raise
        return kept
    out = KhataEntryOut.model_validate(row)
    await commit_idempotent(p, idem, out, 201)
    return out


async def _kept_khata(p: Principal, shop_id: uuid.UUID, key: uuid.UUID, digest: str) -> KhataEntryOut | None:
    """The entry an earlier request with this key made, or None. The same key with another body is a 422, as for any key."""
    row = (await p.session.exec(select(KhataEntry).where(KhataEntry.shop_id == shop_id,
                                                         KhataEntry.client_key == key))).first()
    if row is None:
        return None
    if row.client_hash != digest:
        raise ApiError(422, "idempotency_mismatch", "This key was used with a different request")
    return KhataEntryOut.model_validate(row)


@router.post("/shops/{shop_id}/khata", response_model=KhataEntryOut, status_code=status.HTTP_201_CREATED,
             operation_id="create_khata_entry", tags=["khata"], responses=responses(401, 404, 422))
async def add_khata(shop_id: uuid.UUID, body: KhataCreate, request: Request, idempotency_key: IdempotencyKey = None,
                    p: Principal = Depends(principal)) -> KhataEntryOut:
    shop = await _khata_shop(p, shop_id)
    if body.amount_paise == 0:
        raise ApiError(422, "validation_error", "Check the request", "amount_paise can't be 0")
    return await _add_khata(p, request, shop, body.customer_label, body.amount_paise, body.source, body.noted_at,
                            idempotency_key, body_hash(body.model_dump_json()))


@router.post("/shops/{shop_id}/khata/parse", response_model=KhataParsed, operation_id="parse_khata_words",
             tags=["khata"], responses=responses(401, 403, 404, 422))
async def parse_khata(shop_id: uuid.UUID, body: KhataHeard, p: Principal = Depends(principal)) -> KhataParsed:
    """Read what the owner said ("Sharma ji 120 udhaar") back as a name and an amount. Writes nothing and keeps
    nothing: the app shows it, and the owner's tap saves it with `POST /khata` (`source="voice"`). Needs the shop's
    live microphone consent. 422 `not_understood` when the name or amount is missing."""
    shop = await _khata_shop(p, shop_id)
    await cf.require_consent(p.session, shop.id, "microphone")
    line = khata_rules.parse(body.text)
    if line is None:
        raise ApiError(422, "not_understood", "Say the name and the amount", "e.g. 'Sharma ji 120 udhaar'")
    return KhataParsed(customer_label=line.customer_label, amount_paise=line.amount_rupees * 100)


@router.post("/shops/{shop_id}/khata/heard", response_model=KhataEntryOut, status_code=status.HTTP_201_CREATED,
             operation_id="create_khata_entry_from_voice", tags=["khata"], responses=responses(401, 403, 404, 409, 422))
async def add_khata_heard(shop_id: uuid.UUID, body: KhataHeardSave, request: Request,
                          idempotency_key: IdempotencyKey = None, p: Principal = Depends(principal)) -> KhataEntryOut:
    """Add an entry from what the owner said ("Sharma ji 120 udhaar", "Sharma ji ne 50 diye"), only after the owner
    saw it read back (ADR-033): `read_back` must equal what the words say, or 409 `read_back_required` with the
    parsed name and amount in `detail`, and nothing is written. The text is parsed by rules and not stored. Needs the
    shop's live microphone consent (403 `consent_missing`). 422 `not_understood` when the name or amount is missing."""
    shop = await _khata_shop(p, shop_id)
    # The words came from the microphone: the shop's microphone consent must be live now (like the counter).
    await cf.require_consent(p.session, shop.id, "microphone")
    line = khata_rules.parse(body.text)
    if line is None:
        raise ApiError(422, "not_understood", "Say the name and the amount", "e.g. 'Sharma ji 120 udhaar'")
    heard = KhataParsed(customer_label=line.customer_label, amount_paise=line.amount_rupees * 100)
    if body.read_back != heard:  # money on khata is saved only as the owner saw it (AGENTS.md §5)
        raise ApiError(409, "read_back_required", "Check the name and amount, then save", heard.model_dump_json())
    return await _add_khata(p, request, shop, line.customer_label, line.amount_rupees * 100, "voice", body.noted_at,
                            idempotency_key, body_hash(body.model_dump_json()))
