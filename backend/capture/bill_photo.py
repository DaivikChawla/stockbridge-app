"""Parse distributor purchase bill text, pack-date text, and in-memory bill photos into editable stock drafts.

Pure extraction and validation: never writes stock, never stores images, never logs invoice text or supplier data,
and never infers an expiry date from typical shelf life. Invoice quantities are always treated as *ordered* until
the owner explicitly confirms the quantity received.
"""
from __future__ import annotations

import base64
import calendar
import hashlib
import io
import json
import os
import re
import subprocess
import uuid
from dataclasses import dataclass, field
from datetime import date
from decimal import Decimal, InvalidOperation

import httpx

from capture.catalogue import Catalogue, stem, tokens

MAX_IMAGE_BYTES = 5 * 1024 * 1024  # 5 MiB raw image limit
MAX_TEXT_LEN = 8000
MAX_ROWS = 40
MAX_QTY = 100_000
MAX_MONEY_PAISE = 2_000_000_000
MAX_BATCH_LEN = 40
MAX_REF_LEN = 64

_MONTHS: dict[str, int] = {
    "jan": 1, "january": 1, "feb": 2, "february": 2, "mar": 3, "march": 3, "apr": 4, "april": 4,
    "may": 5, "jun": 6, "june": 6, "jul": 7, "july": 7, "aug": 8, "august": 8,
    "sep": 9, "sept": 9, "september": 9, "oct": 10, "october": 10, "nov": 11, "november": 11,
    "dec": 12, "december": 12,
}
_MONTH_ALT = "|".join(sorted(_MONTHS, key=len, reverse=True))

_INV_REF = re.compile(
    r"(?:tax\s+)?(?:invoice|inv|bill)\s*(?:no\.?|number|#)\s*[:\-]?\s*([A-Za-z0-9][A-Za-z0-9\-/]{1,62})",
    re.IGNORECASE,
)
_INV_DATE = re.compile(
    r"(?:invoice|inv|bill)?\s*date\s*[:\-]?\s*(\d{4}-\d{2}-\d{2}|\d{1,2}[/\-]\d{1,2}[/\-]\d{2,4})",
    re.IGNORECASE,
)
_SUPPLIER = re.compile(r"(?:supplier|from|distributor|seller)\s*[:\-]\s*([^\n\r]{2,80})", re.IGNORECASE)

_BATCH = re.compile(
    r"(?:batch(?:\s*(?:code|no\.?|number|#))?|b\.?\s*no\.?|lot(?:\s*(?:code|no\.?|#))?)\s*[:\-]?\s*([A-Za-z0-9][A-Za-z0-9\-/]{0,39})",
    re.IGNORECASE,
)
_EXP_ISO = re.compile(r"(?:exp(?:iry|\.)?|use\s*by|best\s*before)\s*[:\-]?\s*(\d{4}-\d{2}-\d{2})", re.IGNORECASE)
_EXP_DMY = re.compile(
    r"(?:exp(?:iry|\.)?|use\s*by|best\s*before)\s*[:\-]?\s*(\d{1,2})[/\-](\d{1,2})[/\-](\d{2,4})",
    re.IGNORECASE,
)
_EXP_TEXT_DMY = re.compile(
    rf"(?:exp(?:iry|\.)?|use\s*by|best\s*before)\s*[:\-]?\s*(\d{{1,2}})(?:st|nd|rd|th)?[\s\-]*({_MONTH_ALT})[a-z]*[\s,\-/]+(\d{{2,4}})",
    re.IGNORECASE,
)
_EXP_TEXT_MDY = re.compile(
    rf"(?:exp(?:iry|\.)?|use\s*by|best\s*before)\s*[:\-]?\s*({_MONTH_ALT})[a-z]*\s+(\d{{1,2}})(?:st|nd|rd|th)?[\s,\-/]+(\d{{2,4}})",
    re.IGNORECASE,
)
_EXP_MY = re.compile(
    r"(?:exp(?:iry|\.)?|use\s*by|best\s*before)\s*[:\-]?\s*(\d{1,2})[/\-](\d{4})",
    re.IGNORECASE,
)
_EXP_TEXT_MY = re.compile(
    rf"(?:exp(?:iry|\.)?|use\s*by|best\s*before)\s*[:\-]?\s*({_MONTH_ALT})\s+(\d{{4}})",
    re.IGNORECASE,
)
_MRP = re.compile(r"\bmrp\s*[:\-]?\s*(?:rs\.?|₹|inr)?\s*(\d+(?:\.\d{1,2})?)", re.IGNORECASE)
_RATE = re.compile(
    r"\b(?:rate|cost|price|ptr|pts)\s*[:\-]?\s*(?:rs\.?|₹|inr)?\s*(\d+(?:\.\d{1,2})?)",
    re.IGNORECASE,
)
_DISC_PCT = re.compile(r"\b(?:disc(?:ount)?\.?\s*[:\-]?\s*)?(\d+(?:\.\d{1,2})?)\s*%", re.IGNORECASE)
_DISC_RS = re.compile(
    r"\bdisc(?:ount)?\.?\s*[:\-]?\s*(?:rs\.?|₹|inr)\s*(\d+(?:\.\d{1,2})?)",
    re.IGNORECASE,
)
_QTY = re.compile(
    r"\bqty\s*[:\-]?\s*(\d{1,5})\s*(cases?|cartons?|box(?:es)?|packs?|pkts?|pcs?|nos?|units?)?\b"
    r"|(?<![\d.,])\b(\d{1,5})\s*(qty|packs?|pkts?|pcs?|nos|cases?|cartons?|boxes?)\b",
    re.IGNORECASE,
)
_SKIP_LINE = re.compile(
    r"^\s*(?:invoice|inv|bill|date|supplier|from|distributor|seller|gst|total|subtotal|grand\s+total|tax|cgst|sgst|igst|item|description|synthetic|sample|page)\b",
    re.IGNORECASE,
)


@dataclass
class BillPhotoRow:
    item_id: str | None = None
    candidates: list[str] = field(default_factory=list)
    ordered_qty: int | None = None
    unit_kind: str = "packs"  # "packs" | "cases"
    mrp_paise: int | None = None
    purchase_cost_paise: int | None = None
    discount_pct: float | None = None
    discount_paise: int | None = None
    net_cost_paise: int | None = None
    batch_code: str | None = None
    expiry_on: date | None = None
    expiry_hint: str | None = None
    missing_fields: list[str] = field(default_factory=list)
    uncertain_fields: list[str] = field(default_factory=list)
    line_label: str = ""


@dataclass
class BillPhotoDraft:
    invoice_ref: str | None = None
    invoice_date: date | None = None
    supplier_name: str | None = None
    rows: list[BillPhotoRow] = field(default_factory=list)


@dataclass
class PackDateDraft:
    batch_code: str | None = None
    expiry_on: date | None = None
    expiry_hint: str | None = None


def detect_image_type(data: bytes) -> str | None:
    """Return MIME type only for real PNG, JPEG, or WebP magic bytes."""
    if len(data) < 12:
        return None
    if data[:8] == b"\x89PNG\r\n\x1a\n":
        return "image/png"
    if data[:3] == b"\xff\xd8\xff":
        return "image/jpeg"
    if data[:4] == b"RIFF" and data[8:12] == b"WEBP":
        return "image/webp"
    return None


def decode_image_base64(raw_b64: str) -> tuple[bytes, str] | None:
    """Decode and validate an image payload strictly in memory. Returns (bytes, mime) or None."""
    cleaned = raw_b64.strip()
    if "," in cleaned and cleaned.lower().startswith("data:"):
        cleaned = cleaned.split(",", 1)[1]
    try:
        data = base64.b64decode(cleaned, validate=True)
    except Exception:
        return None
    if not data or len(data) > MAX_IMAGE_BYTES:
        return None
    mime = detect_image_type(data)
    if mime is None:
        return None
    return data, mime


def normalize_invoice_ref(ref: str) -> str:
    return re.sub(r"[^A-Z0-9]", "", ref.strip().upper())[:MAX_REF_LEN]


def invoice_ref_hash(shop_id: uuid.UUID, ref: str) -> str:
    """Per-shop salted SHA-256 hash so duplicate detection never stores raw supplier invoice numbers."""
    norm = normalize_invoice_ref(ref)
    return hashlib.sha256(f"{shop_id}:{norm}".encode()).hexdigest()


def _to_paise(raw: str) -> int | None:
    try:
        val = int((Decimal(raw) * 100).to_integral_value())
    except (InvalidOperation, ValueError):
        return None
    return val if 0 <= val <= MAX_MONEY_PAISE else None


def _valid_date(year: int, month: int, day: int) -> date | None:
    if not (1900 <= year <= 9999 and 1 <= month <= 12):
        return None
    if not (1 <= day <= calendar.monthrange(year, month)[1]):
        return None
    return date(year, month, day)


def _parse_any_date(raw: str) -> date | None:
    raw = raw.strip()
    if re.fullmatch(r"\d{4}-\d{2}-\d{2}", raw):
        y, mo, d = (int(p) for p in raw.split("-"))
        return _valid_date(y, mo, d)
    m = re.fullmatch(r"(\d{1,2})[/\-](\d{1,2})[/\-](\d{2,4})", raw)
    if m:
        d, mo, y = int(m.group(1)), int(m.group(2)), int(m.group(3))
        if y < 100:
            y += 2000
        return _valid_date(y, mo, d)
    return None


def parse_pack_date_text(text: str) -> PackDateDraft:
    """Extract batch code and expiry date from a pack-date photo OCR snippet. Never infers a missing day."""
    cleaned = (text or "").strip()[:1000]
    batch: str | None = None
    m = _BATCH.search(cleaned)
    if m:
        batch = m.group(1).strip()[:MAX_BATCH_LEN]
    exp, hint, _ = _extract_expiry(cleaned)
    return PackDateDraft(batch_code=batch, expiry_on=exp, expiry_hint=hint)


def _extract_expiry(text: str) -> tuple[date | None, str | None, bool]:
    m = _EXP_ISO.search(text)
    if m:
        parsed = _parse_any_date(m.group(1))
        return parsed, (None if parsed else m.group(1)), (parsed is None)
    m = _EXP_DMY.search(text)
    if m:
        d, mo, y = int(m.group(1)), int(m.group(2)), int(m.group(3))
        if y < 100:
            y += 2000
        parsed = _valid_date(y, mo, d)
        return parsed, (None if parsed else m.group(0).strip()), (parsed is None)
    m = _EXP_TEXT_DMY.search(text)
    if m:
        d, mo, y = int(m.group(1)), _MONTHS[m.group(2).lower()], int(m.group(3))
        if y < 100:
            y += 2000
        parsed = _valid_date(y, mo, d)
        return parsed, (None if parsed else m.group(0).strip()), (parsed is None)
    m = _EXP_TEXT_MDY.search(text)
    if m:
        mo, d, y = _MONTHS[m.group(1).lower()], int(m.group(2)), int(m.group(3))
        if y < 100:
            y += 2000
        parsed = _valid_date(y, mo, d)
        return parsed, (None if parsed else m.group(0).strip()), (parsed is None)
    m = _EXP_MY.search(text)
    if m:
        mo, y = int(m.group(1)), int(m.group(2))
        hint = f"{y:04d}-{mo:02d}" if 1 <= mo <= 12 else m.group(0).strip()
        return None, hint, False
    m = _EXP_TEXT_MY.search(text)
    if m:
        return None, f"{m.group(2)}-{_MONTHS[m.group(1).lower()]:02d}", False
    return None, None, False


def compute_net_cost(gross_paise: int | None, discount_pct: float | None, discount_paise: int | None) -> int | None:
    if gross_paise is None:
        return None
    net = Decimal(gross_paise)
    if discount_pct is not None and 0 <= discount_pct <= 100:
        net = net * (Decimal(100) - Decimal(str(discount_pct))) / Decimal(100)
    if discount_paise is not None and discount_paise >= 0:
        net = max(Decimal(0), net - Decimal(discount_paise))
    return int(net.to_integral_value())


def _match_pack(words: list[str], cat: Catalogue) -> tuple[list[str], str]:
    stemmed = [stem(w) for w in words]
    best: tuple[int, int, list[str], str] | None = None
    for i in range(len(stemmed)):
        for length in range(min(cat.max_len, len(stemmed) - i), 0, -1):
            phrase = " ".join(stemmed[i:i + length])
            hits = cat.lookup.get(phrase)
            if not hits and length > 1:
                hits = cat.lookup.get(stem("".join(stemmed[i:i + length])))
            if hits:
                cand = (length, -len(hits), sorted(hits), " ".join(words[i:i + length]))
                if best is None or (cand[0], cand[1]) > (best[0], best[1]):
                    best = cand
                break
    return (best[2], best[3]) if best else ([], "")


def _finalize_row(row: BillPhotoRow, cat: Catalogue, exp_invalid: bool = False) -> BillPhotoRow:
    row.missing_fields.clear()
    row.uncertain_fields.clear()
    row.net_cost_paise = compute_net_cost(row.purchase_cost_paise, row.discount_pct, row.discount_paise)
    if not row.candidates:
        row.missing_fields.append("item_id")
    elif len(row.candidates) > 1:
        row.missing_fields.append("item_id")
        row.uncertain_fields.append("item_id")
    # Invoice qty is ALWAYS ordered until the owner confirms what arrived.
    row.missing_fields.append("received_qty")
    if row.ordered_qty is None:
        row.missing_fields.append("ordered_qty")
    else:
        row.uncertain_fields.append("received_qty")
    if row.mrp_paise is None:
        row.missing_fields.append("mrp_paise")
    elif row.item_id is not None and cat.in_paise and row.mrp_paise != cat.by_id[row.item_id].price:
        row.uncertain_fields.append("mrp_paise")
    if row.purchase_cost_paise is None:
        row.missing_fields.append("purchase_cost_paise")
    if row.batch_code is None:
        row.missing_fields.append("batch_code")
    if row.expiry_on is None:
        row.missing_fields.append("expiry_on")
        if row.expiry_hint or exp_invalid:
            row.uncertain_fields.append("expiry_on")
    return row


def _parse_invoice_line(line: str, cat: Catalogue) -> BillPhotoRow | None:
    stripped = line.strip()
    if not stripped or _SKIP_LINE.match(stripped):
        return None
    row = BillPhotoRow()
    exp, exp_hint, exp_invalid = _extract_expiry(stripped)
    row.expiry_on = exp
    row.expiry_hint = exp_hint

    m = _BATCH.search(stripped)
    if m:
        row.batch_code = m.group(1).strip()[:MAX_BATCH_LEN]
    m = _MRP.search(stripped)
    if m:
        row.mrp_paise = _to_paise(m.group(1))
    m = _RATE.search(stripped)
    if m:
        row.purchase_cost_paise = _to_paise(m.group(1))
    m = _DISC_PCT.search(stripped)
    if m:
        pct = float(m.group(1))
        if 0 <= pct <= 100:
            row.discount_pct = pct
    m = _DISC_RS.search(stripped)
    if m:
        row.discount_paise = _to_paise(m.group(1))
    m = _QTY.search(stripped)
    if m:
        q = int(m.group(1) or m.group(3))
        if 1 <= q <= MAX_QTY:
            row.ordered_qty = q
            unit_raw = (m.group(2) or m.group(4) or "").lower()
            row.unit_kind = "cases" if unit_raw.startswith(("case", "carton", "box")) else "packs"

    # Match item name against the catalogue; fall back to first column before '|' when present.
    name_part = stripped.split("|", 1)[0]
    cands, label = _match_pack(tokens(name_part), cat)
    if not cands:
        cands, label = _match_pack(tokens(stripped), cat)
    row.candidates = cands
    if len(cands) == 1:
        row.item_id = cands[0]
        row.line_label = cat.by_id[cands[0]].label
    elif cands:
        row.line_label = label
    else:
        row.line_label = name_part.strip()[:60]

    # Ignore lines with neither a catalogue match nor any numeric invoice field.
    if (not cands and row.ordered_qty is None and row.mrp_paise is None and row.purchase_cost_paise is None
            and row.batch_code is None and row.expiry_on is None):
        return None
    return _finalize_row(row, cat, exp_invalid=exp_invalid)


def parse_invoice_text(text: str, cat: Catalogue, invoice_ref_override: str | None = None) -> BillPhotoDraft:
    """Parse OCR or pasted invoice text into headers and editable draft rows."""
    cleaned = (text or "").strip()[:MAX_TEXT_LEN]
    draft = BillPhotoDraft()
    if not cleaned:
        return draft
    m = _INV_REF.search(cleaned)
    draft.invoice_ref = (invoice_ref_override or (m.group(1) if m else "")).strip()[:MAX_REF_LEN] or None
    m = _INV_DATE.search(cleaned)
    if m:
        draft.invoice_date = _parse_any_date(m.group(1))
    m = _SUPPLIER.search(cleaned)
    if m:
        draft.supplier_name = m.group(1).strip()[:80]
    for raw_line in cleaned.splitlines():
        if len(draft.rows) >= MAX_ROWS:
            break
        row = _parse_invoice_line(raw_line, cat)
        if row is not None:
            draft.rows.append(row)
    return draft


def draft_from_vision_json(payload: dict, cat: Catalogue, *, catalogue_in_prompt: bool = True) -> BillPhotoDraft:
    """Validate structured JSON extracted from an invoice image. Never invents item IDs or expiry dates."""
    draft = BillPhotoDraft(
        invoice_ref=str(payload.get("invoice_ref") or "").strip()[:MAX_REF_LEN] or None,
        invoice_date=_parse_any_date(str(payload.get("invoice_date") or "")),
        supplier_name=str(payload.get("supplier_name") or "").strip()[:80] or None,
    )
    items = payload.get("items") or []
    if not isinstance(items, list):
        return draft
    for raw in items[:MAX_ROWS]:
        if not isinstance(raw, dict):
            continue
        label = str(raw.get("name") or "").strip()[:60]
        if not catalogue_in_prompt:
            # Parse labeled values ourselves. A bare rupee amount cannot determine MRP or cost.
            fields = str(raw.get("labeled_fields") or "").strip()[:300]
            row = _parse_invoice_line(f"{label} | {fields}", cat) or BillPhotoRow()
            cands, _ = _match_pack(tokens(label), cat)
            if cat.in_paise and row.mrp_paise is not None:
                cands = [candidate for candidate in cands if cat.by_id[candidate].price == row.mrp_paise] or cands
            row.item_id = cands[0] if len(cands) == 1 else None
            row.candidates = cands
            row.line_label = cat.by_id[row.item_id].label if row.item_id is not None else label
            if label or fields:
                draft.rows.append(_finalize_row(row, cat))
            continue
        item_id = raw.get("item_id")
        cands = []
        if isinstance(item_id, str) and item_id in cat.by_id:
            cands = [item_id]
            label = cat.by_id[item_id].label
        elif label:
            cands, matched = _match_pack(tokens(label), cat)
            if matched:
                label = cat.by_id[cands[0]].label if len(cands) == 1 else matched
        qty = raw.get("ordered_qty")
        ordered_qty = int(qty) if isinstance(qty, int) and not isinstance(qty, bool) and 1 <= qty <= MAX_QTY else None
        mrp = raw.get("mrp_paise")
        mrp_paise = int(mrp) if isinstance(mrp, int) and not isinstance(mrp, bool) and 0 <= mrp <= MAX_MONEY_PAISE else None
        cost = raw.get("purchase_cost_paise")
        cost_paise = int(cost) if isinstance(cost, int) and not isinstance(cost, bool) and 0 <= cost <= MAX_MONEY_PAISE else None
        disc_pct = raw.get("discount_pct")
        dpct = float(disc_pct) if isinstance(disc_pct, (int, float)) and not isinstance(disc_pct, bool) and 0 <= disc_pct <= 100 else None
        disc_p = raw.get("discount_paise")
        dpaise = int(disc_p) if isinstance(disc_p, int) and not isinstance(disc_p, bool) and 0 <= disc_p <= MAX_MONEY_PAISE else None
        batch = str(raw.get("batch_code") or "").strip()[:MAX_BATCH_LEN] or None
        exp = _parse_any_date(str(raw.get("expiry_on") or ""))
        hint = str(raw.get("expiry_hint") or "").strip()[:24] or None
        row = BillPhotoRow(
            item_id=cands[0] if len(cands) == 1 else None,
            candidates=cands,
            ordered_qty=ordered_qty,
            unit_kind="cases" if raw.get("unit_kind") == "cases" else "packs",
            mrp_paise=mrp_paise,
            purchase_cost_paise=cost_paise,
            discount_pct=dpct,
            discount_paise=dpaise,
            batch_code=batch,
            expiry_on=exp,
            expiry_hint=None if exp else hint,
            line_label=label,
        )
        draft.rows.append(_finalize_row(row, cat))
    return draft


MAX_OCR_PIXELS = 16_000_000  # p88: a phone photo is 12 MP at most; anything bigger is refused, never decoded
MAX_OCR_SIDE = 8_000


def ocr_image_bytes(image_bytes: bytes, *, timeout: float = 10.0) -> str:
    """Run in-memory OCR on invoice image bytes via Tesseract (no temp files written). Returns '' if unavailable,
    and '' for an image over 16 MP or 8000 px a side (a decompression bomb), checked before any pixel is decoded."""
    try:
        from PIL import Image, ImageOps

        raw = Image.open(io.BytesIO(image_bytes))  # reads the header only
        rw, rh = raw.size
        if rw * rh > MAX_OCR_PIXELS or max(rw, rh) > MAX_OCR_SIDE:
            return ""
        img = ImageOps.grayscale(raw)
        w, h = img.size
        if 0 < w < 1600:
            scale = min(3, max(2, 1800 // w))
            img = img.resize((w * scale, h * scale), Image.Resampling.LANCZOS)
        img = ImageOps.autocontrast(img)
        buf = io.BytesIO()
        img.save(buf, format="PNG")
        payload = buf.getvalue()
    except Exception as e:  # PIL may be missing: then Tesseract reads the raw bytes
        if type(e).__name__ == "DecompressionBombError":
            return ""
        payload = image_bytes
    try:
        proc = subprocess.run(
            ["tesseract", "stdin", "stdout", "--psm", "4"],
            input=payload,
            capture_output=True,
            timeout=timeout,
            check=False,
        )
    except (FileNotFoundError, subprocess.TimeoutExpired, OSError):
        return ""
    if proc.returncode != 0:
        return ""
    return proc.stdout.decode("utf-8", errors="replace").strip()[:MAX_TEXT_LEN]


def _invoice_schema_prompt(cat: Catalogue | None) -> str:
    if cat is None:
        return (
            "Transcribe distributor invoice headers and every visible item row as JSON with keys "
            "invoice_ref, invoice_date (YYYY-MM-DD or null), supplier_name and items. "
            "Each item has name (as written) and labeled_fields (a string of values copied from the row, "
            "with their labels copied from the row or table header). Separate fields with |. Use labels Qty, "
            "MRP, Rate, Disc, Batch and Exp only when the photo supplies that label or its equivalent. "
            "Copy digits and dates as printed, e.g. Exp 04/2027. An amount with just Rs or ₹ has no price label. "
            "Do not confuse handwritten 'Rs' or '₹' after a number with trailing digits such as 85 or 25 (e.g. '25Rs' is NOT qty 2585). "
            "Do not add labels to it or treat it as quantity. Omit unclear fields. Do not infer or calculate values."
        )
    prompt = (
        "Extract distributor purchase invoice headers and line items as JSON with keys: "
        "invoice_ref, invoice_date (YYYY-MM-DD or null), supplier_name, items (array of objects with "
        "item_id (matching catalogue or null), name, ordered_qty (int|null), unit_kind ('packs'|'cases'), "
        "mrp_paise (int|null), purchase_cost_paise (int|null), discount_pct (number|null), "
        "discount_paise (int|null), batch_code (string|null), expiry_on (YYYY-MM-DD|null), expiry_hint (string|null)). "
        "Never infer expiry dates from typical shelf life. Use null when missing or unclear. "
        "Note: OCR may fuse table separators or misread '8' vs 'B' or drop '|' before '0%'."
    )
    catalogue_lines = "\n".join(f"- {it.id}: {it.label} (MRP {it.price} paise)" for it in cat.items[:60])
    return f"{prompt}\nCatalogue:\n{catalogue_lines}"


def extract_invoice_from_ocr_text(text: str, cat: Catalogue, *, timeout: float = 12.0,
                                  use_catalogue_prompt: bool = True) -> BillPhotoDraft:
    """Parse raw OCR text using fast Groq JSON or configured text LLM, falling back to deterministic line rules."""
    from app.config import get_settings
    from speech import llm

    settings = get_settings()
    groq_key = (os.getenv("BILL_PHOTO_GROQ_API_KEY") or settings.bill_photo_groq_api_key).strip()
    groq_model = (os.getenv("WHATSAPP_HELP_GROQ_MODEL") or settings.whatsapp_help_groq_model).strip()
    if groq_key and groq_model:
        try:
            with httpx.Client(transport=llm.transport, timeout=min(timeout, 6.0)) as client:
                r = client.post(
                    "https://api.groq.com/openai/v1/chat/completions",
                    headers={"Authorization": f"Bearer {groq_key}", "User-Agent": "Stockbridge"},
                    json={
                        "model": groq_model,
                        "temperature": 0,
                        "max_tokens": 900,
                        "response_format": {"type": "json_object"},
                        "messages": [
                            {"role": "system", "content": "Return only valid JSON matching the requested schema."},
                            {"role": "user", "content": f"{_invoice_schema_prompt(cat if use_catalogue_prompt else None)}\n\nOCR text:\n{text}"},
                        ],
                    },
                )
            r.raise_for_status()
            content = r.json()["choices"][0]["message"]["content"] or ""
            m = re.search(r"\{.*\}", content, flags=re.S)
            if m:
                parsed = json.loads(m.group(0))
                if isinstance(parsed, dict):
                    draft = draft_from_vision_json(parsed, cat, catalogue_in_prompt=use_catalogue_prompt)
                    if draft.rows:
                        return draft
        except Exception:
            pass

    if llm.available():
        try:
            parsed = llm.chat_json(
                "Return only valid JSON matching the requested schema.",
                f"{_invoice_schema_prompt(cat if use_catalogue_prompt else None)}\n\nOCR text:\n{text}",
                timeout=min(timeout, 6.0),
            )
            if isinstance(parsed, dict):
                draft = draft_from_vision_json(parsed, cat, catalogue_in_prompt=use_catalogue_prompt)
                if draft.rows:
                    return draft
        except Exception:
            pass
    return parse_invoice_text(text, cat)


def extract_invoice_with_vision(image_bytes: bytes, mime: str, cat: Catalogue, *, timeout: float = 12.0) -> BillPhotoDraft | None:
    """Extract an invoice draft in memory: try direct vision first, then Tesseract OCR + text LLM/rule fallback."""
    from app.config import get_settings
    from speech import llm

    settings = get_settings()
    bill_key = (os.getenv("BILL_PHOTO_GROQ_API_KEY") or settings.bill_photo_groq_api_key).strip()
    bill_model = (os.getenv("BILL_PHOTO_GROQ_MODEL") or settings.bill_photo_groq_model).strip()
    use_groq = bool(bill_key and bill_model)
    key, model, url = (bill_key, bill_model, "https://api.groq.com/openai/v1/chat/completions") if use_groq else llm._cfg()
    if key and model:
        b64 = base64.b64encode(image_bytes).decode("ascii")
        prompt = _invoice_schema_prompt(None if use_groq else cat)
        body = {
            "model": model,
            "temperature": 0,
            "max_tokens": 900,
            "messages": [
                {"role": "system", "content": "Return only valid JSON matching the requested schema."},
                {
                    "role": "user",
                    "content": [
                        {"type": "text", "text": prompt},
                        {"type": "image_url", "image_url": {"url": f"data:{mime};base64,{b64}"}},
                    ],
                },
            ],
        }
        try:
            vision_timeout = min(timeout, 8.0)
            if use_groq:
                body["response_format"] = {"type": "json_object"}
                with httpx.Client(transport=llm.transport, timeout=vision_timeout) as client:
                    r = client.post(url, json=body, headers={"Authorization": f"Bearer {key}", "User-Agent": "Stockbridge"})
            else:
                r = llm._post(url, key, body, vision_timeout)
            r.raise_for_status()
            content = r.json()["choices"][0]["message"]["content"] or ""
            m = re.search(r"\{.*\}", content, flags=re.S)
            if m:
                parsed = json.loads(m.group(0))
                if isinstance(parsed, dict):
                    draft = draft_from_vision_json(parsed, cat, catalogue_in_prompt=not use_groq)
                    if draft.rows:
                        return draft
        except Exception:
            pass

    ocr_text = ocr_image_bytes(image_bytes, timeout=10.0)
    if not ocr_text:
        return None
    draft = extract_invoice_from_ocr_text(ocr_text, cat, timeout=timeout, use_catalogue_prompt=not use_groq)
    return draft if (draft.rows or draft.invoice_ref) else None
