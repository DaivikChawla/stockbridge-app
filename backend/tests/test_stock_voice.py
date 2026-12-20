"""p78: voice-note parsing for shop stock intake. Pure parser tests (Hindi, English, mixed) plus API guards."""
from __future__ import annotations

import uuid
from datetime import date
from types import SimpleNamespace

import pytest
from sqlalchemy import update
from sqlmodel import select

from app.config import get_settings
from app.db import sessionmaker
from app.models.base import utcnow
from app.models.tables import Consent, CounterLine, Lot, Sale, StockReceipt
from capture.catalogue import from_rows
from capture.stock_voice import parse_stock_voice
from tests.demo_ids import ADMIN, DHILLON, SHARMA, SHARMA_OWNER


def _cat():
    rows = [
        SimpleNamespace(id="lays_10", name="Lay's", pack="₹10 pack", mrp_paise=1000,
                        aliases=["lays", "lay's", "chips"], local_names={"hi": ["लेज़"]}, active=True),
        SimpleNamespace(id="goodday_10", name="Good Day", pack="₹10 pack", mrp_paise=1000,
                        aliases=["good day", "goodday"], local_names={"hi": ["गुड डे"]}, active=True),
        SimpleNamespace(id="goodday_20", name="Good Day", pack="₹20 pack", mrp_paise=2000,
                        aliases=["good day", "goodday", "good day 20"], local_names={"hi": ["गुड डे बड़ा"]}, active=True),
        SimpleNamespace(id="maggi_14", name="Maggi", pack="70 g", mrp_paise=1400,
                        aliases=["maggi", "maggi small"], local_names={"hi": ["मैगी"]}, active=True),
        SimpleNamespace(id="tata_salt_1kg", name="Tata Salt", pack="1 kg", mrp_paise=2800,
                        aliases=["tata salt", "namak"], local_names={"hi": ["टाटा नमक", "नमक"]}, active=True),
    ]
    return from_rows(rows)


CAT = _cat()


def test_english_full_inventory_phrase_extracts_all_fields():
    rows = parse_stock_voice("12 packs Lays MRP 10 cost 8.50 batch B24 expiry 2027-03-15", CAT)
    assert len(rows) == 1
    r = rows[0]
    assert r.item_id == "lays_10"
    assert r.qty == 12 and r.unit_kind == "packs"
    assert r.mrp_paise == 1000 and r.purchase_cost_paise == 850
    assert r.batch_code == "B24" and r.expiry_on == date(2027, 3, 15)
    assert r.missing_fields == [] and r.uncertain_fields == []


def test_hindi_devanagari_phrase_and_mixed_multi_item_note():
    text = "दो दर्जन मैगी, बैच M12, एमआरपी 14, खरीद 11.20, एक्सपायरी 15/05/2027 और 10 टाटा नमक"
    rows = parse_stock_voice(text, CAT)
    assert len(rows) == 2
    maggi, salt = rows
    assert maggi.item_id == "maggi_14"
    assert maggi.qty == 24
    assert maggi.batch_code == "M12"
    assert maggi.mrp_paise == 1400
    assert maggi.purchase_cost_paise == 1120
    assert maggi.expiry_on == date(2027, 5, 15)
    assert maggi.missing_fields == []
    # Salt has no MRP, cost, batch, or expiry — never inferred from shelf life.
    assert salt.item_id == "tata_salt_1kg" and salt.qty == 10
    assert salt.expiry_on is None
    assert {"mrp_paise", "purchase_cost_paise", "batch_code", "expiry_on"}.issubset(set(salt.missing_fields))


@pytest.mark.parametrize(("phrase", "qty"), [
    ("five dozen Lays", 60), ("paanch darjan Lays", 60), ("छह दर्जन Lays", 72),
    ("पाँच दर्जन Lays", 60), ("1.5 dozen Lays", 18), ("2.5 dozen Lays", 30),
    (".5 dozen Lays", 6), ("1.2 dozen Lays", None), ("-1 dozen Lays", None),
    ("dozen Lays", 12), ("8333 dozen Lays", 99_996), ("10000 dozen Lays", None),
])
def test_dozen_multiplier_uses_the_existing_number_vocabulary(phrase, qty):
    row, = parse_stock_voice(phrase, CAT)
    assert row.item_id == "lays_10" and row.unit_kind == "packs" and row.qty == qty
    assert ("qty" in row.missing_fields) == (qty is None)


def test_cases_ask_for_units_per_case_unless_spoken():
    missing = parse_stock_voice("2 cases Lays mrp 10 cost 8 batch C1 expiry 2027-04-01", CAT)
    assert len(missing) == 1
    r = missing[0]
    assert r.unit_kind == "cases" and r.cases == 2 and r.units_per_case is None and r.qty is None
    assert "units_per_case" in r.missing_fields and "qty" in r.missing_fields

    complete = parse_stock_voice("2 cases of 24 Lays mrp 10 cost 8 batch C2 expiry 2027-04-01", CAT)
    assert complete[0].cases == 2 and complete[0].units_per_case == 24 and complete[0].qty == 48
    assert complete[0].missing_fields == []

    hinglish = parse_stock_voice("3 peti 12 piece maggi mrp 14 rate 11 batch P9 exp 2027-06-10", CAT)
    assert hinglish[0].cases == 3 and hinglish[0].units_per_case == 12 and hinglish[0].qty == 36
    assert hinglish[0].mrp_paise == 1400 and hinglish[0].purchase_cost_paise == 1100


def test_ambiguous_pack_stays_unselected_and_flags_candidates():
    rows = parse_stock_voice("6 good day batch G1 expiry 2027-03-20", CAT)
    assert len(rows) == 1
    assert rows[0].item_id is None
    assert rows[0].candidates == ["goodday_10", "goodday_20"]
    assert "item_id" in rows[0].missing_fields and "item_id" in rows[0].uncertain_fields


def test_partial_or_invalid_expiry_never_infers_a_date():
    partial = parse_stock_voice("10 Lays mrp 10 cost 8 batch B1 expiry March 2027", CAT)
    assert partial[0].expiry_on is None
    assert partial[0].expiry_hint == "2027-03"
    assert "expiry_on" in partial[0].missing_fields and "expiry_on" in partial[0].uncertain_fields

    invalid = parse_stock_voice("10 Lays mrp 10 cost 8 batch B1 expiry 31/02/2027", CAT)
    assert invalid[0].expiry_on is None
    assert "expiry_on" in invalid[0].missing_fields and "expiry_on" in invalid[0].uncertain_fields


def test_mismatched_mrp_is_flagged_uncertain():
    rows = parse_stock_voice("10 Lays mrp 20 cost 8 batch B1 expiry 2027-05-01", CAT)
    assert rows[0].mrp_paise == 2000
    assert "mrp_paise" in rows[0].uncertain_fields


def test_empty_and_noise_produce_no_rows():
    assert parse_stock_voice("", CAT) == []
    assert parse_stock_voice("   ,  |  ", CAT) == []
    assert parse_stock_voice("hello thank you", CAT) == []


def test_multi_item_mixed_hindi_english_split():
    rows = parse_stock_voice("10 lays cost 8 aur 5 maggi batch M2 exp 01/08/2027", CAT)
    assert len(rows) == 2
    assert rows[0].item_id == "lays_10" and rows[0].qty == 10 and rows[0].purchase_cost_paise == 800
    assert rows[1].item_id == "maggi_14" and rows[1].qty == 5 and rows[1].expiry_on == date(2027, 8, 1)


def test_natural_spoken_dates_informal_cost_spaced_batch_and_mrp_disambiguation():
    r1, = parse_stock_voice("12 lays MRP 10 at 8 rs batch B 12 expiry 30th June 2027", CAT)
    assert r1.item_id == "lays_10" and r1.qty == 12
    assert r1.mrp_paise == 1000 and r1.purchase_cost_paise == 800
    assert r1.batch_code == "B12" and r1.expiry_on == date(2027, 6, 30)
    assert r1.missing_fields == []

    r2, = parse_stock_voice("10 maggi mrp 14 bought for 11 badge M 09 exp June 30, 2027", CAT)
    assert r2.item_id == "maggi_14" and r2.purchase_cost_paise == 1100
    assert r2.batch_code == "M09" and r2.expiry_on == date(2027, 6, 30)

    r3, = parse_stock_voice("5 lays mrp 10 for 8 batch L7 expiry 30 6 2027", CAT)
    assert r3.purchase_cost_paise == 800 and r3.batch_code == "L7" and r3.expiry_on == date(2027, 6, 30)

    # MRP disambiguates Good Day 10 vs Good Day 20 automatically.
    r4, = parse_stock_voice("6 good day mrp 20 bought at 16 batch G2 exp 21dec-2027", CAT)
    assert r4.item_id == "goodday_20" and r4.purchase_cost_paise == 1600 and r4.expiry_on == date(2027, 12, 21)

    # Month-only spoken date still stays blocked.
    r5, = parse_stock_voice("6 lays mrp 10 at 8 rs batch B1 expiry June 2027", CAT)
    assert r5.expiry_on is None and r5.expiry_hint == "2027-06" and "expiry_on" in r5.missing_fields


def test_voice_llm_enrichment_fills_missing_fields_without_inventing_expiry(monkeypatch):
    import json

    import httpx

    from app.api.stock_intake_voice import _extract_voice_with_llm, _merge_voice_rows
    from speech import llm

    monkeypatch.setenv("BILL_PHOTO_GROQ_API_KEY", "voice-test-key")
    monkeypatch.setenv("WHATSAPP_HELP_GROQ_MODEL", "test-model")
    fake = {"choices": [{"message": {"content": json.dumps({"items": [{
        "name": "Maggi",
        "qty": 12,
        "mrp_rs": 14,
        "cost_rs": 11.5,
        "batch": "M 44",
        "expiry_on": "2027-08-15",
        "expiry_hint": None,
    }]})}}]}
    monkeypatch.setattr(llm, "transport", httpx.MockTransport(lambda _req: httpx.Response(200, json=fake)))
    base = parse_stock_voice("12 maggi mrp 14", CAT)
    enriched = _extract_voice_with_llm("12 maggi mrp 14 kharid gyarah pachaas batch M44", CAT)
    merged = _merge_voice_rows(base, enriched, CAT)
    assert len(merged) == 1
    assert merged[0].item_id == "maggi_14" and merged[0].qty == 12
    assert merged[0].purchase_cost_paise == 1150 and merged[0].batch_code == "M44"
    assert merged[0].expiry_on == date(2027, 8, 15)


@pytest.mark.db
async def test_voice_intake_flags_consent_scope_and_writes_no_stock(client, login, seeded, monkeypatch):
    path = f"/v1/shops/{SHARMA}/stock-intake/voice"
    parse_path = f"{path}/parse"
    owner = await login(SHARMA_OWNER)

    # Off by default even if manual intake is on.
    monkeypatch.setattr(get_settings(), "manual_stock_intake_enabled", True)
    monkeypatch.setattr(get_settings(), "voice_stock_intake_enabled", False)
    assert (await client.get(path, headers=owner)).status_code == 404
    assert (await client.post(parse_path, headers=owner, json={"text": "10 lays"})).status_code == 404
    # Manual intake endpoint still works when voice is disabled.
    assert (await client.get(f"/v1/shops/{SHARMA}/stock-intake", headers=owner)).status_code == 204

    # Both flags on: still enforces owner scope and cross-shop isolation.
    monkeypatch.setattr(get_settings(), "voice_stock_intake_enabled", True)
    assert (await client.get(path, headers=owner)).status_code == 204
    assert (await client.post(f"/v1/shops/{DHILLON}/stock-intake/voice/parse", headers=owner,
                              json={"text": "10 lays"})).status_code == 404
    assert (await client.post(parse_path, headers=await login(ADMIN), json={"text": "10 lays"})).status_code == 403

    # Empty / oversized invalid payload rejected.
    assert (await client.post(parse_path, headers=owner, json={"text": ""})).status_code == 422

    # Requires live microphone consent.
    async with sessionmaker()() as s:
        await s.execute(update(Consent).where(Consent.shop_id == SHARMA, Consent.kind == "microphone",
                                             Consent.revoked_at.is_(None)).values(revoked_at=utcnow()))
        await s.commit()
        before_lots = len((await s.exec(select(Lot))).all())
        before_receipts = len((await s.exec(select(StockReceipt))).all())
        before_lines = len((await s.exec(select(CounterLine))).all())
        before_sales = len((await s.exec(select(Sale))).all())

    body = {"text": "12 lays mrp 10 cost 8 batch B9 expiry 2027-03-01", "locale": "en"}
    r = await client.post(parse_path, headers=owner, json=body)
    assert r.status_code == 403 and r.json()["code"] == "consent_missing"
    granted = await client.post(f"/v1/shops/{SHARMA}/consents", headers=owner,
                                json={"kind": "microphone", "text_version": "mic-v1", "locale": "en"})
    assert granted.status_code == 201
    r = await client.post(parse_path, headers=owner, json=body)
    assert r.status_code == 200, r.text
    row = r.json()["rows"][0]
    assert row["item_id"] == "lays_10" and row["qty"] == 12 and row["purchase_cost_paise"] == 800

    # Parsing alone must write NO stock, NO receipts, NO counter lines, and NO sales.
    async with sessionmaker()() as s:
        assert len((await s.exec(select(Lot))).all()) == before_lots
        assert len((await s.exec(select(StockReceipt))).all()) == before_receipts
        assert len((await s.exec(select(CounterLine))).all()) == before_lines
        assert len((await s.exec(select(Sale))).all()) == before_sales

    # Confirming through #137 endpoint writes once and survives idempotent retry.
    idem = str(uuid.uuid4())
    body = {"item_id": row["item_id"], "batch_code": row["batch_code"], "expiry_on": row["expiry_on"],
            "qty": row["qty"], "mrp_paise": row["mrp_paise"], "purchase_cost_paise": row["purchase_cost_paise"]}
    first = await client.post(f"/v1/shops/{SHARMA}/stock-intake",
                              headers={**owner, "Idempotency-Key": idem}, json=body)
    retry = await client.post(f"/v1/shops/{SHARMA}/stock-intake",
                              headers={**owner, "Idempotency-Key": idem}, json=body)
    assert first.status_code == retry.status_code == 201 and first.json() == retry.json()
