"""p67: the WhatsApp bridge sender and the order copy. No network: httpx's mock transport stands in for the bridge."""
from __future__ import annotations

import asyncio
import json
import uuid
from datetime import date

import httpx

from app.api.shopbooks import order_text
from messaging import whatsapp as W


def _msg(to: str | None = "+919876543210") -> W.OutboundMessage:
    return W.OutboundMessage(shop_id=uuid.uuid4(), request_id=None, key="request.take.clearance", locale="en",
                             text="Can you take 6 packs?", reason="ask_all", to=to)


async def test_the_bridge_gets_the_number_text_and_token_after_a_moment():
    seen = []

    def bridge(req: httpx.Request) -> httpx.Response:
        seen.append((req.url.path, req.headers["authorization"], json.loads(req.content)))
        return httpx.Response(200, json={"id": "abc"})

    s = W.BridgeWhatsAppSender("http://bridge.test/", "t" * 20, delay_s=0, transport=httpx.MockTransport(bridge))
    res = s.send(_msg())
    assert res.simulated is False and res.label == W.BridgeWhatsAppSender.LABEL
    await asyncio.gather(*s.tasks)
    assert seen == [("/send", "Bearer " + "t" * 20, {"to": "+919876543210", "text": "Can you take 6 packs?"})]


async def test_a_down_bridge_never_raises():
    def down(req: httpx.Request) -> httpx.Response:
        raise httpx.ConnectError("refused")

    s = W.BridgeWhatsAppSender("http://bridge.test", "t" * 20, delay_s=0, transport=httpx.MockTransport(down))
    s.send(_msg())
    await asyncio.gather(*s.tasks)  # logged and dropped


async def test_a_refusal_from_the_bridge_is_only_logged():
    s = W.BridgeWhatsAppSender("http://bridge.test", "t" * 20, delay_s=0,
                               transport=httpx.MockTransport(lambda r: httpx.Response(422, json={"error": "x"})))
    s.send(_msg())
    await asyncio.gather(*s.tasks)


def test_no_phone_or_no_loop_stays_simulated():
    s = W.BridgeWhatsAppSender("http://bridge.test", "t" * 20)
    assert s.send(_msg(to=None)).simulated is True
    assert s.send(_msg()).simulated is True  # no running loop here


def test_configure_picks_the_bridge_only_with_both_settings():
    try:
        W.configure("http://bridge.test", "")
        assert not W.is_live()
        W.configure("http://bridge.test", "t" * 20)
        assert W.is_live()
    finally:
        W.configure("", "")
    assert not W.is_live()


def test_order_text_lists_the_packs_and_total():
    text = order_text("Sharma Kirana", date(2026, 12, 21), [
        {"item_id": "parle_g_10", "name": "Parle-G ₹10", "qty": 24},
        {"item_id": "surf_20", "qty": 6}, {"item_id": "maggi_14", "name": "Maggi", "qty": 0}], 36_000)
    assert text == ("New order from Sharma Kirana for the van on Mon 21 Dec:\n24 × Parle-G ₹10\n6 × surf_20\n"
                    "Total ₹360. Sent from Stockbridge.")


def test_order_text_keeps_paise_in_the_total():
    text = order_text("Sharma Kirana", date(2026, 12, 21), [{"item_id": "sample", "qty": 1}], 1_499)
    assert text.endswith("Total ₹14.99. Sent from Stockbridge.")


async def test_a_burst_of_asks_leaves_spaced_out_so_the_bridge_never_refuses_one(monkeypatch):
    # Six questions in one agent run: each leaves at least SPACING_S after the last, so none waits past the bridge's
    # 10 s limit or the sender's timeout.
    monkeypatch.setattr(W.BridgeWhatsAppSender, "SPACING_S", 0.05)
    loop = asyncio.get_running_loop()
    at: list[float] = []

    def bridge(req: httpx.Request) -> httpx.Response:
        at.append(loop.time())
        return httpx.Response(200, json={"id": "x"})

    s = W.BridgeWhatsAppSender("http://bridge.test", "t" * 20, delay_s=0, transport=httpx.MockTransport(bridge))
    for _ in range(6):
        s.send(_msg())
    await asyncio.gather(*s.tasks)
    assert len(at) == 6
    assert all(b - a >= 0.045 for a, b in zip(at, at[1:]))
