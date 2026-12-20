"""Inbound WhatsApp bill-photo draft endpoint (p82).

Authenticated strictly by the shared bridge bearer token (`WHATSAPP_BRIDGE_TOKEN`).
Extracts invoice headers and line items into a read-only WhatsApp draft summary using
the existing in-memory bill photo parser (`capture/bill_photo.py`).

Safety guarantees:
- Default off behind `WHATSAPP_INBOUND_ENABLED=false`.
- Writes ZERO stock and stores NO images, sender phone numbers, or raw invoice text.
- Never infers expiry dates or treats ordered quantity as received.
- Deduplicates repeated `message_id` deliveries in memory so retries never double-reply.
"""
from __future__ import annotations

import asyncio
import hashlib
import hmac
import logging
import re
import uuid
from collections import deque
from functools import partial

from fastapi import APIRouter, Depends, Header
from pydantic import BaseModel, Field
from sqlmodel import select
from sqlmodel.ext.asyncio.session import AsyncSession

from app.api.stock_intake_bill_photo import INVOICE_AUDIT_ACTION
from app.capture_flow import load_catalogue
from app.config import get_settings
from app.db import bind_tenant, get_session
from app.errors import ApiError, not_found, responses, unauthorized
from app.limits import VISION_GATE
from app.models.tables import AuditEvent, Distributor, Shop
from capture.bill_photo import (
    BillPhotoDraft,
    decode_image_base64,
    extract_invoice_with_vision,
    invoice_ref_hash,
    normalize_invoice_ref,
)

router = APIRouter(prefix="/v1", tags=["stock-intake"])
log = logging.getLogger("stockbridge.whatsapp.inbound")

_SEEN_MAX = 500
_seen_order: deque[str] = deque()
_seen_ids: set[str] = set()


class InboundBillIn(BaseModel):
    message_id: str = Field(min_length=1, max_length=128)
    sender_phone: str = Field(min_length=6, max_length=32)
    image_base64: str = Field(min_length=16, max_length=7_000_000)
    mime_type: str | None = Field(default=None, max_length=64)


class InboundBillOut(BaseModel):
    duplicate: bool = False
    ocr_status: str = "ok"  # "ok" | "unavailable" | "skipped"
    invoice_ref: str | None = None
    duplicate_invoice: bool = False
    item_count: int = 0
    reply_text: str = ""


def _normalise_digits(raw: str) -> str:
    d = re.sub(r"\D", "", raw or "")
    if len(d) == 10:
        return f"91{d}"
    return d


def _check_bridge_token(auth_header: str | None) -> None:
    expected = get_settings().whatsapp_bridge_token
    if not expected or len(expected) < 16:
        raise ApiError(503, "bridge_unconfigured", "WhatsApp bridge token is not configured", "")
    got_digest = hashlib.sha256(str(auth_header or "").encode()).digest()
    want_digest = hashlib.sha256(f"Bearer {expected}".encode()).digest()
    if not hmac.compare_digest(got_digest, want_digest):
        raise unauthorized("unauthorized", "Invalid bridge token.")


def _mark_seen(message_id: str) -> bool:
    """Return True if newly recorded, False if duplicate."""
    if message_id in _seen_ids:
        return False
    _seen_ids.add(message_id)
    _seen_order.append(message_id)
    while len(_seen_order) > _SEEN_MAX:
        old = _seen_order.popleft()
        _seen_ids.discard(old)
    return True


def resolve_shop_mapping(raw_map: str, sender_phone: str) -> uuid.UUID | None:
    sender = _normalise_digits(sender_phone)
    if not sender:
        return None
    for entry in (raw_map or "").split(","):
        entry = entry.strip()
        if ":" not in entry:
            continue
        phone_raw, shop_raw = entry.split(":", 1)
        if _normalise_digits(phone_raw) == sender:
            try:
                return uuid.UUID(shop_raw.strip())
            except ValueError:
                return None
    return None


def _fmt_rs(paise: int | None) -> str:
    if paise is None:
        return "missing"
    rupees = paise / 100
    return f"Rs {int(rupees)}" if paise % 100 == 0 else f"Rs {rupees:.2f}"


def format_bill_reply(draft: BillPhotoDraft, *, duplicate_invoice: bool) -> str:
    """Format a concise WhatsApp draft summary (<= 1500 chars) without writing stock."""
    if not draft.rows:
        return (
            "Could not read clear line items from this bill photo.\n"
            "No stock was added. Try a brighter, flat photo or add items in Stockbridge -> Stock -> + Add stock."
        )
    header = f"Invoice {draft.invoice_ref}" if draft.invoice_ref else "Bill photo"
    lines = [f"{header} — {len(draft.rows)} item(s) found (DRAFT ONLY, no stock added yet):"]
    if duplicate_invoice:
        lines.append("WARNING: This invoice reference was already recorded for your shop. Review before adding.")
    for idx, row in enumerate(draft.rows[:8], start=1):
        label = (row.line_label or row.item_id or "Unknown pack")[:38]
        qty = f"{row.ordered_qty} {row.unit_kind} ordered" if row.ordered_qty is not None else "qty missing"
        mrp = f"MRP {_fmt_rs(row.mrp_paise)}"
        cost_paise = row.net_cost_paise if row.net_cost_paise is not None else row.purchase_cost_paise
        cost = f"Cost {_fmt_rs(cost_paise)}"
        batch = f"Batch {row.batch_code}" if row.batch_code else "Batch missing"
        if row.expiry_on is not None:
            exp = f"Exp {row.expiry_on.isoformat()}"
        elif row.expiry_hint:
            exp = f"Exp {row.expiry_hint} (full date needed)"
        else:
            exp = "Exp missing"
        lines.append(f"{idx}. {label}: {qty} | {mrp} | {cost} | {batch} | {exp}")
    if len(draft.rows) > 8:
        lines.append(f"...and {len(draft.rows) - 8} more item(s).")
    lines.append("")
    lines.append("Review and confirm in Stockbridge -> Stock -> + Add stock.")
    lines.append("(Ordered qty is unconfirmed until you check what arrived; missing batch/expiry stay blocked.)")
    return "\n".join(lines)[:1500]


async def _resolve_target_shop(session: AsyncSession, sender_phone: str) -> tuple[uuid.UUID, uuid.UUID] | None:
    s = get_settings()
    mapped_shop_id = resolve_shop_mapping(s.whatsapp_inbound_shop_map, sender_phone)
    if mapped_shop_id is not None:
        dist_rows = (await session.exec(select(Distributor))).all()
        for d in dist_rows:
            bind_tenant(session, d.id)
            shop = (await session.exec(select(Shop).where(
                Shop.distributor_id == d.id, Shop.id == mapped_shop_id,
            ))).first()
            if shop is not None:
                return d.id, shop.id
        return None
    if s.demo_mode:
        dist = (await session.exec(select(Distributor).where(Distributor.is_synthetic.is_(True)))).first()
        if dist is not None:
            bind_tenant(session, dist.id)
            shop = (await session.exec(select(Shop).order_by(Shop.name))).first()
            if shop is not None:
                return dist.id, shop.id
    return None


async def _is_duplicate_invoice(session: AsyncSession, distributor_id: uuid.UUID, shop_id: uuid.UUID,
                                invoice_ref: str | None) -> bool:
    if not invoice_ref or not normalize_invoice_ref(invoice_ref):
        return False
    digest = invoice_ref_hash(shop_id, invoice_ref)
    rows = (await session.exec(select(AuditEvent).where(
        AuditEvent.distributor_id == distributor_id,
        AuditEvent.action == INVOICE_AUDIT_ACTION,
        AuditEvent.entity == "shop",
        AuditEvent.entity_id == str(shop_id),
    ))).all()
    return any((r.detail or {}).get("invoice_ref_hash") == digest for r in rows)


@router.post("/inbound/whatsapp/bill", response_model=InboundBillOut, operation_id="inbound_whatsapp_bill",
             responses=responses(401, 404, 422, 503))
async def inbound_whatsapp_bill(
    body: InboundBillIn,
    authorization: str | None = Header(default=None),
    session: AsyncSession = Depends(get_session),
) -> InboundBillOut:
    """Extract a draft summary from a forwarded bill photo without writing stock."""
    if not get_settings().whatsapp_inbound_enabled:
        raise not_found("inbound whatsapp bill intake")
    _check_bridge_token(authorization)
    if body.message_id in _seen_ids:
        return InboundBillOut(duplicate=True, ocr_status="skipped", item_count=0, reply_text="")

    target = await _resolve_target_shop(session, body.sender_phone)
    if target is None:
        return InboundBillOut(
            ocr_status="skipped",
            reply_text="This number is not linked to an approved Stockbridge shop. No stock was added.",
        )
    distributor_id, shop_id = target

    decoded = decode_image_base64(body.image_base64)
    if decoded is None:
        raise ApiError(422, "invalid_image", "Unsupported or oversized image",
                       "Send a PNG, JPEG, or WebP photo under 5 MB.")
    image_bytes, mime = decoded
    cat = await load_catalogue(session, distributor_id)
    await session.commit()  # p88: no database connection held while the photo is read
    draft = await VISION_GATE.run(
        partial(asyncio.to_thread, extract_invoice_with_vision, image_bytes, mime, cat, timeout=20.0))
    del image_bytes  # drop raw bytes immediately after in-memory extraction

    if draft is None:
        log.info("whatsapp.inbound_bill shop=%s ocr=unavailable", shop_id)
        return InboundBillOut(
            ocr_status="unavailable",
            item_count=0,
            reply_text=(
                "Bill photo received, but automatic reading is temporarily unavailable.\n"
                "No stock was added. Please enter items in Stockbridge -> Stock -> + Add stock."
            ),
        )

    _mark_seen(body.message_id)
    dup = await _is_duplicate_invoice(session, distributor_id, shop_id, draft.invoice_ref)
    reply = format_bill_reply(draft, duplicate_invoice=dup)
    if get_settings().whatsapp_write_enabled and draft.rows:
        from app.api.whatsapp_write import owner_target, save_bill_photo_draft

        verified = await owner_target(session, body.sender_phone)
        if verified is not None and verified[1] == shop_id:
            saved = await save_bill_photo_draft(session, distributor_id, shop_id, body.message_id, draft, cat)
            if saved is not None:
                await session.commit()
                ready_count = sum(1 for r in (saved.rows_json or []) if not r.get("missing_fields"))
                if saved.missing_fields and ready_count > 0:
                    reply = (
                        f"{reply}\n\n"
                        f"Draft code: {saved.short_code}\n"
                        f"Reply 'add' or 'confirm' to save the {ready_count} ready item(s) now, "
                        f"or reply with the missing batch/expiry dates."
                    )[:1500]
                elif saved.missing_fields:
                    reply = (
                        f"{reply}\n\n"
                        f"Draft code: {saved.short_code}\n"
                        f"Reply normally with the missing details (e.g. 'row 1 cost 8, batch B1, exp 30/06/2027') or 'cancel'."
                    )[:1500]
                else:
                    reply = (
                        f"{reply}\n\n"
                        f"Draft code: {saved.short_code}\n"
                        f"Reply 'add' or 'confirm' to save all items now, or 'cancel'."
                    )[:1500]
    log.info("whatsapp.inbound_bill shop=%s ocr=ok items=%d dup=%s", shop_id, len(draft.rows), dup)
    return InboundBillOut(
        duplicate=False,
        ocr_status="ok",
        invoice_ref=draft.invoice_ref,
        duplicate_invoice=dup,
        item_count=len(draft.rows),
        reply_text=reply,
    )
