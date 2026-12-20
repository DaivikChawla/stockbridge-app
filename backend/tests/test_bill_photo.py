"""p79: purchase bill photo stock intake. Pure parser, synthetic invoice fixture, vision fallback, and API tests."""
from __future__ import annotations

import base64
import json
import uuid
from datetime import date
from pathlib import Path
from threading import get_ident
from types import SimpleNamespace
from unittest.mock import AsyncMock

import httpx
import pytest
from sqlmodel import select

from app.config import get_settings
from app.db import sessionmaker
from app.models.tables import Lot, StockReceipt
from capture.bill_photo import (
    MAX_IMAGE_BYTES,
    compute_net_cost,
    decode_image_base64,
    detect_image_type,
    draft_from_vision_json,
    extract_invoice_with_vision,
    invoice_ref_hash,
    normalize_invoice_ref,
    parse_invoice_text,
    parse_pack_date_text,
)
from capture.catalogue import from_rows
from speech import llm
from tests.demo_ids import ADMIN, DHILLON, SHARMA, SHARMA_OWNER

FIXTURE_PNG = Path(__file__).parent / "fixtures" / "synthetic_invoice.png"


def _cat():
    return from_rows([
        SimpleNamespace(id="lays_10", name="Lay's", pack="₹10 pack", mrp_paise=1000,
                        aliases=["lays", "lay's"], local_names={"hi": ["लेज़"]}, active=True),
        SimpleNamespace(id="maggi_14", name="Maggi", pack="70 g", mrp_paise=1400,
                        aliases=["maggi"], local_names={"hi": ["मैगी"]}, active=True),
        SimpleNamespace(id="goodday_10", name="Good Day", pack="₹10 pack", mrp_paise=1000,
                        aliases=["good day", "goodday"], local_names={"hi": ["गुड डे"]}, active=True),
        SimpleNamespace(id="goodday_20", name="Good Day", pack="₹20 pack", mrp_paise=2000,
                        aliases=["good day", "goodday"], local_names={"hi": ["गुड डे बड़ा"]}, active=True),
    ])


CAT = _cat()


SYNTHETIC_INVOICE_TEXT = """SYNTHETIC TEST INVOICE
Supplier: Sample Wholesale Co.
Invoice No: INV-SYN-2026-0042
Date: 19/12/2026
Item | Qty | MRP | Rate | Disc | Batch | Expiry
Lays | Qty 24 packs | MRP 10 | Rate 8.00 | 5% | Batch B24 | Exp 2027-03-15
Maggi | Qty 12 packs | MRP 14 | Rate 12.00 | Disc Rs 1 | Batch M09 | Exp 04/2027
Good Day | Qty 10 cases | MRP 20 | Rate 16.00
"""


def test_parse_invoice_keeps_headers_discounts_ordered_qty_and_expiry_rules():
    draft = parse_invoice_text(SYNTHETIC_INVOICE_TEXT, CAT)
    assert draft.invoice_ref == "INV-SYN-2026-0042"
    assert draft.invoice_date == date(2026, 12, 19)
    assert draft.supplier_name == "Sample Wholesale Co."
    assert len(draft.rows) == 3

    lays, maggi, goodday = draft.rows
    assert lays.item_id == "lays_10"
    assert lays.ordered_qty == 24 and lays.unit_kind == "packs"
    assert "received_qty" in lays.missing_fields and "received_qty" in lays.uncertain_fields
    assert lays.mrp_paise == 1000 and lays.purchase_cost_paise == 800
    assert lays.discount_pct == 5.0 and lays.net_cost_paise == 760
    assert lays.batch_code == "B24" and lays.expiry_on == date(2027, 3, 15)

    # Partial MM/YYYY expiry never invents a day.
    assert maggi.item_id == "maggi_14"
    assert maggi.discount_paise == 100 and maggi.net_cost_paise == 1100
    assert maggi.expiry_on is None and maggi.expiry_hint == "2027-04"
    assert "expiry_on" in maggi.missing_fields and "expiry_on" in maggi.uncertain_fields

    # Ambiguous pack and missing batch/expiry stay blocked.
    assert goodday.item_id is None and goodday.candidates == ["goodday_10", "goodday_20"]
    assert goodday.unit_kind == "cases" and goodday.ordered_qty == 10
    assert {"item_id", "batch_code", "expiry_on", "received_qty"}.issubset(set(goodday.missing_fields))


def test_compute_net_cost_handles_pct_and_flat_discounts():
    assert compute_net_cost(1000, 10.0, None) == 900
    assert compute_net_cost(1000, None, 150) == 850
    assert compute_net_cost(1000, 10.0, 100) == 800
    assert compute_net_cost(100, None, 500) == 0
    assert compute_net_cost(None, 5.0, None) is None


def test_pack_date_text_extracts_batch_and_exact_or_partial_expiry():
    full = parse_pack_date_text("B.No: K-42  EXP: 18/07/2027")
    assert full.batch_code == "K-42" and full.expiry_on == date(2027, 7, 18) and full.expiry_hint is None

    partial = parse_pack_date_text("LOT P7  BEST BEFORE 09/2027")
    assert partial.batch_code == "P7" and partial.expiry_on is None and partial.expiry_hint == "2027-09"


def test_image_validation_uses_synthetic_png_and_rejects_bad_or_oversized():
    raw = FIXTURE_PNG.read_bytes()
    assert detect_image_type(raw) == "image/png"
    decoded = decode_image_base64(base64.b64encode(raw).decode())
    assert decoded is not None and decoded[1] == "image/png"
    assert decode_image_base64(base64.b64encode(b"not an image at all").decode()) is None
    oversized = b"\x89PNG\r\n\x1a\n" + b"\x00" * MAX_IMAGE_BYTES
    assert decode_image_base64(base64.b64encode(oversized).decode()) is None


def test_duplicate_invoice_hash_is_normalized_and_per_shop():
    shop_a, shop_b = uuid.uuid4(), uuid.uuid4()
    assert normalize_invoice_ref(" inv-syn 2026/0042 ") == "INVSYN20260042"
    assert invoice_ref_hash(shop_a, "INV-SYN-2026-0042") == invoice_ref_hash(shop_a, "inv syn 2026/0042")
    assert invoice_ref_hash(shop_a, "INV-SYN-2026-0042") != invoice_ref_hash(shop_b, "INV-SYN-2026-0042")


def test_vision_json_filters_unknown_items_and_extracts_valid_draft(monkeypatch):
    parsed = draft_from_vision_json({
        "invoice_ref": "INV-SYN-99",
        "invoice_date": "2026-12-19",
        "supplier_name": "Sample Wholesale",
        "items": [
            {"item_id": "lays_10", "ordered_qty": 24, "mrp_paise": 1000, "purchase_cost_paise": 800,
             "discount_pct": 5, "batch_code": "B1", "expiry_on": "2027-06-01"},
            {"item_id": "invented_fake", "name": "Unknown Mystery Item", "ordered_qty": 5},
        ],
    }, CAT)
    assert parsed.invoice_ref == "INV-SYN-99"
    assert parsed.rows[0].item_id == "lays_10" and parsed.rows[0].net_cost_paise == 760
    assert parsed.rows[1].item_id is None and "item_id" in parsed.rows[1].missing_fields

    # Mocked vision call succeeds cleanly, and returns None safely when neither key nor OCR is available.
    from capture import bill_photo as bill_mod

    monkeypatch.setattr(get_settings(), "nvidia_api_key", "")
    monkeypatch.setattr(bill_mod, "ocr_image_bytes", lambda *_a, **_kw: "")
    assert extract_invoice_with_vision(FIXTURE_PNG.read_bytes(), "image/png", CAT) is None

    monkeypatch.setattr(get_settings(), "nvidia_api_key", "test-key")
    fake_payload = {"choices": [{"message": {"content": json.dumps({
        "invoice_ref": "INV-SYN-77",
        "items": [{"item_id": "lays_10", "ordered_qty": 12, "mrp_paise": 1000, "purchase_cost_paise": 800}],
    })}}]}
    old_transport = llm.transport
    llm.transport = httpx.MockTransport(lambda req: httpx.Response(200, json=fake_payload))
    try:
        got = extract_invoice_with_vision(FIXTURE_PNG.read_bytes(), "image/png", CAT)
        assert got is not None and got.invoice_ref == "INV-SYN-77" and got.rows[0].item_id == "lays_10"
        llm.transport = httpx.MockTransport(lambda req: httpx.Response(500, text="boom"))
        assert extract_invoice_with_vision(FIXTURE_PNG.read_bytes(), "image/png", CAT) is None
    finally:
        llm.transport = old_transport


async def test_shop_bill_photo_extraction_runs_off_the_event_loop(monkeypatch):
    from app.api import stock_intake_bill_photo as api

    event_loop_thread = get_ident()

    def extract_without_draft(*_args):
        assert get_ident() != event_loop_thread

    monkeypatch.setattr(api, "bill_photo_shop", AsyncMock())
    monkeypatch.setattr(api, "load_catalogue", AsyncMock(return_value=CAT))
    monkeypatch.setattr(api, "extract_invoice_with_vision", extract_without_draft)
    body = api.BillPhotoImageIn(image_base64=base64.b64encode(FIXTURE_PNG.read_bytes()).decode())
    principal = SimpleNamespace(session=SimpleNamespace(commit=AsyncMock()), distributor_id=None, id="owner")
    result = await api.extract_bill_photo_image(SHARMA, body, principal)
    assert result.ocr_status == "unavailable"


@pytest.mark.db
async def test_bill_photo_api_guards_fallback_zero_writes_and_duplicate_detection(client, login, seeded, monkeypatch):
    base = f"/v1/shops/{SHARMA}/stock-intake/bill-photo"
    owner = await login(SHARMA_OWNER)

    monkeypatch.setattr(get_settings(), "manual_stock_intake_enabled", True)
    monkeypatch.setattr(get_settings(), "bill_photo_stock_intake_enabled", False)
    assert (await client.get(base, headers=owner)).status_code == 404
    assert (await client.post(f"{base}/parse", headers=owner, json={"text": SYNTHETIC_INVOICE_TEXT})).status_code == 404
    # Manual intake still works when bill photo is disabled.
    assert (await client.get(f"/v1/shops/{SHARMA}/stock-intake", headers=owner)).status_code == 204

    monkeypatch.setattr(get_settings(), "bill_photo_stock_intake_enabled", True)
    assert (await client.get(base, headers=owner)).status_code == 204
    assert (await client.post(f"/v1/shops/{DHILLON}/stock-intake/bill-photo/parse", headers=owner,
                              json={"text": SYNTHETIC_INVOICE_TEXT})).status_code == 404
    assert (await client.post(f"{base}/parse", headers=await login(ADMIN),
                              json={"text": SYNTHETIC_INVOICE_TEXT})).status_code == 403

    # Invalid image rejected cleanly.
    bad_img = base64.b64encode(b"not-an-image-bytes").decode()
    assert (await client.post(f"{base}/image", headers=owner, json={"image_base64": bad_img})).status_code == 422

    # Without a vision key or OCR binary, valid synthetic PNG returns ocr_status="unavailable" instead of crashing.
    from capture import bill_photo as bill_mod

    monkeypatch.setattr(get_settings(), "nvidia_api_key", "")
    monkeypatch.setattr(bill_mod, "ocr_image_bytes", lambda *_a, **_kw: "")
    syn_b64 = base64.b64encode(FIXTURE_PNG.read_bytes()).decode()
    img_res = await client.post(f"{base}/image", headers=owner, json={"image_base64": syn_b64})
    assert img_res.status_code == 200 and img_res.json()["ocr_status"] == "unavailable"

    async with sessionmaker()() as s:
        before_lots = len((await s.exec(select(Lot))).all())
        before_receipts = len((await s.exec(select(StockReceipt))).all())

    parsed = await client.post(f"{base}/parse", headers=owner, json={"text": SYNTHETIC_INVOICE_TEXT})
    assert parsed.status_code == 200 and parsed.json()["duplicate_invoice"] is False
    async with sessionmaker()() as s:
        assert len((await s.exec(select(Lot))).all()) == before_lots
        assert len((await s.exec(select(StockReceipt))).all()) == before_receipts

    # Recording the confirmed invoice flags a future upload of the same invoice ref as a duplicate.
    rec_key = str(uuid.uuid4())
    rec = await client.post(f"{base}/record-invoice", headers={**owner, "Idempotency-Key": rec_key},
                            json={"invoice_ref": "INV-SYN-2026-0042", "receipt_count": 1})
    assert rec.status_code == 200 and rec.json()["recorded"] is True
    again = await client.post(f"{base}/parse", headers=owner, json={"text": SYNTHETIC_INVOICE_TEXT})
    assert again.status_code == 200 and again.json()["duplicate_invoice"] is True


def test_vision_outage_falls_back_to_in_memory_ocr(monkeypatch):
    from capture import bill_photo as B
    from speech import llm

    monkeypatch.setattr(llm, "_cfg", lambda: ("", "", ""))
    monkeypatch.setattr(
        B,
        "ocr_image_bytes",
        lambda _bytes, timeout=10.0: (
            "Invoice No: INV-OCR-7\n"
            "Lays | Qty 24 | MRP 10 | Rate 8 | Disc 5% | Batch B24 | Exp 2027-03-15\n"
        ),
    )
    draft = B.extract_invoice_with_vision(b"fake-png-bytes", "image/png", CAT)
    assert draft is not None
    assert draft.invoice_ref == "INV-OCR-7"
    assert len(draft.rows) == 1
    assert draft.rows[0].ordered_qty == 24
    assert draft.rows[0].batch_code == "B24"
    assert draft.rows[0].expiry_on == date(2027, 3, 15)


def test_optional_vision_transcribes_without_catalogue_then_matches_printed_mrp(monkeypatch):
    monkeypatch.setenv("BILL_PHOTO_GROQ_API_KEY", "invoice-test-key")
    monkeypatch.setenv("BILL_PHOTO_GROQ_MODEL", "test-vision")

    def vision(request):
        assert request.url.host == "api.groq.com"
        assert request.headers["Authorization"] == "Bearer invoice-test-key"
        body = json.loads(request.content)
        assert body["response_format"] == {"type": "json_object"}
        prompt = body["messages"][1]["content"][0]["text"]
        assert "goodday_20" not in prompt and "Catalogue:" not in prompt
        return httpx.Response(200, json={"choices": [{"message": {"content": json.dumps({"items": [
            {"name": "Good Day", "item_id": "lays_10", "labeled_fields": "Qty 10 | MRP 20"},
            {"name": "Maggi", "labeled_fields": "12 Qty | MRP 10 | Exp 04/2027", "expiry_on": "2027-04-01"},
            {"name": "Lay's", "labeled_fields": "10 Rs | 24 Qty", "purchase_cost_paise": 2400, "ordered_qty": 10},
        ]})}}]})

    monkeypatch.setattr(llm, "transport", httpx.MockTransport(vision))
    draft = extract_invoice_with_vision(FIXTURE_PNG.read_bytes(), "image/png", CAT)
    assert draft is not None
    goodday, maggi, lays = draft.rows
    assert goodday.item_id == "goodday_20" and goodday.ordered_qty == 10
    assert maggi.mrp_paise == 1000 and "mrp_paise" in maggi.uncertain_fields
    assert maggi.expiry_hint == "2027-04" and maggi.expiry_on is None
    assert lays.item_id == "lays_10" and lays.ordered_qty == 24
    assert lays.mrp_paise is None and lays.purchase_cost_paise is None


def test_optional_vision_failure_keeps_ocr_draft(monkeypatch):
    from capture import bill_photo

    monkeypatch.setenv("BILL_PHOTO_GROQ_API_KEY", "invoice-test-key")
    monkeypatch.setenv("BILL_PHOTO_GROQ_MODEL", "test-vision")
    monkeypatch.setattr(llm, "transport", httpx.MockTransport(lambda _request: httpx.Response(503)))
    monkeypatch.setattr(llm, "available", lambda: False)
    monkeypatch.setattr(bill_photo, "ocr_image_bytes", lambda _data, *, timeout: SYNTHETIC_INVOICE_TEXT)
    draft = extract_invoice_with_vision(FIXTURE_PNG.read_bytes(), "image/png", CAT)
    assert draft is not None and len(draft.rows) == 3
    assert draft.rows[0].batch_code == "B24"


def test_bill_photo_parses_compact_dates_standalone_units_and_ocr_groq_fallback(monkeypatch):
    from capture import bill_photo

    text = (
        "Invoice No: INV-2026-900\n"
        "Lays 24 pcs MRP 10 Rate 8.50 Batch B9 Exp 21dec-2027\n"
        "Maggi 2 cases MRP 14 Rate 11 Batch M3 Exp Jun 30, 2027\n"
    )
    draft = parse_invoice_text(text, CAT)
    assert len(draft.rows) == 2
    assert draft.rows[0].ordered_qty == 24 and draft.rows[0].unit_kind == "packs"
    assert draft.rows[0].expiry_on == date(2027, 12, 21)
    assert draft.rows[1].ordered_qty == 2 and draft.rows[1].unit_kind == "cases"
    assert draft.rows[1].expiry_on == date(2027, 6, 30)

    monkeypatch.setenv("BILL_PHOTO_GROQ_API_KEY", "ocr-json-key")
    monkeypatch.setenv("WHATSAPP_HELP_GROQ_MODEL", "test-text-model")
    fake = {"choices": [{"message": {"content": json.dumps({
        "invoice_ref": "INV-GROQ-1",
        "items": [{"name": "Lays", "ordered_qty": 12, "mrp_paise": 1000, "purchase_cost_paise": 800,
                   "batch_code": "G1", "expiry_on": "2027-07-15"}],
    })}}]}
    monkeypatch.setattr(llm, "transport", httpx.MockTransport(lambda _req: httpx.Response(200, json=fake)))
    ocr_draft = bill_photo.extract_invoice_from_ocr_text("messy ocr text lays 12 10 8 G1 15/07/27", CAT)
    assert ocr_draft is not None and ocr_draft.invoice_ref == "INV-GROQ-1"
    assert ocr_draft.rows[0].item_id == "lays_10" and ocr_draft.rows[0].batch_code == "G1"
