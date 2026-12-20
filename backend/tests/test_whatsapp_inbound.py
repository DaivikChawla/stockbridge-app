"""Pure unit tests for opt-in inbound WhatsApp bill-photo draft intake (p82)."""
from __future__ import annotations

import uuid
from datetime import date

import pytest

from app.api import whatsapp_inbound as W
from app.config import get_settings
from app.errors import ApiError
from capture.bill_photo import BillPhotoDraft, BillPhotoRow


@pytest.fixture(autouse=True)
def _clear_seen():
    W._seen_ids.clear()
    W._seen_order.clear()
    yield
    W._seen_ids.clear()
    W._seen_order.clear()


def test_bridge_token_check_constant_time(monkeypatch):
    monkeypatch.setattr(get_settings(), "whatsapp_bridge_token", "x" * 24)
    W._check_bridge_token(f"Bearer {'x' * 24}")
    with pytest.raises(ApiError) as err:
        W._check_bridge_token("Bearer wrong-token")
    assert err.value.problem.status == 401


def test_resolve_shop_mapping_normalises_ten_digit_india():
    shop_id = uuid.uuid4()
    raw = f"9876543210:{shop_id},bad-entry"
    assert W.resolve_shop_mapping(raw, "+91 98765 43210") == shop_id
    assert W.resolve_shop_mapping(raw, "919999999999") is None


def test_dedupe_marks_seen_once():
    assert W._mark_seen("msg-1") is True
    assert W._mark_seen("msg-1") is False
    assert W._mark_seen("msg-2") is True


def test_format_bill_reply_marks_draft_only_and_missing_fields():
    draft = BillPhotoDraft(
        invoice_ref="SYN-42",
        rows=[
            BillPhotoRow(
                item_id="maggi_70",
                line_label="Maggi 70g",
                ordered_qty=12,
                unit_kind="packs",
                mrp_paise=1400,
                purchase_cost_paise=1150,
                net_cost_paise=1150,
                batch_code="B1",
                expiry_on=date(2027, 6, 30),
            ),
            BillPhotoRow(
                line_label="Parle-G 65g",
                ordered_qty=20,
                unit_kind="packs",
                mrp_paise=1000,
                purchase_cost_paise=800,
                expiry_hint="08/2027",
            ),
        ],
    )
    text = W.format_bill_reply(draft, duplicate_invoice=True)
    assert "DRAFT ONLY" in text
    assert "WARNING:" in text
    assert "Invoice SYN-42" in text
    assert "Batch B1" in text
    assert "Exp 2027-06-30" in text
    assert "Batch missing" in text
    assert "full date needed" in text
    assert len(text) <= 1500


def test_format_bill_reply_empty_draft():
    text = W.format_bill_reply(BillPhotoDraft(), duplicate_invoice=False)
    assert "No stock was added" in text


@pytest.mark.parametrize(("net_cost_paise", "expected"), [(0, "Rs 0"), (None, "Rs 8"), (725, "Rs 7.25")])
def test_bill_reply_uses_net_cost_when_present(net_cost_paise, expected):
    draft = BillPhotoDraft(rows=[BillPhotoRow(
        line_label="Parle-G 65g", purchase_cost_paise=800, net_cost_paise=net_cost_paise,
    )])
    text = W.format_bill_reply(draft, duplicate_invoice=False)
    assert f"Cost {expected} |" in text


def test_whatsapp_everyone_requires_demo_recipient(monkeypatch):
    from app.agent import service
    from messaging import whatsapp

    s = get_settings()
    monkeypatch.setattr(whatsapp, "is_live", lambda: True)
    monkeypatch.setattr(s, "whatsapp_ask_all", True)
    monkeypatch.setattr(s, "whatsapp_demo_to", "")
    assert service.whatsapp_everyone() is False
    monkeypatch.setattr(s, "whatsapp_demo_to", "+919876543210")
    assert service.whatsapp_everyone() is True


@pytest.mark.asyncio
async def test_inbound_bill_does_not_mark_seen_on_ocr_failure(monkeypatch):
    s = get_settings()
    monkeypatch.setattr(s, "whatsapp_inbound_enabled", True)
    monkeypatch.setattr(s, "whatsapp_bridge_token", "t" * 24)

    async def _target(_session, _phone):
        return uuid.uuid4(), uuid.uuid4()

    async def _cat(_session, _dist):
        return object()

    class _FakeSession:
        async def commit(self):
            return None

    monkeypatch.setattr(W, "bind_tenant", lambda *_: None)
    monkeypatch.setattr(W, "_resolve_target_shop", _target)
    monkeypatch.setattr(W, "load_catalogue", _cat)
    monkeypatch.setattr(W, "decode_image_base64", lambda _b64: (b"img", "image/jpeg"))
    monkeypatch.setattr(W, "extract_invoice_with_vision", lambda *_a, **_kw: None)

    body = W.InboundBillIn(
        message_id="msg-retry-1",
        sender_phone="+919876543210",
        image_base64="a" * 32,
    )
    out = await W.inbound_whatsapp_bill(body, authorization=f"Bearer {'t' * 24}", session=_FakeSession())
    assert out.ocr_status == "unavailable"
    assert not W._seen_ids
    assert not W._in_flight
