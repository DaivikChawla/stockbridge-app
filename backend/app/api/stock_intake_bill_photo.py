"""Purchase bill photo stock intake endpoints (p79).

Parsing writes NO stock, stores NO images, logs NO invoice text or supplier details, and never infers expiry dates.
Duplicate invoice detection stores only a salted per-shop SHA-256 hash in `audit_event` after owner confirmation.
"""
from __future__ import annotations

import asyncio
import uuid
from datetime import date
from typing import Annotated

from fastapi import APIRouter, Depends, Header, Request, status
from pydantic import BaseModel, Field
from sqlmodel import select

from app.api.stock_intake import intake_shop
from app.authz import Principal, principal
from app.capture_flow import load_catalogue
from app.config import get_settings
from app.errors import ApiError, not_found, responses
from app.limits import BILL_PHOTO_PER_USER, VISION_GATE
from app.models.tables import AuditEvent, Route
from app.writes import audit, begin_idempotent, body_hash, route_write
from capture.bill_photo import (
    MAX_REF_LEN,
    MAX_TEXT_LEN,
    BillPhotoDraft,
    decode_image_base64,
    extract_invoice_with_vision,
    invoice_ref_hash,
    normalize_invoice_ref,
    parse_invoice_text,
    parse_pack_date_text,
)

router = APIRouter(prefix="/v1", tags=["stock-intake"])
INVOICE_AUDIT_ACTION = "stock.invoice_confirmed"


class BillPhotoTextIn(BaseModel):
    text: str = Field(min_length=1, max_length=MAX_TEXT_LEN)
    invoice_ref: str | None = Field(default=None, max_length=MAX_REF_LEN)


class BillPhotoImageIn(BaseModel):
    image_base64: str = Field(min_length=16, max_length=7_000_000)


class PackDateTextIn(BaseModel):
    text: str = Field(min_length=1, max_length=1000)


class BillPhotoRowOut(BaseModel):
    item_id: str | None = None
    candidates: list[str] = Field(default_factory=list)
    ordered_qty: int | None = None
    unit_kind: str = "packs"
    mrp_paise: int | None = None
    purchase_cost_paise: int | None = None
    discount_pct: float | None = None
    discount_paise: int | None = None
    net_cost_paise: int | None = None
    batch_code: str | None = None
    expiry_on: date | None = None
    expiry_hint: str | None = None
    missing_fields: list[str] = Field(default_factory=list)
    uncertain_fields: list[str] = Field(default_factory=list)
    line_label: str = ""


class BillPhotoDraftOut(BaseModel):
    ocr_status: str = "ok"  # "ok" | "unavailable"
    invoice_ref: str | None = None
    invoice_date: date | None = None
    supplier_name: str | None = None
    duplicate_invoice: bool = False
    rows: list[BillPhotoRowOut] = Field(default_factory=list)


class PackDateOut(BaseModel):
    batch_code: str | None = None
    expiry_on: date | None = None
    expiry_hint: str | None = None


class RecordInvoiceIn(BaseModel):
    invoice_ref: str = Field(min_length=1, max_length=MAX_REF_LEN)
    receipt_count: int = Field(gt=0, le=100, strict=True)


class RecordInvoiceOut(BaseModel):
    recorded: bool
    duplicate_invoice: bool


async def bill_photo_shop(p: Principal, shop_id: uuid.UUID):
    if not get_settings().bill_photo_stock_intake_enabled:
        raise not_found("bill photo stock intake")
    return await intake_shop(p, shop_id)


async def _is_duplicate_invoice(p: Principal, shop_id: uuid.UUID, invoice_ref: str | None) -> bool:
    if not invoice_ref or not normalize_invoice_ref(invoice_ref):
        return False
    digest = invoice_ref_hash(shop_id, invoice_ref)
    rows = (await p.session.exec(select(AuditEvent).where(
        AuditEvent.distributor_id == p.distributor_id,
        AuditEvent.action == INVOICE_AUDIT_ACTION,
        AuditEvent.entity == "shop",
        AuditEvent.entity_id == str(shop_id),
    ))).all()
    return any((r.detail or {}).get("invoice_ref_hash") == digest for r in rows)


async def _to_out(p: Principal, shop_id: uuid.UUID, draft: BillPhotoDraft, *, ocr_status: str = "ok") -> BillPhotoDraftOut:
    dup = await _is_duplicate_invoice(p, shop_id, draft.invoice_ref)
    return BillPhotoDraftOut(
        ocr_status=ocr_status,
        invoice_ref=draft.invoice_ref,
        invoice_date=draft.invoice_date,
        supplier_name=draft.supplier_name,
        duplicate_invoice=dup,
        rows=[BillPhotoRowOut(**r.__dict__) for r in draft.rows],
    )


@router.get("/shops/{shop_id}/stock-intake/bill-photo", status_code=status.HTTP_204_NO_CONTENT,
            operation_id="bill_photo_stock_intake_available", responses=responses(401, 403, 404))
async def bill_photo_stock_intake_available(shop_id: uuid.UUID, p: Principal = Depends(principal)) -> None:
    """The Add stock screen shows Bill photo only when both manual and bill photo flags are enabled."""
    await bill_photo_shop(p, shop_id)


@router.post("/shops/{shop_id}/stock-intake/bill-photo/parse", response_model=BillPhotoDraftOut,
             operation_id="parse_bill_photo_text", responses=responses(401, 403, 404, 422))
async def parse_bill_photo_text(shop_id: uuid.UUID, body: BillPhotoTextIn,
                                p: Principal = Depends(principal)) -> BillPhotoDraftOut:
    """Parse OCR or pasted purchase bill text into editable drafts. Writes no stock."""
    await bill_photo_shop(p, shop_id)
    cat = await load_catalogue(p.session, p.distributor_id)
    draft = parse_invoice_text(body.text, cat, invoice_ref_override=body.invoice_ref)
    return await _to_out(p, shop_id, draft)


@router.post("/shops/{shop_id}/stock-intake/bill-photo/pack-date", response_model=PackDateOut,
             operation_id="parse_pack_date_text", responses=responses(401, 403, 404, 422))
async def parse_pack_date_text_api(shop_id: uuid.UUID, body: PackDateTextIn,
                                   p: Principal = Depends(principal)) -> PackDateOut:
    """Extract batch code and printed expiry date from a pack-date label snippet. Never infers a day."""
    await bill_photo_shop(p, shop_id)
    got = parse_pack_date_text(body.text)
    return PackDateOut(**got.__dict__)


@router.post("/shops/{shop_id}/stock-intake/bill-photo/image", response_model=BillPhotoDraftOut,
             operation_id="extract_bill_photo_image", responses=responses(401, 403, 404, 422))
async def extract_bill_photo_image(shop_id: uuid.UUID, body: BillPhotoImageIn,
                                   p: Principal = Depends(principal)) -> BillPhotoDraftOut:
    """Accept an in-memory bill image (PNG/JPEG/WebP <= 5 MiB). Drops bytes immediately; never stores or logs."""
    await bill_photo_shop(p, shop_id)
    decoded = decode_image_base64(body.image_base64)
    if decoded is None:
        raise ApiError(422, "invalid_image", "Upload a PNG, JPEG, or WebP image up to 5 MB")
    image_bytes, mime = decoded
    BILL_PHOTO_PER_USER.hit(str(p.id))  # p88: 20 photos a minute per user, far above a real owner's pace
    cat = await load_catalogue(p.session, p.distributor_id)
    # p88: give the database connection back while the photo is read (up to ~12 s), and read at most two at once.
    await p.session.commit()
    draft = await VISION_GATE.run(lambda: asyncio.to_thread(extract_invoice_with_vision, image_bytes, mime, cat))
    if draft is None:
        return BillPhotoDraftOut(ocr_status="unavailable", rows=[])
    return await _to_out(p, shop_id, draft, ocr_status="ok")


@router.post("/shops/{shop_id}/stock-intake/bill-photo/record-invoice", response_model=RecordInvoiceOut,
             operation_id="record_confirmed_invoice", responses=responses(401, 403, 404, 409, 422))
async def record_confirmed_invoice(request: Request, shop_id: uuid.UUID, body: RecordInvoiceIn,
                                   idempotency_key: Annotated[uuid.UUID, Header(alias="Idempotency-Key")],
                                   p: Principal = Depends(principal)) -> RecordInvoiceOut:
    """Record a salted hash of a confirmed invoice reference for per-shop duplicate detection."""
    shop = await bill_photo_shop(p, shop_id)
    if not normalize_invoice_ref(body.invoice_ref):
        raise ApiError(422, "invalid_invoice_ref", "Enter a valid invoice reference")
    digest = body_hash(f"{shop_id}:{normalize_invoice_ref(body.invoice_ref)}:{body.receipt_count}")
    idem = await begin_idempotent(p, request, idempotency_key, digest)

    async def mutate(route: Route) -> tuple[RecordInvoiceOut, list]:
        dup = await _is_duplicate_invoice(p, shop_id, body.invoice_ref)
        audit(p.session, p.distributor_id, p.id, INVOICE_AUDIT_ACTION, "shop", shop_id, {
            "invoice_ref_hash": invoice_ref_hash(shop_id, body.invoice_ref),
            "receipt_count": body.receipt_count,
        })
        return RecordInvoiceOut(recorded=True, duplicate_invoice=dup), []

    return await route_write(request, p, shop.route_id, mutate, idem, status_code=200)
