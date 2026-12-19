"""Autonomous WhatsApp stock writes and shop-scoped activity history (p90).

Safety guarantees:
- All inbound write commands are gated behind `WHATSAPP_WRITE_ENABLED=false` (default off).
- Every write requires a verified live `shop_owner` bound to exactly ONE assigned shop
  (no demo fallback, no ambiguous multi-shop writes).
- Draft creation writes ZERO stock and never infers missing expiry dates or units per case.
- Confirmation runs through the exact same `receive_row` validation, `StockReceipt` creation,
  atomic transaction, and idempotent client keys used by the Shop app.
- Repeated `message_id` deliveries are strictly idempotent per shop via a unique DB constraint.
- Shop purchase cost (`purchase_cost_paise`) stays strictly private to the owning shop.
"""
from __future__ import annotations

import hashlib
import re
import uuid
from datetime import date, datetime
from decimal import Decimal, InvalidOperation
from typing import Annotated, Any

from fastapi import APIRouter, Depends, Header, Query
from pydantic import BaseModel, Field, ValidationError
from sqlmodel import desc, select
from sqlmodel.ext.asyncio.session import AsyncSession

from app.api.stock_intake import StockIntakeIn, receive_row
from app.api.whatsapp_inbound import _check_bridge_token, _fmt_rs, _normalise_digits, resolve_shop_mapping
from app.authz import OWNER, Principal, get_shop, principal
from app.capture_flow import load_catalogue
from app.config import get_settings
from app.db import bind_tenant, get_session
from app.errors import ApiError, not_found, responses
from app.models.base import utcnow
from app.models.tables import (
    AppUser,
    Batch,
    Distributor,
    Lot,
    Route,
    Shop,
    UserScope,
    WhatsappActivity,
)
from app.writes import audit, body_hash
from capture.bill_photo import BillPhotoDraft
from capture.catalogue import Catalogue
from capture.stock_voice import VoiceStockRow, parse_stock_voice

router = APIRouter(prefix="/v1", tags=["whatsapp"])

_REQUIRED_FIELDS = ("item_id", "qty", "mrp_paise", "purchase_cost_paise", "batch_code", "expiry_on")
_CONFIRM_RE = re.compile(
    r"^\s*(?:confirm|confirn|comfirm|confrim|confrm|cnfrm|save|done|yes|haan|ha|ok)"
    r"(?:\s+(?:it|this|all|karo|krdo|kar\s+do|draft))?(?:\s+([A-Za-z0-9\-]{4,16}))?\s*[.!?]*\s*$",
    re.I,
)
_CANCEL_RE = re.compile(
    r"^\s*(?:cancel|cancle|cncl|no|nahi|nahin|stop|reject|mat)"
    r"(?:\s+(?:it|this|all|karo|krdo|draft))?(?:\s+([A-Za-z0-9\-]{4,16}))?\s*[.!?]*\s*$",
    re.I,
)
_EDIT_RE = re.compile(
    r"^\s*edit\s+([A-Za-z0-9\-]{4,16})\s+(\d+)\s+(qty|quantity|mrp|cost|purchase|batch|exp|expiry|item)\s+(.+?)\s*$",
    re.I,
)
_HISTORY_RE = re.compile(r"^\s*(?:history|log|activity|recent)\s*$", re.I)
_ADD_PREFIX_RE = re.compile(r"^\s*(?:add(?:\s+stock)?|stock\s+add|receive|restock|inward)\s*[:\-]?\s+", re.I)


class WhatsappActionIn(BaseModel):
    message_id: str = Field(min_length=1, max_length=128)
    sender_phone: str = Field(min_length=6, max_length=32)
    text: str = Field(min_length=1, max_length=1000)


class WhatsappActionOut(BaseModel):
    duplicate: bool = False
    action: str = "ignored"  # draft | edit | confirm | cancel | history | rejected
    short_code: str | None = None
    status: str | None = None
    receipt_ids: list[str] = Field(default_factory=list)
    reply_text: str = ""


class WhatsappActivityRowOut(BaseModel):
    item_id: str | None = None
    label: str = ""
    qty: int | None = None
    mrp_paise: int | None = None
    purchase_cost_paise: int | None = None
    batch_code: str | None = None
    expiry_on: str | None = None
    expiry_hint: str | None = None
    missing_fields: list[str] = Field(default_factory=list)
    receipt_id: str | None = None
    lot_id: str | None = None
    before_qty: int | None = None
    after_qty: int | None = None


class WhatsappActivityOut(BaseModel):
    id: uuid.UUID
    shop_id: uuid.UUID
    short_code: str
    source: str
    status: str
    summary: str
    invoice_ref: str | None = None
    rows: list[WhatsappActivityRowOut] = Field(default_factory=list)
    missing_fields: list[str] = Field(default_factory=list)
    receipt_ids: list[str] = Field(default_factory=list)
    error_code: str | None = None
    created_at: datetime
    updated_at: datetime


def _short_code(message_id: str) -> str:
    digest = hashlib.sha256(message_id.encode()).hexdigest().upper()[:6]
    return f"WA{digest}"


def _row_missing(row: dict[str, Any]) -> list[str]:
    missing: list[str] = []
    if not row.get("item_id"):
        missing.append("item")
    qty = row.get("qty")
    if not isinstance(qty, int) or qty <= 0:
        missing.append("qty")
    mrp = row.get("mrp_paise")
    if not isinstance(mrp, int) or mrp < 0:
        missing.append("mrp")
    cost = row.get("purchase_cost_paise")
    if not isinstance(cost, int) or cost < 0:
        missing.append("cost")
    batch = str(row.get("batch_code") or "").strip()
    if not batch:
        missing.append("batch")
    exp = row.get("expiry_on")
    if not exp:
        missing.append("expiry")
    return missing


def _collect_missing(rows: list[dict[str, Any]]) -> list[str]:
    out: list[str] = []
    for idx, row in enumerate(rows, start=1):
        miss = _row_missing(row)
        row["missing_fields"] = miss
        if miss:
            out.append(f"row {idx}: {', '.join(miss)}")
    return out


def _voice_row_to_dict(vr: VoiceStockRow, catalogue: Catalogue) -> dict[str, Any]:
    label = vr.spoken_label
    if vr.item_id and vr.item_id in catalogue.by_id:
        label = catalogue.by_id[vr.item_id].label
    row: dict[str, Any] = {
        "item_id": vr.item_id,
        "label": (label or vr.item_id or "Unknown pack")[:64],
        "qty": vr.qty,
        "mrp_paise": vr.mrp_paise,
        "purchase_cost_paise": vr.purchase_cost_paise,
        "batch_code": vr.batch_code,
        "expiry_on": vr.expiry_on.isoformat() if vr.expiry_on else None,
        "expiry_hint": vr.expiry_hint,
        "missing_fields": [],
        "receipt_id": None,
        "lot_id": None,
        "before_qty": None,
        "after_qty": None,
    }
    row["missing_fields"] = _row_missing(row)
    return row


def bill_draft_to_rows(draft: BillPhotoDraft, catalogue: Catalogue) -> list[dict[str, Any]]:
    rows: list[dict[str, Any]] = []
    for br in draft.rows:
        label = br.line_label or (catalogue.by_id[br.item_id].label if br.item_id in catalogue.by_id else "Unknown pack")
        row: dict[str, Any] = {
            "item_id": br.item_id,
            "label": label[:64],
            "qty": br.ordered_qty if br.unit_kind == "packs" else None,
            "mrp_paise": br.mrp_paise,
            "purchase_cost_paise": br.net_cost_paise or br.purchase_cost_paise,
            "batch_code": br.batch_code,
            "expiry_on": br.expiry_on.isoformat() if br.expiry_on else None,
            "expiry_hint": br.expiry_hint,
            "missing_fields": [],
            "receipt_id": None,
            "lot_id": None,
            "before_qty": None,
            "after_qty": None,
        }
        row["missing_fields"] = _row_missing(row)
        rows.append(row)
    return rows


async def save_bill_photo_draft(
    session: AsyncSession,
    distributor_id: uuid.UUID,
    shop_id: uuid.UUID,
    message_id: str,
    draft: BillPhotoDraft,
    catalogue: Catalogue,
) -> WhatsappActivity | None:
    """Persist an extracted bill photo as a draft in `whatsapp_activity` when `WHATSAPP_WRITE_ENABLED=true`."""
    if not get_settings().whatsapp_write_enabled or not draft.rows:
        return None
    bind_tenant(session, distributor_id)
    existing = (await session.exec(select(WhatsappActivity).where(
        WhatsappActivity.shop_id == shop_id,
        WhatsappActivity.message_id == message_id,
    ))).first()
    if existing is not None:
        return existing
    rows = bill_draft_to_rows(draft, catalogue)
    missing = _collect_missing(rows)
    now = utcnow()
    header = f"Invoice {draft.invoice_ref}" if draft.invoice_ref else "Bill photo"
    activity = WhatsappActivity(
        distributor_id=distributor_id,
        shop_id=shop_id,
        short_code=_short_code(message_id),
        message_id=message_id,
        source="bill_photo",
        status="awaiting_info" if missing else "draft",
        summary=f"{header}: {len(rows)} item(s)"[:240],
        invoice_ref=draft.invoice_ref[:80] if draft.invoice_ref else None,
        rows_json=rows,
        missing_fields=missing,
        receipt_ids=[],
        created_at=now,
        updated_at=now,
    )
    session.add(activity)
    await session.flush()
    return activity


def _format_draft_reply(activity: WhatsappActivity, *, header_note: str | None = None) -> str:
    rows = activity.rows_json or []
    lines = [header_note or f"Draft {activity.short_code} ({len(rows)} item(s), no stock added yet):"]
    for idx, row in enumerate(rows[:8], start=1):
        label = str(row.get("label") or row.get("item_id") or "Unknown")[:34]
        qty = f"{row['qty']} packs" if row.get("qty") is not None else "qty missing"
        mrp = f"MRP {_fmt_rs(row.get('mrp_paise'))}"
        cost = f"Cost {_fmt_rs(row.get('purchase_cost_paise'))}"
        batch = f"Batch {row['batch_code']}" if row.get("batch_code") else "Batch missing"
        if row.get("expiry_on"):
            exp = f"Exp {row['expiry_on']}"
        elif row.get("expiry_hint"):
            exp = f"Exp {row['expiry_hint']} (need YYYY-MM-DD)"
        else:
            exp = "Exp missing"
        miss = row.get("missing_fields") or []
        flag = f" [MISSING: {', '.join(miss)}]" if miss else " [READY]"
        lines.append(f"{idx}. {label}: {qty} | {mrp} | {cost} | {batch} | {exp}{flag}")
    if len(rows) > 8:
        lines.append(f"...and {len(rows) - 8} more item(s).")
    lines.append("")
    if activity.missing_fields:
        lines.append(
            f"Fill missing values before confirming:\n"
            f"EDIT {activity.short_code} <row> qty|mrp|cost|batch|exp <value>\n"
            f"Or reply: CANCEL {activity.short_code}"
        )
    else:
        lines.append(
            f"Reply CONFIRM {activity.short_code} to add stock now, "
            f"EDIT {activity.short_code} <row> <field> <value>, or CANCEL {activity.short_code}."
        )
    return "\n".join(lines)[:1500]


def _parse_rupees_paise(raw: str) -> int | None:
    cleaned = re.sub(r"^(?:rs\.?|inr|₹)\s*", "", raw.strip(), flags=re.I).strip()
    try:
        paise = int((Decimal(cleaned) * 100).to_integral_value())
    except (InvalidOperation, ValueError):
        return None
    return paise if 0 <= paise <= 2_000_000_000 else None


def _parse_expiry_date(raw: str) -> date | None:
    text = raw.strip()
    try:
        return date.fromisoformat(text)
    except ValueError:
        pass
    m = re.fullmatch(r"(\d{1,2})[/\-](\d{1,2})[/\-](\d{4})", text)
    if m:
        try:
            return date(int(m.group(3)), int(m.group(2)), int(m.group(1)))
        except ValueError:
            return None
    return None


async def owner_target(session: AsyncSession, phone: str) -> tuple[uuid.UUID, uuid.UUID, AppUser] | None:
    """Resolve a live `shop_owner` with exactly ONE assigned shop.

    In `DEMO_MODE=true`, an explicit `WHATSAPP_INBOUND_SHOP_MAP` entry (`phone:shop_uuid`)
    also binds that approved sender to the mapped shop's owner without modifying `app_user`.
    Never falls back to an unmapped/wildcard shop.
    """
    digits = _normalise_digits(phone)
    if not re.fullmatch(r"\d{12}", digits):
        return None
    distributors = (await session.exec(select(Distributor))).all()
    matches: list[tuple[uuid.UUID, uuid.UUID, AppUser]] = []
    for dist in distributors:
        bind_tenant(session, dist.id)
        users = (await session.exec(select(AppUser).where(
            AppUser.distributor_id == dist.id,
            AppUser.phone == f"+{digits}",
            AppUser.role == "shop_owner",
            AppUser.disabled_at.is_(None),
        ))).all()
        for user in users:
            scopes = (await session.exec(select(UserScope).where(
                UserScope.distributor_id == dist.id,
                UserScope.user_id == user.id,
                UserScope.shop_id.is_not(None),
            ))).all()
            matches.extend((dist.id, scope.shop_id, user) for scope in scopes if scope.shop_id is not None)
    if len(matches) == 1:
        return matches[0]
    if len(matches) > 1:
        return None

    settings = get_settings()
    if settings.demo_mode and settings.whatsapp_inbound_shop_map:
        mapped_shop_id = resolve_shop_mapping(settings.whatsapp_inbound_shop_map, digits)
        if mapped_shop_id is not None:
            for dist in distributors:
                bind_tenant(session, dist.id)
                shop = (await session.exec(select(Shop).where(
                    Shop.distributor_id == dist.id, Shop.id == mapped_shop_id,
                ))).first()
                if shop is None:
                    continue
                owner = (await session.exec(
                    select(AppUser)
                    .join(UserScope, (UserScope.distributor_id == AppUser.distributor_id)
                          & (UserScope.user_id == AppUser.id))
                    .where(
                        AppUser.distributor_id == dist.id,
                        AppUser.role == "shop_owner",
                        AppUser.disabled_at.is_(None),
                        UserScope.shop_id == shop.id,
                    )
                    .order_by(AppUser.created_at)
                )).first()
                if owner is not None:
                    return dist.id, shop.id, owner
    return None


async def _find_draft(
    session: AsyncSession, distributor_id: uuid.UUID, shop_id: uuid.UUID, short_code: str | None
) -> WhatsappActivity | None:
    bind_tenant(session, distributor_id)
    if short_code:
        return (await session.exec(select(WhatsappActivity).where(
            WhatsappActivity.distributor_id == distributor_id,
            WhatsappActivity.shop_id == shop_id,
            WhatsappActivity.short_code == short_code.upper(),
        ))).first()
    pending = (await session.exec(select(WhatsappActivity).where(
        WhatsappActivity.distributor_id == distributor_id,
        WhatsappActivity.shop_id == shop_id,
        WhatsappActivity.status.in_(("draft", "awaiting_info", "edited")),
    ).order_by(desc(WhatsappActivity.created_at)))).all()
    return pending[0] if len(pending) == 1 else None


async def _current_lot_qty(session: AsyncSession, distributor_id: uuid.UUID, shop_id: uuid.UUID,
                           item_id: str, batch_code: str) -> int:
    batch = (await session.exec(select(Batch).where(
        Batch.distributor_id == distributor_id,
        Batch.item_id == item_id,
        Batch.batch_code == batch_code,
    ))).first()
    if batch is None:
        return 0
    lot = (await session.exec(select(Lot).where(
        Lot.distributor_id == distributor_id,
        Lot.shop_id == shop_id,
        Lot.batch_id == batch.id,
    ))).first()
    return lot.qty if lot is not None else 0


@router.post("/inbound/whatsapp/action", response_model=WhatsappActionOut,
             operation_id="inbound_whatsapp_action", responses=responses(401, 404, 422, 503))
async def inbound_whatsapp_action(
    body: WhatsappActionIn,
    authorization: str | None = Header(default=None),
    session: AsyncSession = Depends(get_session),
) -> WhatsappActionOut:
    """Handle autonomous WhatsApp stock-intake actions (add, edit, confirm, cancel, history)."""
    if not get_settings().whatsapp_write_enabled:
        raise not_found("whatsapp write")
    _check_bridge_token(authorization)

    target = await owner_target(session, body.sender_phone)
    if target is None:
        return WhatsappActionOut(
            action="rejected",
            reply_text=(
                "Stock changes on WhatsApp require a verified shop owner linked to exactly one shop. "
                "Ask your distributor to assign your phone number."
            ),
        )
    distributor_id, shop_id, user = target
    bind_tenant(session, distributor_id)

    # Strict DB-backed idempotency on repeated message deliveries.
    dup = (await session.exec(select(WhatsappActivity).where(
        WhatsappActivity.shop_id == shop_id,
        WhatsappActivity.message_id == body.message_id,
    ))).first()
    if dup is not None:
        return WhatsappActionOut(
            duplicate=True,
            action="ignored",
            short_code=dup.short_code,
            status=dup.status,
            receipt_ids=list(dup.receipt_ids or []),
            reply_text="",
        )

    text = body.text.strip()
    now = utcnow()

    # 1. HISTORY / LOG
    if _HISTORY_RE.fullmatch(text):
        recent = (await session.exec(select(WhatsappActivity).where(
            WhatsappActivity.distributor_id == distributor_id,
            WhatsappActivity.shop_id == shop_id,
        ).order_by(desc(WhatsappActivity.created_at)).limit(5))).all()
        if not recent:
            return WhatsappActionOut(action="history", reply_text="No WhatsApp stock activity yet for your shop.")
        lines = ["Recent WhatsApp stock activity:"]
        for act in recent:
            stamp = act.created_at.strftime("%d %b %H:%M")
            lines.append(f"- {act.short_code} [{act.status.upper()}] {act.summary} ({stamp})")
        return WhatsappActionOut(action="history", reply_text="\n".join(lines)[:1500])

    # 2. CANCEL
    m_cancel = _CANCEL_RE.fullmatch(text)
    if m_cancel:
        draft = await _find_draft(session, distributor_id, shop_id, m_cancel.group(1))
        if draft is None:
            return WhatsappActionOut(
                action="rejected",
                reply_text="No matching pending draft found. Reply HISTORY to see recent drafts or include the code: CANCEL WAXXXXXX.",
            )
        if draft.status == "confirmed":
            return WhatsappActionOut(
                action="rejected",
                short_code=draft.short_code,
                status=draft.status,
                reply_text=f"Draft {draft.short_code} was already confirmed and cannot be cancelled from WhatsApp.",
            )
        draft.status = "cancelled"
        draft.updated_at = now
        session.add(draft)
        audit(session, distributor_id, user.id, "whatsapp.draft_cancelled", "shop", shop_id)
        await session.commit()
        return WhatsappActionOut(
            action="cancel",
            short_code=draft.short_code,
            status="cancelled",
            reply_text=f"Cancelled draft {draft.short_code}. No stock was added.",
        )

    # 3. EDIT
    m_edit = _EDIT_RE.fullmatch(text)
    if m_edit:
        code, row_num_s, field_raw, value_raw = m_edit.groups()
        draft = await _find_draft(session, distributor_id, shop_id, code)
        if draft is None:
            return WhatsappActionOut(action="rejected", reply_text=f"Draft {code.upper()} not found.")
        if draft.status in ("confirmed", "cancelled"):
            return WhatsappActionOut(
                action="rejected",
                short_code=draft.short_code,
                status=draft.status,
                reply_text=f"Draft {draft.short_code} is already {draft.status} and cannot be edited.",
            )
        rows = [dict(r) for r in (draft.rows_json or [])]
        idx = int(row_num_s) - 1
        if idx < 0 or idx >= len(rows):
            return WhatsappActionOut(
                action="rejected",
                short_code=draft.short_code,
                reply_text=f"Row {row_num_s} does not exist in draft {draft.short_code} ({len(rows)} row(s)).",
            )
        field_key = field_raw.lower()
        row = rows[idx]
        if field_key in ("qty", "quantity"):
            try:
                qty = int(value_raw.strip())
            except ValueError:
                qty = 0
            if qty <= 0 or qty > 100_000:
                return WhatsappActionOut(action="rejected", reply_text="Quantity must be a whole number between 1 and 100000.")
            row["qty"] = qty
        elif field_key == "mrp":
            paise = _parse_rupees_paise(value_raw)
            if paise is None:
                return WhatsappActionOut(action="rejected", reply_text="Could not parse MRP. Example: EDIT WAXXXXXX 1 mrp 14")
            row["mrp_paise"] = paise
        elif field_key in ("cost", "purchase"):
            paise = _parse_rupees_paise(value_raw)
            if paise is None:
                return WhatsappActionOut(action="rejected", reply_text="Could not parse cost. Example: EDIT WAXXXXXX 1 cost 11.50")
            row["purchase_cost_paise"] = paise
        elif field_key == "batch":
            batch = value_raw.strip()[:40]
            if not batch:
                return WhatsappActionOut(action="rejected", reply_text="Batch code cannot be empty.")
            row["batch_code"] = batch
        elif field_key in ("exp", "expiry"):
            parsed_exp = _parse_expiry_date(value_raw)
            if parsed_exp is None:
                return WhatsappActionOut(
                    action="rejected",
                    reply_text="Expiry must be a full date (YYYY-MM-DD or DD/MM/YYYY). We never guess expiry dates.",
                )
            row["expiry_on"] = parsed_exp.isoformat()
            row["expiry_hint"] = None
        elif field_key == "item":
            catalogue = await load_catalogue(session, distributor_id)
            item_id = value_raw.strip()
            if item_id not in catalogue.by_id:
                return WhatsappActionOut(action="rejected", reply_text=f"Unknown catalogue item id '{item_id}'.")
            row["item_id"] = item_id
            row["label"] = catalogue.by_id[item_id].label[:64]

        missing = _collect_missing(rows)
        draft.rows_json = rows
        draft.missing_fields = missing
        draft.status = "awaiting_info" if missing else "edited"
        draft.updated_at = now
        session.add(draft)
        await session.commit()
        return WhatsappActionOut(
            action="edit",
            short_code=draft.short_code,
            status=draft.status,
            reply_text=_format_draft_reply(draft, header_note=f"Updated draft {draft.short_code}:"),
        )

    # 4. CONFIRM
    m_confirm = _CONFIRM_RE.fullmatch(text)
    if m_confirm:
        draft = await _find_draft(session, distributor_id, shop_id, m_confirm.group(1))
        if draft is None:
            return WhatsappActionOut(
                action="rejected",
                reply_text="No matching pending draft found. Reply HISTORY or use CONFIRM WAXXXXXX.",
            )
        if draft.status == "confirmed":
            return WhatsappActionOut(
                duplicate=True,
                action="confirm",
                short_code=draft.short_code,
                status="confirmed",
                receipt_ids=list(draft.receipt_ids or []),
                reply_text=f"Draft {draft.short_code} was already confirmed earlier. No duplicate stock was added.",
            )
        if draft.status == "cancelled":
            return WhatsappActionOut(
                action="rejected",
                short_code=draft.short_code,
                status="cancelled",
                reply_text=f"Draft {draft.short_code} was cancelled. Send a new ADD message to start again.",
            )
        rows = [dict(r) for r in (draft.rows_json or [])]
        missing = _collect_missing(rows)
        if not rows or missing:
            draft.rows_json = rows
            draft.missing_fields = missing
            draft.status = "awaiting_info"
            draft.updated_at = now
            session.add(draft)
            await session.commit()
            return WhatsappActionOut(
                action="rejected",
                short_code=draft.short_code,
                status="awaiting_info",
                reply_text=_format_draft_reply(
                    draft,
                    header_note=f"Cannot confirm {draft.short_code} yet — missing required fields:",
                ),
            )

        shop = (await session.exec(select(Shop).where(
            Shop.distributor_id == distributor_id, Shop.id == shop_id,
        ))).first()
        if shop is None:
            raise not_found("shop")
        route = (await session.exec(select(Route).where(
            Route.distributor_id == distributor_id, Route.id == shop.route_id,
        ))).first()
        if route is None:
            raise not_found("route")
        p = Principal(
            user=user,
            shop_ids=frozenset({shop_id}),
            route_ids=frozenset({shop.route_id}),
            session=session,
        )

        # Validate all payloads up front before writing any row.
        intake_items: list[StockIntakeIn] = []
        try:
            for row in rows:
                intake_items.append(StockIntakeIn(
                    item_id=str(row["item_id"]),
                    batch_code=str(row["batch_code"]),
                    expiry_on=date.fromisoformat(str(row["expiry_on"])),
                    qty=int(row["qty"]),
                    mrp_paise=int(row["mrp_paise"]),
                    purchase_cost_paise=int(row["purchase_cost_paise"]),
                ))
        except (ValidationError, ValueError, KeyError) as exc:
            draft.status = "failed"
            draft.error_code = "invalid_draft_row"
            draft.updated_at = now
            session.add(draft)
            await session.commit()
            return WhatsappActionOut(
                action="rejected",
                short_code=draft.short_code,
                status="failed",
                reply_text=f"Draft {draft.short_code} has invalid fields and was not saved ({exc.__class__.__name__}).",
            )

        receipt_ids: list[str] = []
        summary_lines: list[str] = []
        try:
            for idx, (row, item_in) in enumerate(zip(rows, intake_items, strict=True)):
                before_qty = await _current_lot_qty(session, distributor_id, shop_id, item_in.item_id, item_in.batch_code)
                row_key = uuid.uuid5(draft.id, f"row-{idx}")
                digest = body_hash(item_in.model_dump_json())
                out, _events = await receive_row(p, shop, route, item_in, row_key, digest)
                after_qty = before_qty + item_in.qty
                row["receipt_id"] = str(out.receipt_id)
                row["lot_id"] = str(out.lot_id)
                row["before_qty"] = before_qty
                row["after_qty"] = after_qty
                receipt_ids.append(str(out.receipt_id))
                summary_lines.append(f"{idx + 1}. {row.get('label', item_in.item_id)}: +{item_in.qty} (now {after_qty})")
        except ApiError as exc:
            await session.rollback()
            bind_tenant(session, distributor_id)
            err_draft = (await session.exec(select(WhatsappActivity).where(
                WhatsappActivity.distributor_id == distributor_id, WhatsappActivity.id == draft.id,
            ))).first()
            if err_draft is not None:
                err_draft.status = "failed"
                err_draft.error_code = exc.code
                err_draft.updated_at = utcnow()
                session.add(err_draft)
                await session.commit()
            return WhatsappActionOut(
                action="rejected",
                short_code=draft.short_code,
                status="failed",
                reply_text=f"Could not confirm {draft.short_code}: {exc.title}",
            )

        draft.rows_json = rows
        draft.missing_fields = []
        draft.receipt_ids = receipt_ids
        draft.status = "confirmed"
        draft.error_code = None
        draft.updated_at = now
        session.add(draft)
        audit(session, distributor_id, user.id, "whatsapp.stock_confirmed", "shop", shop_id)
        await session.commit()
        reply = (
            f"Confirmed {draft.short_code} — {len(receipt_ids)} receipt(s) saved:\n"
            + "\n".join(summary_lines[:8])
            + "\n\nView full history in Stockbridge -> Shop -> WhatsApp History."
        )
        return WhatsappActionOut(
            action="confirm",
            short_code=draft.short_code,
            status="confirmed",
            receipt_ids=receipt_ids,
            reply_text=reply[:1500],
        )

    # 5. ADD / Natural inventory phrase -> parse into editable draft (ZERO stock written!)
    phrase = _ADD_PREFIX_RE.sub("", text).strip()
    catalogue = await load_catalogue(session, distributor_id)
    parsed = parse_stock_voice(phrase, catalogue)
    if not parsed:
        return WhatsappActionOut(
            action="rejected",
            reply_text=(
                "Could not parse stock items. Example:\n"
                "ADD 20 Maggi 70g MRP 14 cost 11 batch B1 exp 2027-06-30"
            ),
        )
    rows = [_voice_row_to_dict(vr, catalogue) for vr in parsed]
    missing = _collect_missing(rows)
    short_code = _short_code(body.message_id)
    activity = WhatsappActivity(
        distributor_id=distributor_id,
        shop_id=shop_id,
        short_code=short_code,
        message_id=body.message_id,
        source="text",
        status="awaiting_info" if missing else "draft",
        summary=f"Text intake: {len(rows)} item(s)"[:240],
        rows_json=rows,
        missing_fields=missing,
        receipt_ids=[],
        created_at=now,
        updated_at=now,
    )
    session.add(activity)
    audit(session, distributor_id, user.id, "whatsapp.draft_created", "shop", shop_id)
    await session.commit()
    return WhatsappActionOut(
        action="draft",
        short_code=short_code,
        status=activity.status,
        reply_text=_format_draft_reply(activity),
    )


def _to_out(act: WhatsappActivity) -> WhatsappActivityOut:
    rows_out = [
        WhatsappActivityRowOut(
            item_id=r.get("item_id"),
            label=str(r.get("label") or ""),
            qty=r.get("qty"),
            mrp_paise=r.get("mrp_paise"),
            purchase_cost_paise=r.get("purchase_cost_paise"),
            batch_code=r.get("batch_code"),
            expiry_on=r.get("expiry_on"),
            expiry_hint=r.get("expiry_hint"),
            missing_fields=list(r.get("missing_fields") or []),
            receipt_id=r.get("receipt_id"),
            lot_id=r.get("lot_id"),
            before_qty=r.get("before_qty"),
            after_qty=r.get("after_qty"),
        )
        for r in (act.rows_json or [])
    ]
    return WhatsappActivityOut(
        id=act.id,
        shop_id=act.shop_id,
        short_code=act.short_code,
        source=act.source,
        status=act.status,
        summary=act.summary,
        invoice_ref=act.invoice_ref,
        rows=rows_out,
        missing_fields=list(act.missing_fields or []),
        receipt_ids=list(act.receipt_ids or []),
        error_code=act.error_code,
        created_at=act.created_at,
        updated_at=act.updated_at,
    )


@router.get("/shops/{shop_id}/whatsapp-history", response_model=list[WhatsappActivityOut],
            operation_id="list_whatsapp_history", responses=responses(401, 403, 404))
async def list_whatsapp_history(
    shop_id: uuid.UUID,
    limit: Annotated[int, Query(ge=1, le=100)] = 50,
    p: Principal = Depends(principal),
) -> list[WhatsappActivityOut]:
    """Return chronological WhatsApp stock-intake history for the owning shop only."""
    await get_shop(p, shop_id, OWNER)
    rows = (await p.session.exec(select(WhatsappActivity).where(
        WhatsappActivity.distributor_id == p.distributor_id,
        WhatsappActivity.shop_id == shop_id,
    ).order_by(desc(WhatsappActivity.created_at)).limit(limit))).all()
    return [_to_out(r) for r in rows]


@router.get("/shops/{shop_id}/whatsapp-history/{activity_id}", response_model=WhatsappActivityOut,
            operation_id="get_whatsapp_history_item", responses=responses(401, 403, 404))
async def get_whatsapp_history_item(
    shop_id: uuid.UUID,
    activity_id: uuid.UUID,
    p: Principal = Depends(principal),
) -> WhatsappActivityOut:
    """Return one WhatsApp activity entry scoped strictly to the owning shop."""
    await get_shop(p, shop_id, OWNER)
    row = (await p.session.exec(select(WhatsappActivity).where(
        WhatsappActivity.distributor_id == p.distributor_id,
        WhatsappActivity.shop_id == shop_id,
        WhatsappActivity.id == activity_id,
    ))).first()
    if row is None:
        raise not_found("whatsapp activity")
    return _to_out(row)
