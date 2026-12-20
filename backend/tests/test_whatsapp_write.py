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
    assert _parse_expiry_date("june 2027") is None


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
