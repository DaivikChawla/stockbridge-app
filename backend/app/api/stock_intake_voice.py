"""Voice-note draft parsing for owner stock intake (p78).

Parsing writes NO stock, creates NO receipts, and touches NO live Counter/UPI state.
Audio is never stored; transcripts are never logged.
"""
from __future__ import annotations

import asyncio
import json
import os
import re
import uuid
from datetime import date

import httpx
from fastapi import APIRouter, Depends, status
from pydantic import BaseModel, Field

from app.api.stock_intake import intake_shop
from app.authz import Principal, principal
from app.capture_flow import load_catalogue, require_consent
from app.config import get_settings
from app.errors import not_found, responses
from app.models.enums import Locale
from capture.catalogue import Catalogue, tokens
from capture.stock_voice import (
    MAX_BATCH_LEN,
    MAX_QTY,
    MAX_ROWS,
    MAX_TEXT_LEN,
    VoiceStockRow,
    _match_pack,
    _recompute_flags,
    _rupees_to_paise,
    _valid_date,
    parse_stock_voice,
)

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


def _parse_iso_date(raw: object) -> date | None:
    if not isinstance(raw, str) or not re.fullmatch(r"\d{4}-\d{2}-\d{2}", raw.strip()):
        return None
    y, mo, d = (int(x) for x in raw.strip().split("-"))
    return _valid_date(y, mo, d)


def _extract_voice_with_llm(text: str, cat: Catalogue) -> list[VoiceStockRow]:
    """Optional fast structured fallback for informal/Hinglish spoken notes. Never invents expiry or units-per-case."""
    settings = get_settings()
    key = (os.getenv("BILL_PHOTO_GROQ_API_KEY") or settings.bill_photo_groq_api_key).strip()
    model = (os.getenv("WHATSAPP_HELP_GROQ_MODEL") or settings.whatsapp_help_groq_model).strip()
    if not key or not model:
        return []
    prompt = (
        "Extract kirana stock-intake items from the owner's spoken note as JSON: "
        '{"items":[{"name":string,"qty":int|null,"cases":int|null,"units_per_case":int|null,'
        '"mrp_rs":number|null,"cost_rs":number|null,"batch":string|null,'
        '"expiry_on":"YYYY-MM-DD"|null,"expiry_hint":"YYYY-MM"|null}]}. '
        "Collapse spaces inside spoken batch codes (e.g. 'batch B 12' -> 'B12'). "
        "Keep printed MRP and purchase cost distinct. "
        "NEVER invent expiry dates, batch codes, cost, or units_per_case — use null if not explicitly spoken."
    )
    from speech import llm
    try:
        with httpx.Client(transport=llm.transport, timeout=5.0) as client:
            resp = client.post(
                "https://api.groq.com/openai/v1/chat/completions",
                headers={"Authorization": f"Bearer {key}", "User-Agent": "Stockbridge"},
                json={
                    "model": model,
                    "temperature": 0,
                    "max_tokens": 450,
                    "response_format": {"type": "json_object"},
                    "messages": [
                        {"role": "system", "content": prompt},
                        {"role": "user", "content": text},
                    ],
                },
            )
        resp.raise_for_status()
        raw = resp.json()["choices"][0]["message"]["content"]
        payload = json.loads(raw) if isinstance(raw, str) else None
        items = payload.get("items") if isinstance(payload, dict) else None
        if not isinstance(items, list):
            return []
    except (httpx.HTTPError, KeyError, IndexError, ValueError, TypeError):
        return []

    out: list[VoiceStockRow] = []
    for item in items[:MAX_ROWS]:
        if not isinstance(item, dict):
            continue
        name = str(item.get("name") or "").strip()[:64]
        mrp_raw = item.get("mrp_rs")
        mrp_paise = _rupees_to_paise(str(mrp_raw)) if isinstance(mrp_raw, (int, float)) and not isinstance(mrp_raw, bool) and mrp_raw >= 0 else None
        cost_raw = item.get("cost_rs")
        cost_paise = _rupees_to_paise(str(cost_raw)) if isinstance(cost_raw, (int, float)) and not isinstance(cost_raw, bool) and cost_raw >= 0 else None
        cands, label, _ = _match_pack(tokens(name), cat) if name else ([], "", set())
        if len(cands) > 1 and mrp_paise is not None and cat.in_paise:
            cands = [c for c in cands if cat.by_id[c].price == mrp_paise] or cands
        item_id = cands[0] if len(cands) == 1 else None
        qty_raw = item.get("qty")
        qty = qty_raw if isinstance(qty_raw, int) and not isinstance(qty_raw, bool) and 1 <= qty_raw <= MAX_QTY else None
        cases_raw = item.get("cases")
        cases = cases_raw if isinstance(cases_raw, int) and not isinstance(cases_raw, bool) and 1 <= cases_raw <= MAX_QTY else None
        upc_raw = item.get("units_per_case")
        upc = upc_raw if isinstance(upc_raw, int) and not isinstance(upc_raw, bool) and 1 <= upc_raw <= MAX_QTY else None
        unit_kind = "cases" if cases is not None else "packs"
        if cases is not None and upc is not None and qty is None and cases * upc <= MAX_QTY:
            qty = cases * upc
        batch_raw = item.get("batch")
        batch = re.sub(r"\s+", "", batch_raw).strip()[:MAX_BATCH_LEN] if isinstance(batch_raw, str) and batch_raw.strip() else None
        exp = _parse_iso_date(item.get("expiry_on"))
        hint_raw = item.get("expiry_hint")
        hint = hint_raw.strip()[:24] if not exp and isinstance(hint_raw, str) and re.fullmatch(r"\d{4}-\d{2}", hint_raw.strip()) else None
        if not cands and qty is None and cases is None and mrp_paise is None and cost_paise is None and batch is None and exp is None:
            continue
        row = VoiceStockRow(
            item_id=item_id,
            candidates=cands,
            qty=qty,
            cases=cases,
            units_per_case=upc,
            unit_kind=unit_kind,
            mrp_paise=mrp_paise,
            purchase_cost_paise=cost_paise,
            batch_code=batch,
            expiry_on=exp,
            expiry_hint=hint,
            spoken_label=cat.by_id[item_id].label if item_id else (label or name),
        )
        _recompute_flags(row, cat)
        out.append(row)
    return out


def _needs_llm_enrichment(rows: list[VoiceStockRow]) -> bool:
    if not rows:
        return True
    return any(
        r.item_id is None or r.qty is None or r.purchase_cost_paise is None or r.batch_code is None or r.expiry_on is None
        for r in rows
    )


def _merge_voice_rows(primary: list[VoiceStockRow], llm_rows: list[VoiceStockRow], cat: Catalogue) -> list[VoiceStockRow]:
    if not llm_rows:
        return primary
    if not primary:
        return llm_rows
    if len(primary) != len(llm_rows):
        # Prefer the parse that extracted more filled structured fields overall.
        def _score(rs: list[VoiceStockRow]) -> int:
            return sum(
                int(r.item_id is not None) + int(r.qty is not None) + int(r.mrp_paise is not None)
                + int(r.purchase_cost_paise is not None) + int(r.batch_code is not None) + int(r.expiry_on is not None)
                for r in rs
            )
        return llm_rows if _score(llm_rows) > _score(primary) else primary
    for dst, src in zip(primary, llm_rows, strict=True):
        if dst.item_id is None and src.item_id is not None:
            dst.item_id = src.item_id
            dst.candidates = src.candidates
            dst.spoken_label = src.spoken_label
        if dst.qty is None and src.qty is not None:
            dst.qty = src.qty
        if dst.mrp_paise is None and src.mrp_paise is not None:
            dst.mrp_paise = src.mrp_paise
        if dst.purchase_cost_paise is None and src.purchase_cost_paise is not None:
            dst.purchase_cost_paise = src.purchase_cost_paise
        if dst.batch_code is None and src.batch_code is not None:
            dst.batch_code = src.batch_code
        if dst.expiry_on is None and src.expiry_on is not None:
            dst.expiry_on = src.expiry_on
            dst.expiry_hint = None
        elif dst.expiry_hint is None and src.expiry_hint is not None:
            dst.expiry_hint = src.expiry_hint
        _recompute_flags(dst, cat)
    return primary


@router.post("/shops/{shop_id}/stock-intake/voice/parse", response_model=VoiceStockDraftOut,
             operation_id="parse_voice_stock_intake", responses=responses(401, 403, 404, 422))
async def parse_voice_stock_intake(shop_id: uuid.UUID, body: VoiceStockParseIn,
                                   p: Principal = Depends(principal)) -> VoiceStockDraftOut:
    """Parse one spoken inventory note into editable draft rows. Writes no stock and requires mic consent."""
    shop = await voice_intake_shop(p, shop_id)
    await require_consent(p.session, shop.id, "microphone")
    cat = await load_catalogue(p.session, p.distributor_id)
    rows = parse_stock_voice(body.text, cat)
    if _needs_llm_enrichment(rows):
        # Release pooled DB connection before optional external LLM call.
        await p.session.commit()
        llm_rows = await asyncio.to_thread(_extract_voice_with_llm, body.text, cat)
        rows = _merge_voice_rows(rows, llm_rows, cat)
    return VoiceStockDraftOut(rows=[VoiceStockRowOut(**r.__dict__) for r in rows])
