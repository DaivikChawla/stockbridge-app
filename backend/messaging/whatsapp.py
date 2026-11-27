"""The WhatsApp fallback (prompt 16). **Simulated**: no message leaves the server.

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
    reason: str  # preferred_channel | no_answer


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


_sender: MessageSender = SimulatedWhatsAppSender()


def sender() -> MessageSender:
    return _sender


def set_sender(s: MessageSender) -> None:
    global _sender
    _sender = s
