"""The WhatsApp fallback (prompt 16). **Simulated** unless the WhatsApp bridge is configured (p67,
`WHATSAPP_BRIDGE_URL` and `WHATSAPP_BRIDGE_TOKEN`): then `BridgeWhatsAppSender` sends from a linked phone number.

`MessageSender` is the seam for the WhatsApp Business Platform later. A real sender would call the Cloud API
(`POST /{phone-number-id}/messages` with an approved template and the rendered params) and must run *after*
the transaction commits (queue the message, send from a background task), because the agent stamps
`request.whatsapp_at` inside its transaction. The simulated sender does no I/O, so calling it inside the
transaction is safe.

The log line holds the key, locale and length only. The text can quote the shop's own selling rate, so it is
kept in the audit row (the accountant's view of the audit log drops it), never in logs. No phone number is logged.
"""
from __future__ import annotations

import logging
import uuid
from collections import deque
from dataclasses import dataclass
from typing import Protocol

log = logging.getLogger("stockbridge.whatsapp")
LABEL = "Simulated WhatsApp"


@dataclass(frozen=True)
class OutboundMessage:
    shop_id: uuid.UUID
    request_id: uuid.UUID | None
    key: str
    locale: str
    text: str
    reason: str  # preferred_channel | no_answer | order
    to: str | None = None  # the owner's phone (E.164); only the bridge uses it, and it is never logged


@dataclass(frozen=True)
class SendResult:
    simulated: bool
    label: str
    provider_message_id: str | None = None


class MessageSender(Protocol):
    def send(self, msg: OutboundMessage) -> SendResult: ...


class SimulatedWhatsAppSender:
    """Logs what it would send and keeps the last 50 in memory (for a demo or a test). Never sends."""

    def __init__(self) -> None:
        self.sent: deque[OutboundMessage] = deque(maxlen=50)

    def send(self, msg: OutboundMessage) -> SendResult:
        self.sent.append(msg)
        log.info("whatsapp.simulated shop=%s request=%s key=%s locale=%s chars=%d reason=%s", msg.shop_id,
                 msg.request_id, msg.key, msg.locale, len(msg.text), msg.reason)
        return SendResult(simulated=True, label=LABEL)


class BridgeWhatsAppSender:
    """Sends through the WhatsApp bridge (`whatsapp-bridge/`, a linked phone number), p67.

    The agent calls `send` inside its transaction, so the HTTP call runs as a background task a moment later, after
    the commit. It never raises and never blocks the caller: a down bridge, an unlinked phone or a number the bridge
    refuses is logged and dropped, and the request still stands in the app. A message with no phone goes to the
    simulated sender instead."""

    LABEL = "WhatsApp (linked number)"

    SPACING_S = 2.1  # the bridge sends at most one message every 2 s and refuses a wait over 10 s

    def __init__(self, url: str, token: str, delay_s: float = 1.0, timeout_s: float = 8.0, transport=None) -> None:  # noqa: ANN001
        self.transport = transport  # tests only
        self.url = url.rstrip("/")
        self.token = token
        self.delay_s = delay_s
        self.timeout_s = timeout_s
        self.fallback = SimulatedWhatsAppSender()
        self.tasks: set = set()
        self._next_at = 0.0  # p67: messages leave at least SPACING_S apart, so a burst never hits the bridge's limit

    def send(self, msg: OutboundMessage) -> SendResult:
        import asyncio

        if not msg.to:
            return self.fallback.send(msg)
        try:
            loop = asyncio.get_running_loop()
        except RuntimeError:  # no loop (a script): nothing to schedule on
            return self.fallback.send(msg)
        task = loop.create_task(self._post(msg))
        self.tasks.add(task)
        task.add_done_callback(self.tasks.discard)
        return SendResult(simulated=False, label=self.LABEL)

    async def _post(self, msg: OutboundMessage) -> None:
        import asyncio

        import httpx

        loop = asyncio.get_running_loop()
        at = max(loop.time() + self.delay_s, self._next_at)
        self._next_at = at + self.SPACING_S
        await asyncio.sleep(at - loop.time())
        try:
            async with httpx.AsyncClient(timeout=self.timeout_s, transport=self.transport) as c:
                r = await c.post(f"{self.url}/send", json={"to": msg.to, "text": msg.text},
                                 headers={"Authorization": f"Bearer {self.token}"})
            ok = r.status_code == 200
            log.info("whatsapp.bridge shop=%s request=%s key=%s chars=%d status=%s", msg.shop_id, msg.request_id,
                     msg.key, len(msg.text), r.status_code if ok else f"{r.status_code} {r.text[:80]}")
        except Exception as exc:  # the demo never waits on WhatsApp
            log.warning("whatsapp.bridge_failed shop=%s key=%s error=%s", msg.shop_id, msg.key, type(exc).__name__)


_sender: MessageSender = SimulatedWhatsAppSender()


def sender() -> MessageSender:
    return _sender


def set_sender(s: MessageSender) -> None:
    global _sender
    _sender = s


def configure(url: str, token: str) -> None:
    """At startup: the bridge when both are set, else the simulated sender."""
    set_sender(BridgeWhatsAppSender(url, token) if url and token else SimulatedWhatsAppSender())


def is_live() -> bool:
    return isinstance(_sender, BridgeWhatsAppSender)
