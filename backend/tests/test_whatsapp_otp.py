"""Tests for opt-in WhatsApp login OTP (p81, WHATSAPP_OTP_ENABLED)."""
from __future__ import annotations

import asyncio
import json
import re
import time
from types import SimpleNamespace

import httpx
import pytest

from app.api import auth
from app.config import get_settings
from app.schemas import OtpRequest
from messaging import whatsapp as W
from tests.demo_ids import SHARMA_OWNER


class _Rows:
    def __init__(self, row):
        self.row = row

    def first(self):
        return self.row


class _Session:
    """p88: request_otp looks the phone up before a WhatsApp code goes out; this phone has an active account."""

    async def exec(self, _query):
        return _Rows(SimpleNamespace(disabled_at=None))


REQUEST = SimpleNamespace(headers={}, client=SimpleNamespace(host="127.0.0.1"))


@pytest.fixture(autouse=True)
def _reset_auth_and_sender():
    auth._otps.clear()
    auth._sent.clear()
    auth._failed.clear()
    old_sender = W.sender()
    yield
    auth._otps.clear()
    auth._sent.clear()
    auth._failed.clear()
    W.set_sender(old_sender)


def test_flag_off_keeps_simulated_otp(monkeypatch):
    s = get_settings()
    monkeypatch.setattr(s, "demo_mode", True)
    monkeypatch.setattr(s, "whatsapp_otp_enabled", False)
    monkeypatch.setattr(s, "whatsapp_demo_to", "+919000000009")

    out = asyncio.run(auth.request_otp(OtpRequest(phone="+919000000001"), REQUEST, _Session()))
    assert out.simulated is True
    assert out.label == "Simulated OTP"
    assert auth._otps == {}


def test_flag_on_sends_six_digit_otp_to_demo_number_and_is_single_use(monkeypatch):
    sent: list[dict] = []

    def handler(req: httpx.Request) -> httpx.Response:
        sent.append(json.loads(req.content))
        return httpx.Response(200, json={"id": "test-msg-1"})

    s = get_settings()
    monkeypatch.setattr(s, "demo_mode", True)
    monkeypatch.setattr(s, "whatsapp_otp_enabled", True)
    monkeypatch.setattr(s, "whatsapp_demo_to", "+919000000009")

    async def run() -> None:
        bridge = W.BridgeWhatsAppSender(
            "http://bridge.local",
            "t" * 24,
            delay_s=0.0,
            transport=httpx.MockTransport(handler),
        )
        W.set_sender(bridge)
        out = await auth.request_otp(OtpRequest(phone="+919000000001"), REQUEST, _Session())
        assert out.simulated is False
        assert out.label == "WhatsApp OTP"
        await asyncio.gather(*list(bridge.tasks))

    asyncio.run(run())
    assert len(sent) == 1
    assert sent[0]["to"] == "+919000000009"
    match = re.search(r"\b(\d{6})\b", sent[0]["text"])
    assert match is not None
    code = match.group(1)

    # Stored as HMAC digest, never plaintext code.
    digest, _ = auth._otps["+919000000001"]
    assert code not in digest

    # Wrong code fails and does not consume the valid OTP.
    assert auth._consume_whatsapp_otp(s.jwt_secret, "+919000000001", "000000") is False
    # Correct code succeeds once, then replay fails.
    assert auth._consume_whatsapp_otp(s.jwt_secret, "+919000000001", code) is True
    assert auth._consume_whatsapp_otp(s.jwt_secret, "+919000000001", code) is False


def test_expired_otp_is_rejected_and_pruned():
    s = get_settings()
    phone = "+919000000002"
    code = "654321"
    auth._otps[phone] = (auth._otp_digest(s.jwt_secret, phone, code), time.monotonic() - 1.0)
    assert auth._consume_whatsapp_otp(s.jwt_secret, phone, code) is False
    assert phone not in auth._otps


def test_an_unknown_phone_gets_the_same_answer_and_no_message(monkeypatch):
    """p88: no WhatsApp message goes out for a phone without an account, and the answer gives nothing away."""
    sent: list[dict] = []

    def handler(req: httpx.Request) -> httpx.Response:
        sent.append(json.loads(req.content))
        return httpx.Response(200, json={"id": "x"})

    class NoUser(_Session):
        async def exec(self, _query):
            return _Rows(None)

    s = get_settings()
    monkeypatch.setattr(s, "demo_mode", True)
    monkeypatch.setattr(s, "whatsapp_otp_enabled", True)
    monkeypatch.setattr(s, "whatsapp_demo_to", "+919000000009")

    async def run() -> None:
        bridge = W.BridgeWhatsAppSender("http://bridge.local", "t" * 24, delay_s=0.0,
                                        transport=httpx.MockTransport(handler))
        W.set_sender(bridge)
        out = await auth.request_otp(OtpRequest(phone="+919811111111"), REQUEST, NoUser())
        assert out.simulated is False and out.label == "WhatsApp OTP"
        await asyncio.gather(*list(bridge.tasks))

    asyncio.run(run())
    assert sent == [] and auth._otps == {}


@pytest.mark.parametrize("has_demo_inbox", [True, False])
def test_a_registered_real_phone_gets_the_code_on_its_own_whatsapp(monkeypatch, has_demo_inbox):
    """p94: a real registered user's code goes to their own number, not the demo inbox."""
    sent: list[dict] = []

    def handler(req: httpx.Request) -> httpx.Response:
        sent.append(json.loads(req.content))
        return httpx.Response(200, json={"id": "x"})

    s = get_settings()
    monkeypatch.setattr(s, "demo_mode", True)
    monkeypatch.setattr(s, "whatsapp_otp_enabled", True)
    monkeypatch.setattr(s, "whatsapp_demo_to", SHARMA_OWNER if has_demo_inbox else "")

    async def run() -> None:
        bridge = W.BridgeWhatsAppSender("http://bridge.local", "t" * 24, delay_s=0.0,
                                        transport=httpx.MockTransport(handler))
        W.set_sender(bridge)
        await auth.request_otp(OtpRequest(phone="+919811111111"), REQUEST, _Session())
        await asyncio.gather(*list(bridge.tasks))

    asyncio.run(run())
    assert len(sent) == 1 and sent[0]["to"] == "+919811111111"
