"""Owner message endpoints (prompt 16): access, the trace line saying who answered, voice replies with a fake
Bulbul, and the simulated WhatsApp fallback in the owner's language. No network: models and TTS are faked."""
from __future__ import annotations

import base64
import json
from datetime import timedelta

import httpx
import pytest
from sqlmodel import select

from app.db import sessionmaker
from app.models.base import utcnow
from app.models.tables import AuditEvent
from messaging import lyzr
from speech import llm, tts
from tests import agent_helpers as h
from tests.demo_ids import (
    ACCOUNTANT,
    ADMIN,
    BANSAL_OWNER,
    CAFE_HELPER,
    DRIVER,
    SHARMA,
    SHARMA_OWNER,
    SHARMA_SALE,
)

# The seed's givers (keys sharma, gill, verma). Shop names are stored once, in English, in every locale.
GIVERS = ("Sri Sai", "Sri Lakshmi", "Basava")

pytestmark = pytest.mark.db


async def first_take(client, login):
    cid = await h.start(client, login)
    reqs = await h.pending(cid)
    return cid, next(r for r in reqs if r.kind == "take"), reqs


async def test_message_is_rendered_for_the_asked_shop_only(seeded, client, login):
    cid, take, _ = await first_take(client, login)
    owner = await login(await h.owner_phone_of(take.shop_id))
    for loc in ("en", "hi"):
        r = await client.get(f"/v1/requests/{take.id}/message?locale={loc}", headers=owner)
        assert r.status_code == 200, r.text
        body = r.json()
        assert body["locale"] == loc and body["key"] == take.message_key and "{" not in body["text"]
        assert body["needs_brand_review"] and body["needs_native_review"] == (loc != "en")
        assert body["tts_available"] is False
        assert not any(g in body["text"] for g in GIVERS)  # a receiver never sees the giver
    for gone in ("xx", "pa"):  # Punjabi was removed (ADR-020)
        assert (await client.get(f"/v1/requests/{take.id}/message?locale={gone}", headers=owner)).status_code == 422
    assert (await client.get(f"/v1/requests/{take.id}/message", headers=await login(ADMIN))).status_code == 200
    other = SHARMA_OWNER if take.shop_id != SHARMA else BANSAL_OWNER
    for phone in (ACCOUNTANT, DRIVER, CAFE_HELPER, other):
        r = await client.get(f"/v1/requests/{take.id}/message", headers=await login(phone))
        assert r.status_code == 404, phone


@pytest.fixture
def no_models():
    yield
    lyzr.transport = llm.transport = tts.transport = None


async def test_ask_falls_back_to_template_and_logs_who_answered(seeded, client, login, no_models):
    cid, take, _ = await first_take(client, login)
    owner = await login(await h.owner_phone_of(take.shop_id))
    r = await client.post(f"/v1/requests/{take.id}/ask", headers=owner,
                          json={"question": "kyun lena chahiye?", "locale": "hi"})
    assert r.status_code == 200, r.text
    assert r.json()["answered_by"] == "template" and r.json()["locale"] == "hi"
    assert "हफ़्ते" in r.json()["answer"]
    line = (await h.cycle(cid)).trace[-1]
    assert line["step"] == "explain" and line["data"]["answered_by"] == "template"
    assert {s["by"] for s in line["data"]["skipped"]} == {"lyzr", "nim"}
    assert "kyun" not in json.dumps(line)  # the question text is not stored
    async with sessionmaker()() as s:
        a = (await s.exec(select(AuditEvent).where(AuditEvent.action == "message.explained"))).one()
    assert a.detail["answered_by"] == "template"
    # Only the asked shop's people (and the admin) may ask.
    r = await client.post(f"/v1/requests/{take.id}/ask", headers=await login(DRIVER), json={"question": "?"})
    assert r.status_code == 404


async def test_ask_uses_nim_with_only_this_requests_data(seeded, client, login, monkeypatch, no_models):
    from app.config import get_settings

    cid, take, reqs = await first_take(client, login)
    monkeypatch.setattr(get_settings(), "nvidia_api_key", "nim-test")
    sent = []

    def handler(req):
        sent.append(req.content.decode())
        return httpx.Response(200, json={"choices": [{"message": {"content": "<think>x</think>It is your choice."}}]})

    llm.transport = httpx.MockTransport(handler)
    owner = await login(await h.owner_phone_of(take.shop_id))
    r = await client.post(f"/v1/requests/{take.id}/ask", headers=owner, json={"question": "why?", "locale": "en"})
    assert r.json() == {"answer": "It is your choice.", "answered_by": "nim", "locale": "en", "simulated": False}
    async with sessionmaker()() as s:
        from app.models.tables import Shop
        names = [n for n in (await s.exec(select(Shop.name).where(Shop.id != take.shop_id))).all()]
    for n in names:
        assert n not in sent[0], n  # no other shop's name in the prompt
    assert (await h.cycle(cid)).trace[-1]["data"]["answered_by"] == "nim"


async def test_ask_uses_lyzr_when_configured(seeded, client, login, monkeypatch, no_models):
    from app.config import get_settings

    _, take, _ = await first_take(client, login)
    monkeypatch.setattr(get_settings(), "lyzr_api_key", "lk")
    monkeypatch.setattr(get_settings(), "lyzr_agent_id", "ag")
    lyzr.transport = httpx.MockTransport(lambda req: httpx.Response(200, json={"response": "Aapki marzi hai."}))
    owner = await login(await h.owner_phone_of(take.shop_id))
    r = await client.post(f"/v1/requests/{take.id}/ask", headers=owner, json={"question": "kyun?"})
    assert r.json()["answered_by"] == "lyzr"


async def test_listen_audio_is_cached_and_follows_bill_rules(seeded, client, login, monkeypatch, tmp_path,
                                                             no_models):
    from app.config import get_settings

    owner = await login(SHARMA_OWNER)
    assert (await client.get(f"/v1/sales/{SHARMA_SALE}/audio", headers=owner)).status_code == 503
    monkeypatch.setattr(get_settings(), "sarvam_api_key", "sk")
    monkeypatch.setattr(get_settings(), "tts_cache_dir", str(tmp_path))
    calls = []
    import io
    import wave
    buf = io.BytesIO()
    with wave.open(buf, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(22050)
        w.writeframes(b"\x00" * 200)

    def handler(req):
        calls.append(json.loads(req.content))
        return httpx.Response(200, json={"audios": [base64.b64encode(buf.getvalue()).decode()]})

    tts.transport = httpx.MockTransport(handler)
    r1 = await client.get(f"/v1/sales/{SHARMA_SALE}/audio?locale=hi", headers=owner)
    r2 = await client.get(f"/v1/sales/{SHARMA_SALE}/audio?locale=hi", headers=owner)
    assert r1.status_code == 200 and r1.headers["content-type"] == "audio/wav"
    assert (r1.headers["x-audio-cache"], r2.headers["x-audio-cache"]) == ("miss", "hit") and len(calls) == 1
    assert calls[0]["language_code"] == "hi-IN" and "बिल" in calls[0]["text"]
    msg = (await client.get(f"/v1/sales/{SHARMA_SALE}/message?locale=hi", headers=owner)).json()
    assert msg["text"] == calls[0]["text"] and msg["tts_available"] is True
    # The distributor never hears a shop's bill.
    assert (await client.get(f"/v1/sales/{SHARMA_SALE}/audio", headers=await login(ADMIN))).status_code == 404
    _, take, _ = await first_take(client, login)
    r = await client.get(f"/v1/requests/{take.id}/audio?locale=hi",
                         headers=await login(await h.owner_phone_of(take.shop_id)))
    assert r.status_code == 200 and calls[-1]["language_code"] == "hi-IN"


async def test_whatsapp_fallback_sends_the_owners_message_simulated(seeded, client, login, open_all_day):
    from messaging.whatsapp import sender

    cid = await h.start(client, login)
    before = len(sender().sent)
    now = utcnow()
    await h.run(now + timedelta(hours=5))
    await h.run(now + timedelta(hours=9))
    async with sessionmaker()() as s:
        rows = (await s.exec(select(AuditEvent).where(AuditEvent.action == "message.whatsapp_simulated"))).all()
    assert rows
    for a in rows:
        assert a.detail["simulated"] is True and a.detail["label"] == "Simulated WhatsApp"
        assert a.detail["locale"] in ("en", "hi") and "{" not in a.detail["text"]
        if a.detail["key"].startswith("request.take."):
            assert not any(g in a.detail["text"] for g in GIVERS)
    assert len(sender().sent) - before == len(rows)
    assert all(m.text for m in list(sender().sent)[before:])
    assert cid


async def test_only_the_shops_people_ask_or_listen(seeded, client, login, no_models):
    _, take, _ = await first_take(client, login)
    other = SHARMA_OWNER if take.shop_id != SHARMA else BANSAL_OWNER
    for phone in (ACCOUNTANT, DRIVER, CAFE_HELPER, other):
        h_ = await login(phone)
        assert (await client.post(f"/v1/requests/{take.id}/ask", headers=h_, json={"question": "kyun?"})
                ).status_code == 404, phone
        assert (await client.get(f"/v1/requests/{take.id}/audio", headers=h_)).status_code == 404, phone
    # The admin may ask (dashboard), and the trace says it was the office, not the shop.
    r = await client.post(f"/v1/requests/{take.id}/ask", headers=await login(ADMIN), json={"question": "why?"})
    assert r.status_code == 200
    owner = await login(await h.owner_phone_of(take.shop_id))
    assert (await client.post(f"/v1/requests/{take.id}/ask", headers=owner, json={"question": "   "})
            ).status_code == 422


async def test_ask_is_rate_limited_per_user(seeded, client, login, no_models):
    from app.api import messages

    messages._ask_log.clear()
    _, take, _ = await first_take(client, login)
    owner = await login(await h.owner_phone_of(take.shop_id))
    codes = [(await client.post(f"/v1/requests/{take.id}/ask", headers=owner, json={"question": "kab?"})).status_code
             for _ in range(messages.ASK_PER_MIN + 1)]
    assert codes[:-1] == [200] * messages.ASK_PER_MIN and codes[-1] == 429
    messages._ask_log.clear()


async def test_accountant_never_reads_message_text_in_the_audit_log(seeded, client, login, open_all_day):
    await h.start(client, login)
    now = utcnow()
    await h.run(now + timedelta(hours=5))
    await h.run(now + timedelta(hours=9))
    q = "/v1/audit-events?action=message.whatsapp_simulated"
    admin = (await client.get(q, headers=await login(ADMIN))).json()["items"]
    acct = (await client.get(q, headers=await login(ACCOUNTANT))).json()["items"]
    assert admin and all("text" in a["detail"] for a in admin)
    assert acct and all("text" not in a["detail"] and a["detail"]["key"] for a in acct)


async def test_a_bad_row_never_stops_the_sweep(seeded, client, login, open_all_day):
    from app.models.tables import Request

    cid = await h.start(client, login)
    reqs = await h.pending(cid)
    async with sessionmaker()() as s:
        bad = await s.get(Request, reqs[0].id)
        bad.message_params = {"item_id": "x"}  # a listed param is missing: rendering fails
        s.add(bad)
        await s.commit()
    now = utcnow()
    await h.run(now + timedelta(hours=5))
    await h.run(now + timedelta(hours=9))
    async with sessionmaker()() as s:
        sent = (await s.exec(select(AuditEvent).where(AuditEvent.action == "message.whatsapp_simulated"))).all()
        failed = (await s.exec(select(AuditEvent).where(AuditEvent.action == "message.whatsapp_failed"))).all()
    assert len(failed) == 1 and len(sent) == len(reqs) - 1


async def test_with_the_bridge_on_and_ask_all_every_question_goes_on_whatsapp(seeded, client, login, open_all_day,
                                                                               monkeypatch):
    """p67: the WhatsApp bridge as the demo uses it: every agent question also goes on WhatsApp, to the demo number."""
    from app.config import get_settings
    from messaging import whatsapp as W

    class Recording(W.BridgeWhatsAppSender):
        def __init__(self) -> None:
            super().__init__("http://bridge.test", "t" * 20)
            self.out: list[W.OutboundMessage] = []

        def send(self, msg: W.OutboundMessage) -> W.SendResult:
            self.out.append(msg)
            return W.SendResult(simulated=False, label=self.LABEL)

    rec = Recording()
    old = W.sender()
    W.set_sender(rec)
    monkeypatch.setattr(get_settings(), "whatsapp_ask_all", True)
    monkeypatch.setattr(get_settings(), "whatsapp_demo_to", "+919876543210")
    try:
        cid = await h.start(client, login)
    finally:
        W.set_sender(old)
    trace = (await h.cycle(cid)).trace
    asks = [t for t in trace if t["step"] == "ask"]
    assert asks and len(rec.out) == len(asks)
    assert all(m.to == "+919876543210" and m.reason == "ask_all" and m.text for m in rec.out)
    assert any("on WhatsApp too" in t["msg"] for t in trace if t["step"] == "fallback")
