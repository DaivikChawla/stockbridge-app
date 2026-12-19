"""Voice-note draft parsing for owner stock intake (p78).

Parsing writes NO stock, creates NO receipts, and touches NO live Counter/UPI state.
Audio is never stored; transcripts are never logged.
"""
from __future__ import annotations

import uuid
from datetime import date

from fastapi import APIRouter, Depends, status
from pydantic import BaseModel, Field

from app.api.stock_intake import intake_shop
from app.authz import Principal, principal
from app.capture_flow import consent_live, load_catalogue
from app.config import get_settings
from app.errors import ApiError, not_found, responses
from app.models.enums import Locale
from capture.stock_voice import MAX_TEXT_LEN, parse_stock_voice

router = APIRouter(prefix="/v1", tags=["stock-intake"])


class VoiceStockParseIn(BaseModel):
    text: str = Field(min_length=1, max_length=MAX_TEXT_LEN)
    locale: Locale = Locale.en


class VoiceStockRowOut(BaseModel):
    item_id: str | None = None
    candidates: list[str] = Field(default_factory=list)
    qty: int | None = None
    cases: int | None = None
    units_per_case: int | None = None
    unit_kind: str = "packs"
    mrp_paise: int | None = None
    purchase_cost_paise: int | None = None
    batch_code: str | None = None
    expiry_on: date | None = None
    expiry_hint: str | None = None
    missing_fields: list[str] = Field(default_factory=list)
    uncertain_fields: list[str] = Field(default_factory=list)
    spoken_label: str = ""


class VoiceStockDraftOut(BaseModel):
    rows: list[VoiceStockRowOut] = Field(default_factory=list)


async def voice_intake_shop(p: Principal, shop_id: uuid.UUID):
    """Requires both manual intake (confirmation endpoint) and voice intake enabled, plus owner scope."""
    if not get_settings().voice_stock_intake_enabled:
        raise not_found("voice stock intake")
    return await intake_shop(p, shop_id)


@router.get("/shops/{shop_id}/stock-intake/voice", status_code=status.HTTP_204_NO_CONTENT,
            operation_id="voice_stock_intake_available", responses=responses(401, 403, 404))
async def voice_stock_intake_available(shop_id: uuid.UUID, p: Principal = Depends(principal)) -> None:
    """The Add stock screen shows Voice note only when both flags are enabled for this owner."""
    await voice_intake_shop(p, shop_id)


@router.post("/shops/{shop_id}/stock-intake/voice/parse", response_model=VoiceStockDraftOut,
             operation_id="parse_voice_stock_intake", responses=responses(401, 403, 404, 409, 422))
async def parse_voice_stock_intake(shop_id: uuid.UUID, body: VoiceStockParseIn,
                                   p: Principal = Depends(principal)) -> VoiceStockDraftOut:
    """Parse one spoken inventory note into editable draft rows. Writes no stock and requires mic consent."""
    shop = await voice_intake_shop(p, shop_id)
    if not await consent_live(p.session, shop.id, "microphone"):
        raise ApiError(409, "consent_required", "Turn on microphone consent before using voice stock intake")
    cat = await load_catalogue(p.session, p.distributor_id)
    rows = parse_stock_voice(body.text, cat)
    return VoiceStockDraftOut(rows=[VoiceStockRowOut(**r.__dict__) for r in rows])
