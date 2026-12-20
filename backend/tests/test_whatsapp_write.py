"""Tests for autonomous WhatsApp stock writes, history API, and helpbot stock-regex fix (p90)."""
from __future__ import annotations

import json
import uuid

import httpx
import pytest

from app.api import whatsapp_write
from app.api.whatsapp_help import is_stock_lookup
from app.api.whatsapp_write import (
    _CANCEL_RE,
    _CONFIRM_RE,
    _collect_missing,
    _parse_expiry_date,
    _parse_rupees_paise,
    _row_missing,
)
from app.config import get_settings
from app.models.tables import WhatsappActivity
from tests.demo_ids import BANSAL, BANSAL_OWNER, SHARMA, SHARMA_OWNER

TOKEN = "w" * 24
BRIDGE_HEADERS = {"Authorization": f"Bearer {TOKEN}"}


def test_helpbot_stock_lookup_regex_avoids_how_to_questions():
    # Direct lookups still hit DB query
    assert is_stock_lookup("stock Maggi") is True
    assert is_stock_lookup("check stock Parle-G") is True
    assert is_stock_lookup("Maggi kitna bacha?") is True
    assert is_stock_lookup("inventory Lays") is True
    # General how-to questions stay on Groq help
    assert is_stock_lookup("How do I add stock?") is False
    assert is_stock_lookup("How to check stock in app") is False
    assert is_stock_lookup("stock kaise add karu?") is False
    assert is_stock_lookup("Where is my inventory?") is False
    assert is_stock_lookup("bill photo kaise bheju?") is False


def test_row_missing_blocks_incomplete_rows():
    row = {"item_id": "maggi-70g", "qty": 10, "mrp_paise": 1400, "purchase_cost_paise": 1100, "batch_code": "B1"}
    assert _row_missing(row) == ["expiry"]
    assert _collect_missing([row]) == ["row 1: expiry"]
    row["expiry_on"] = "2027-06-30"
    assert _row_missing(row) == []


def test_bool_values_are_rejected_as_numbers():
    row = {
        "item_id": "maggi-70g",
        "qty": True,
        "mrp_paise": False,
        "purchase_cost_paise": True,
        "batch_code": "B1",
        "expiry_on": "2027-06-30",
    }
    assert _row_missing(row) == ["qty", "mrp", "cost"]
    from capture.catalogue import Catalogue, CItem

    cat = Catalogue([CItem(id="maggi-70g", label="Maggi 70g", price=1400, aliases=("maggi",))])
    rows = whatsapp_write._build_rows_from_ai_items(
        [{"name": "Maggi", "qty": True, "mrp_rs": False, "cost_rs": True, "batch": "B1", "exp": "2027-06-30"}],
        cat,
    )
    assert rows[0]["qty"] is None
    assert rows[0]["mrp_paise"] is None
    assert rows[0]["purchase_cost_paise"] is None


def test_bill_draft_to_rows_preserves_zero_net_cost():
    from capture.bill_photo import BillPhotoDraft, BillPhotoRow
    from capture.catalogue import Catalogue, CItem

    cat = Catalogue([CItem(id="maggi-70g", label="Maggi 70g", price=1400, aliases=("maggi",))])
    draft = BillPhotoDraft(rows=[BillPhotoRow(
        line_label="Maggi 70g",
        item_id="maggi-70g",
        unit_kind="packs",
        ordered_qty=10,
        mrp_paise=1400,
        purchase_cost_paise=1100,
        net_cost_paise=0,
        batch_code="B1",
    )])
    rows = whatsapp_write.bill_draft_to_rows(draft, cat)
    assert rows[0]["purchase_cost_paise"] == 0


def test_chatter_fallback_and_explicit_confirm_code_prompt():
    assert whatsapp_write._looks_like_stock_entry("10 Maggi MRP 14") is True
    assert whatsapp_write._looks_like_stock_entry("Parle-G 5 packs batch B1") is True
    assert whatsapp_write._looks_like_stock_entry("thanks bhai") is False
    assert whatsapp_write._looks_like_stock_entry("good morning") is False
    draft = WhatsappActivity(
        distributor_id=uuid.uuid4(), shop_id=SHARMA, short_code="WA999ZZZ", message_id="m-code",
        source="text", status="edited", summary="Synthetic draft",
    )
    out = whatsapp_write._require_code_reply(draft)
    assert out.action == "rejected"
    assert "CONFIRM WA999ZZZ" in out.reply_text
    assert "CONFIRM WAXXXXXX" in whatsapp_write._require_code_reply(None).reply_text


def test_parse_helpers():
    assert _parse_rupees_paise("14") == 1400
    assert _parse_rupees_paise("Rs 11.50") == 1150
    assert _parse_rupees_paise("₹25") == 2500
    assert _parse_rupees_paise("bad") is None
    assert str(_parse_expiry_date("2027-06-30")) == "2027-06-30"
    assert str(_parse_expiry_date("30/06/2027")) == "2027-06-30"
    assert _parse_expiry_date("2027-06") is None
    assert str(_parse_expiry_date("30/06/27")) == "2027-06-30"
    assert str(_parse_expiry_date("30 jun 2027")) == "2027-06-30"
    assert str(_parse_expiry_date("june 30, 27")) == "2027-06-30"
    assert str(_parse_expiry_date("21dec-2027")) == "2027-12-21"
    assert str(_parse_expiry_date("21-dec-27")) == "2027-12-21"
    assert str(_parse_expiry_date("21 dec 2027")) == "2027-12-21"
    assert _parse_expiry_date("june 2027") is None
    assert _parse_expiry_date("dec 2027") is None


def test_terse_draft_reply_and_candidate_matching():
    row = {
        "item_id": None,
        "candidates": [
            {"item_id": "maggi_14", "label": "Maggi 70 g", "mrp_paise": 1400},
            {"item_id": "maggi_4", "label": "Maggi 4-pack", "mrp_paise": 5600},
        ],
        "qty": 10,
        "mrp_paise": None,
        "purchase_cost_paise": None,
        "batch_code": None,
        "expiry_on": None,
        "missing_fields": ["item", "mrp", "cost", "batch", "expiry"],
    }
    assert whatsapp_write._match_candidate_reply("1", row)["item_id"] == "maggi_14"
    assert whatsapp_write._match_candidate_reply("Maggi 70 g (MRP Rs 14)", row)["item_id"] == "maggi_14"
    assert whatsapp_write._match_candidate_reply("4-pack", row)["item_id"] == "maggi_4"

    row_after_pick = {
        **row,
        "item_id": "maggi_14",
        "mrp_paise": 1400,
        "candidates": [],
        "qty": None,
        "missing_fields": ["qty", "cost", "batch", "expiry"],
    }
    upd, wants_confirm = whatsapp_write._parse_terse_draft_reply("10, 10rs,21dec-2027", row_after_pick)
    assert upd["qty"] == 10
    assert upd["purchase_cost_paise"] == 1000
    assert upd["exp"] == "2027-12-21"
    assert "batch_code" not in upd
    assert wants_confirm is False

    # Already has qty=10 & mrp=14 -> '10, 10rs,21dec-2027' fills cost + exp cleanly without inventing batch
    row_has_qty = {**row_after_pick, "qty": 10, "missing_fields": ["cost", "batch", "expiry"]}
    upd2, wants_confirm2 = whatsapp_write._parse_terse_draft_reply("10, 10rs,21dec-2027", row_has_qty)
    assert upd2["purchase_cost_paise"] == 1000
    assert upd2["exp"] == "2027-12-21"
    assert "batch_code" not in upd2
    assert wants_confirm2 is False

    # Explicit 'skip batch confirm' sets skip_batch + wants_confirm
    row_only_batch = {**row_has_qty, "purchase_cost_paise": 1000, "expiry_on": "2027-12-21", "missing_fields": ["batch"]}
    upd3, wants_confirm3 = whatsapp_write._parse_terse_draft_reply("skip batch confirm", row_only_batch)
    assert upd3["skip_batch"] is True
    assert wants_confirm3 is True


def test_friendly_pack_matching_mrp_disambiguation_and_skip_batch():
    from app.api.whatsapp_write import _build_rows_from_ai_items, _format_draft_reply
    from app.models.tables import WhatsappActivity
    from capture.catalogue import Catalogue, CItem

    cat = Catalogue([
        CItem(id="maggi_14", label="Maggi 70 g", price=1400, aliases=("maggi",)),
        CItem(id="maggi_4", label="Maggi 4-pack", price=5600, aliases=("maggi",)),
    ])
    # Exact MRP disambiguates "Maggie" typo automatically
    matched = _build_rows_from_ai_items(
        [{"name": "Maggie", "qty": 10, "mrp_rs": 14, "cost_rs": 11, "skip_batch": True, "exp": "30 jun 2027"}],
        cat,
    )
    assert matched[0]["item_id"] == "maggi_14"
    assert matched[0]["batch_code"].startswith("WA-")
    assert matched[0]["expiry_on"] == "2027-06-30"
    assert matched[0]["missing_fields"] == []

    # Without MRP, ambiguous match lists numbered options instead of CLI syntax
    ambig = _build_rows_from_ai_items([{"name": "Maggie", "qty": 10}], cat)
    assert ambig[0]["item_id"] is None
    assert len(ambig[0]["candidates"]) == 2
    act = WhatsappActivity(
        distributor_id="00000000-0000-0000-0000-000000000001",
        shop_id="00000000-0000-0000-0000-000000000002",
        short_code="WA123456",
        message_id="m-ambig",
        source="text",
        status="awaiting_info",
        summary="Text intake: 1 item(s)",
        rows_json=ambig,
        missing_fields=["row 1: item, mrp, cost, batch, expiry"],
    )
    reply = _format_draft_reply(act)
    assert "Which pack?" in reply
    assert "1. Maggi 70 g" in reply
    assert "2. Maggi 4-pack" in reply
    assert "EDIT WA123456 <row>" not in reply


def test_confirm_and_cancel_accept_common_typos_and_hinglish():
    assert _CONFIRM_RE.fullmatch("CONFIRN") is not None
    assert _CONFIRM_RE.fullmatch("cnfrm WA123ABC").group(1) == "WA123ABC"
    assert _CONFIRM_RE.fullmatch("confirm karo") is not None
    assert _CONFIRM_RE.fullmatch("save it") is not None
    assert _CONFIRM_RE.fullmatch("add") is not None
    assert _CONFIRM_RE.fullmatch("add ready") is not None
    assert _row_missing({"receipt_id": "abc-123"}) == []
    assert _CANCEL_RE.fullmatch("cancle WA123ABC").group(1) == "WA123ABC"
    assert _CANCEL_RE.fullmatch("nahi") is not None


def test_ai_router_builds_rows_without_inventing_expiry():
    from app.api.whatsapp_write import _build_rows_from_ai_items
    from capture.catalogue import Catalogue, CItem

    cat = Catalogue([CItem(id="maggi-70g", label="Maggi 70g", price=1400, aliases=("maggi", "maggie"))])
    rows = _build_rows_from_ai_items(
        [{"name": "Maggie", "qty": 10, "mrp_rs": 20, "cost_rs": None, "batch": None, "exp": None}],
        cat,
    )
    assert len(rows) == 1
    assert rows[0]["item_id"] == "maggi-70g"
    assert rows[0]["qty"] == 10
    assert rows[0]["mrp_paise"] == 2000
    assert rows[0]["expiry_on"] is None
    assert "expiry" in rows[0]["missing_fields"]
    assert "batch" in rows[0]["missing_fields"]
    assert "cost" in rows[0]["missing_fields"]


def test_intent_provider_does_not_receive_stored_purchase_cost(monkeypatch):
    monkeypatch.setenv("BILL_PHOTO_GROQ_API_KEY", "test")
    monkeypatch.setenv("WHATSAPP_HELP_GROQ_MODEL", "test")
    draft = WhatsappActivity(
        distributor_id=uuid.uuid4(), shop_id=SHARMA, short_code="WA123ABC", message_id="test-draft",
        source="text", status="awaiting_info", summary="Synthetic draft",
        rows_json=[{"item_id": "maggi-70g", "label": "Maggi 70g", "qty": 10, "mrp_paise": 1400,
                    "purchase_cost_paise": 1234567, "missing_fields": ["expiry"]}],
    )

    def post(url, *, json: dict, **kwargs):
        system = json["messages"][0]["content"]
        assert "12345.67" not in system
        assert "1234567" not in system
        request = httpx.Request("POST", url)
        return httpx.Response(200, request=request, json={"choices": [{"message": {"content": '{"intent":"help"}'}}]})

    monkeypatch.setattr(whatsapp_write.httpx, "post", post)
    result = whatsapp_write.classify_natural_intent("Which field is missing?", draft)
    assert result == {"intent": "help"}
    context = json.loads(whatsapp_write._draft_context_json(draft))
    assert context["rows"][0]["missing"] == ["expiry"]
    assert "cost_rs" not in context["rows"][0]
    assert draft.rows_json[0]["purchase_cost_paise"] == 1234567


@pytest.mark.db
async def test_whatsapp_write_disabled_by_default(seeded, client, monkeypatch):
    monkeypatch.setattr(get_settings(), "whatsapp_write_enabled", False)
    monkeypatch.setattr(get_settings(), "whatsapp_bridge_token", TOKEN)
    resp = await client.post(
        "/v1/inbound/whatsapp/action",
        headers=BRIDGE_HEADERS,
        json={"message_id": "wa-off-1", "sender_phone": SHARMA_OWNER, "text": "HISTORY"},
    )
    assert resp.status_code == 404


@pytest.mark.db
async def test_whatsapp_write_full_lifecycle_and_history_isolation(seeded, client, login, monkeypatch):
    monkeypatch.setattr(get_settings(), "whatsapp_write_enabled", True)
    monkeypatch.setattr(get_settings(), "whatsapp_bridge_token", TOKEN)

    # 1. Unbound sender rejected
    bad = await client.post(
        "/v1/inbound/whatsapp/action",
        headers=BRIDGE_HEADERS,
        json={"message_id": "wa-unb-1", "sender_phone": "+919999999999", "text": "HISTORY"},
    )
    assert bad.status_code == 200
    assert bad.json()["action"] == "rejected"
    assert "verified shop owner" in bad.json()["reply_text"]

    # 2. Incomplete ADD creates awaiting_info draft (never infers expiry)
    draft_resp = await client.post(
        "/v1/inbound/whatsapp/action",
        headers=BRIDGE_HEADERS,
        json={
            "message_id": "wa-add-1",
            "sender_phone": SHARMA_OWNER,
            "text": "ADD 10 Maggi 70g MRP 14 cost 11 batch WA-B1",
        },
    )
    assert draft_resp.status_code == 200
    draft_body = draft_resp.json()
    assert draft_body["action"] == "draft"
    assert draft_body["status"] == "awaiting_info"
    code = draft_body["short_code"]
    assert code

    # 3. Duplicate message_id delivery is strictly idempotent
    dup_resp = await client.post(
        "/v1/inbound/whatsapp/action",
        headers=BRIDGE_HEADERS,
        json={
            "message_id": "wa-add-1",
            "sender_phone": SHARMA_OWNER,
            "text": "ADD 10 Maggi 70g MRP 14 cost 11 batch WA-B1",
        },
    )
    assert dup_resp.status_code == 200
    assert dup_resp.json()["duplicate"] is True

    # 4. CONFIRM blocked while expiry is missing
    blocked = await client.post(
        "/v1/inbound/whatsapp/action",
        headers=BRIDGE_HEADERS,
        json={"message_id": "wa-cnf-block", "sender_phone": SHARMA_OWNER, "text": f"CONFIRM {code}"},
    )
    assert blocked.status_code == 200
    assert blocked.json()["action"] == "rejected"
    assert blocked.json()["status"] == "awaiting_info"

    # 5. EDIT fills expiry -> draft becomes edited (still zero stock)
    edited = await client.post(
        "/v1/inbound/whatsapp/action",
        headers=BRIDGE_HEADERS,
        json={"message_id": "wa-edit-1", "sender_phone": SHARMA_OWNER, "text": f"EDIT {code} 1 exp 2027-06-30"},
    )
    assert edited.status_code == 200
    assert edited.json()["action"] == "edit"
    assert edited.json()["status"] == "edited"

    # 6. History API scoped to owning shop; another shop cannot see it
    sharma_hdr = await login(SHARMA_OWNER)
    bansal_hdr = await login(BANSAL_OWNER)

    hist = await client.get(f"/v1/shops/{SHARMA}/whatsapp-history", headers=sharma_hdr)
    assert hist.status_code == 200
    items = hist.json()
    assert len(items) == 1
    assert items[0]["short_code"] == code
    assert items[0]["status"] == "edited"

    cross = await client.get(f"/v1/shops/{SHARMA}/whatsapp-history", headers=bansal_hdr)
    assert cross.status_code in (403, 404)
    bansal_hist = await client.get(f"/v1/shops/{BANSAL}/whatsapp-history", headers=bansal_hdr)
    assert bansal_hist.status_code == 200
    assert bansal_hist.json() == []

    # 7. CANCEL marks cancelled with zero stock added
    cancelled = await client.post(
        "/v1/inbound/whatsapp/action",
        headers=BRIDGE_HEADERS,
        json={"message_id": "wa-can-1", "sender_phone": SHARMA_OWNER, "text": f"CANCEL {code}"},
    )
    assert cancelled.status_code == 200
    assert cancelled.json()["status"] == "cancelled"


@pytest.mark.db
async def test_multiturn_sequence_with_stale_drafts(seeded, client, login, monkeypatch):
    from datetime import timedelta

    from sqlmodel import select

    from app.db import bind_tenant, sessionmaker
    from app.models.base import utcnow
    from app.models.tables import Batch, Lot, StockReceipt
    from tests.demo_ids import DISTRIBUTOR_ID

    monkeypatch.setattr(get_settings(), "whatsapp_write_enabled", True)
    monkeypatch.setattr(get_settings(), "whatsapp_bridge_token", TOKEN)

    # Seed 3 stale pending drafts (maggi_14 and maggi_56 are already seeded, so "Maggie" is ambiguous).
    async with sessionmaker()() as s:
        bind_tenant(s, DISTRIBUTOR_ID)
        old_ts = utcnow() - timedelta(hours=2)
        for idx in range(3):
            s.add(WhatsappActivity(
                distributor_id=DISTRIBUTOR_ID,
                shop_id=SHARMA,
                short_code=f"WASTL{idx}X",
                message_id=f"stale-{idx}",
                source="text",
                status="awaiting_info",
                summary="Stale draft",
                rows_json=[{"item_id": None, "label": "Old", "qty": 1, "missing_fields": ["item"]}],
                missing_fields=["row 1: item"],
                created_at=old_ts,
                updated_at=old_ts,
            ))
        await s.commit()

    def fake_intent(text, draft):
        if "maggie 10 add" in text.lower():
            return {
                "intent": "add",
                "auto_confirm": False,
                "items": [{"name": "Maggie", "qty": 10, "mrp_rs": None, "cost_rs": None, "batch": None, "exp": None}],
            }
        return {"intent": "help", "reply": "Should not hit fallback"}

    monkeypatch.setattr(whatsapp_write, "classify_natural_intent", fake_intent)

    # 1. "Maggie 10 add" -> auto-cancels stale drafts, creates draft #4 with qty=10 & 2 Maggi candidates
    r1 = await client.post(
        "/v1/inbound/whatsapp/action",
        headers=BRIDGE_HEADERS,
        json={"message_id": "mt-1", "sender_phone": SHARMA_OWNER, "text": "Maggie 10 add"},
    )
    assert r1.status_code == 200
    b1 = r1.json()
    assert b1["action"] == "draft"
    code = b1["short_code"]
    assert "Which pack?" in b1["reply_text"]

    # 2. "1" -> updates draft #4 in-place (keeps qty=10, selects first pack)
    r2 = await client.post(
        "/v1/inbound/whatsapp/action",
        headers=BRIDGE_HEADERS,
        json={"message_id": "mt-2", "sender_phone": SHARMA_OWNER, "text": "1"},
    )
    assert r2.status_code == 200
    b2 = r2.json()
    assert b2["action"] == "edit"
    assert b2["short_code"] == code
    assert "10 packs" in b2["reply_text"]

    # 3. "10, 10rs,21dec-2027" -> updates draft #4 (cost=10, exp=2027-12-21, NO new draft!)
    r3 = await client.post(
        "/v1/inbound/whatsapp/action",
        headers=BRIDGE_HEADERS,
        json={"message_id": "mt-3", "sender_phone": SHARMA_OWNER, "text": "10, 10rs,21dec-2027"},
    )
    assert r3.status_code == 200
    b3 = r3.json()
    assert b3["action"] == "edit"
    assert b3["short_code"] == code
    assert "Cost Rs 10" in b3["reply_text"]
    assert "2027-12-21" in b3["reply_text"]

    # 4. "skip batch confirm" -> atomically creates StockReceipt and updates Lot!
    r4 = await client.post(
        "/v1/inbound/whatsapp/action",
        headers=BRIDGE_HEADERS,
        json={"message_id": "mt-4", "sender_phone": SHARMA_OWNER, "text": "skip batch confirm"},
    )
    assert r4.status_code == 200
    b4 = r4.json()
    assert b4["action"] == "confirm"
    assert b4["status"] == "confirmed"
    assert b4["short_code"] == code
    assert len(b4["receipt_ids"]) == 1

    # Verify DB receipt & lot exist and stale drafts did not interfere
    async with sessionmaker()() as s:
        bind_tenant(s, DISTRIBUTOR_ID)
        receipt = (await s.exec(select(StockReceipt).where(
            StockReceipt.distributor_id == DISTRIBUTOR_ID,
            StockReceipt.id == uuid.UUID(b4["receipt_ids"][0]),
        ))).first()
        assert receipt is not None
        assert receipt.qty == 10
        assert receipt.purchase_cost_paise == 1000
        lot = (await s.exec(select(Lot).where(
            Lot.distributor_id == DISTRIBUTOR_ID,
            Lot.id == receipt.lot_id,
        ))).first()
        assert lot is not None and lot.qty >= 10
        batch = (await s.exec(select(Batch).where(
            Batch.distributor_id == DISTRIBUTOR_ID,
            Batch.id == lot.batch_id,
        ))).first()
        assert batch is not None and batch.expiry_on.isoformat() == "2027-12-21"

    # Also verify replying with a full pack label updates active draft instead of creating a duplicate
    r5 = await client.post(
        "/v1/inbound/whatsapp/action",
        headers=BRIDGE_HEADERS,
        json={"message_id": "mt-5", "sender_phone": SHARMA_OWNER, "text": "Maggie 10 add"},
    )
    assert r5.status_code == 200
    code2 = r5.json()["short_code"]
    r6 = await client.post(
        "/v1/inbound/whatsapp/action",
        headers=BRIDGE_HEADERS,
        json={"message_id": "mt-6", "sender_phone": SHARMA_OWNER, "text": "Maggi 70 g (MRP Rs 14)"},
    )
    assert r6.status_code == 200
    assert r6.json()["action"] == "edit"
    assert r6.json()["short_code"] == code2
    assert "10 packs" in r6.json()["reply_text"]

    # Confirm no duplicate drafts created for mt-6
    async with sessionmaker()() as s:
        bind_tenant(s, DISTRIBUTOR_ID)
        acts = (await s.exec(select(WhatsappActivity).where(
            WhatsappActivity.shop_id == SHARMA,
            WhatsappActivity.short_code == code2,
        ))).all()
        assert len(acts) == 1


def test_explicit_labels_win_and_short_pack_replies_are_not_costs():
    row = {"item_id": "maggi_14", "qty": 10, "mrp_paise": None, "purchase_cost_paise": None}
    updates, confirm = whatsapp_write._parse_terse_draft_reply("10rs, mrp 14, b1, 30 jun 27", row)
    assert updates == {"exp": "2027-06-30", "mrp_paise": 1400, "purchase_cost_paise": 1000, "batch_code": "b1"}
    assert not confirm
    assert whatsapp_write._parse_terse_draft_reply("10 11", {})[0] == {"qty": 10, "mrp_paise": 1100}
    assert whatsapp_write._parse_terse_draft_reply("1", row)[0] == {}
    assert whatsapp_write._parse_terse_draft_reply("skip batch don't confirm", row) == ({"skip_batch": True}, False)
    assert whatsapp_write._parse_terse_draft_reply("exp 06/2027", row)[0] == {}
    assert _parse_rupees_paise("Infinity") is None
    assert not _CONFIRM_RE.fullmatch("add Maggi")
    options = {"candidates": [
        {"item_id": "maggi_14", "label": "Maggi 70 g", "mrp_paise": 1400},
        {"item_id": "maggi_56", "label": "Maggi 280 g", "mrp_paise": 5600},
    ]}
    assert whatsapp_write._match_candidate_reply("70g", options)["item_id"] == "maggi_14"
    assert whatsapp_write._match_candidate_reply("cost 14rs", options) is None
    assert whatsapp_write._match_candidate_reply("mrp rs 14", options)["item_id"] == "maggi_14"


@pytest.mark.db
async def test_photo_partial_confirmation_retry_and_pending_row_edit(seeded, client, monkeypatch):
    import asyncio
    import base64
    from datetime import date
    from pathlib import Path
    from threading import Event

    from app.api import whatsapp_inbound
    from capture.bill_photo import BillPhotoDraft, BillPhotoRow

    settings = get_settings()
    monkeypatch.setattr(settings, "whatsapp_write_enabled", True)
    monkeypatch.setattr(settings, "whatsapp_inbound_enabled", True)
    monkeypatch.setattr(settings, "whatsapp_bridge_token", TOKEN)
    fixture = Path(__file__).parent / "fixtures" / "synthetic_invoice.png"
    entered, release = Event(), Event()
    invoice = BillPhotoDraft(invoice_ref="SYN-WA-AUDIT", rows=[
        BillPhotoRow(item_id="maggi_14", ordered_qty=3, mrp_paise=1400, purchase_cost_paise=1000,
                     batch_code="SYN-M", expiry_on=date(2027, 6, 30)),
        BillPhotoRow(item_id="lays_10", ordered_qty=4, mrp_paise=1000, purchase_cost_paise=800,
                     expiry_hint="2027-04"),
    ])

    def recognize(*args, **kwargs):
        assert kwargs["require_verbatim_fields"]
        entered.set()
        assert release.wait(5)
        return invoice

    monkeypatch.setattr(whatsapp_inbound, "extract_invoice_with_vision", recognize)

    async def send(path, message, **extra):
        response = await client.post(
            f"/v1/inbound/whatsapp/{path}", headers=BRIDGE_HEADERS,
            json={"message_id": message, "sender_phone": SHARMA_OWNER, **extra},
        )
        assert response.status_code == 200, response.text
        return response.json()

    photo_payload = {"image_base64": base64.b64encode(fixture.read_bytes()).decode(), "mime_type": "image/png"}
    first = asyncio.create_task(send("bill", "audit-photo", **photo_payload))
    try:
        assert await asyncio.to_thread(entered.wait, 5)
        assert (await send("bill", "audit-photo", **photo_payload))["duplicate"]
    finally:
        release.set()
    photo = await first
    assert photo["item_count"] == 2 and "1 ready" in photo["reply_text"]
    assert "2027-04 (full date needed)" in photo["reply_text"]
    a, b = await asyncio.gather(send("action", "audit-add", text="add"), send("action", "audit-add", text="add"))
    replies = [a, b]
    assert sum(len(reply["receipt_ids"]) for reply in replies) == 1
    assert sum(reply["duplicate"] for reply in replies) == 1
    partial = next(reply for reply in replies if reply["receipt_ids"])
    assert partial["status"] == "awaiting_info"
    assert not (await send("action", "audit-add-again", text="confirm"))["receipt_ids"]
    saved_row_edit = await send("action", "audit-edit-saved", text=f"EDIT {partial['short_code']} 1 qty 50")
    assert saved_row_edit["action"] == "rejected"
    completed = await send("action", "audit-edit-pending", text="row 2 B1, 30 jun 27, confirm")
    assert completed["status"] == "confirmed" and len(completed["receipt_ids"]) == 1
    duplicate_invoice = await send("bill", "audit-photo-new-id", **photo_payload)
    assert duplicate_invoice["duplicate_invoice"] is True
    assert "Draft WA" not in duplicate_invoice["reply_text"]


@pytest.mark.db
@pytest.mark.parametrize(("mrp", "expires", "error"), [
    (13, "2027-06-30", "printed MRP"),
    (14, "2020-06-30", "already expired"),
])
async def test_confirm_rejection_rolls_back_without_expired_orm_access(seeded, client, monkeypatch, mrp, expires, error):
    monkeypatch.setattr(get_settings(), "whatsapp_write_enabled", True)
    monkeypatch.setattr(get_settings(), "whatsapp_bridge_token", TOKEN)

    async def action(text, message):
        response = await client.post("/v1/inbound/whatsapp/action", headers=BRIDGE_HEADERS,
                                     json={"message_id": message, "sender_phone": SHARMA_OWNER, "text": text})
        assert response.status_code == 200, response.text
        return response.json()

    draft = await action(f"add 3 Maggi 70g MRP {mrp} cost 10 batch SYN-E exp {expires}", f"invalid-draft-{mrp}")
    assert draft["action"] == "draft"
    denied = await action("add", f"invalid-confirm-{mrp}")
    assert denied["status"] == "failed"
    assert denied["receipt_ids"] == [] and error in denied["reply_text"]
    assert denied["short_code"] == draft["short_code"]


@pytest.mark.db
async def test_model_cannot_turn_partial_expiry_or_add_message_into_a_stock_write(seeded, client, login, monkeypatch):
    monkeypatch.setattr(get_settings(), "whatsapp_write_enabled", True)
    monkeypatch.setattr(get_settings(), "whatsapp_bridge_token", TOKEN)
    monkeypatch.setattr(whatsapp_write, "classify_natural_intent", lambda *_: {
        "intent": "add", "auto_confirm": True, "items": [
            {"name": "Maggi 70 g", "qty": 10, "mrp_rs": 14, "cost_rs": 11,
             "skip_batch": True, "exp": "2027-06-01"},
        ],
    })
    result = await client.post("/v1/inbound/whatsapp/action", headers=BRIDGE_HEADERS, json={
        "message_id": "audit-partial-expiry", "sender_phone": SHARMA_OWNER,
        "text": "Please put 10 Maggi in stock. Expiry June 2027.",
    })
    assert result.status_code == 200
    assert result.json()["action"] == "draft" and result.json()["receipt_ids"] == []
    history = await client.get(f"/v1/shops/{SHARMA}/whatsapp-history", headers=await login(SHARMA_OWNER))
    row, = history.json()[0]["rows"]
    assert row["expiry_on"] is None and row["batch_code"] is None
