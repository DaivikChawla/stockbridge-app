"""The event types, the wire envelope and the frozen record the broker carries (ARCHITECTURE §5, ADR-015).

An event is written once, in canonical form, in the same transaction as the change (`app/writes.py`). Who
receives it is decided twice: the writer lists its channels (`route:{id}`, `delivery:{id}`, `shop:{id}`), and
`projection.py` decides per audience what, if anything, of it goes out.
"""
from __future__ import annotations

import uuid
from enum import StrEnum
from typing import Any, Literal

from pydantic import BaseModel, Field

from app.schemas import Utc


class EventType(StrEnum):
    # Sales (prompt 14)
    counter_changed = "counter.changed"          # open lines edited or cleared
    sale_saved = "sale.saved"                    # a bill saved (UPI match, one-tap answer, cash confirm)
    sale_needs_answer = "sale.needs_answer"      # the checksum needs the owner's one tap
    sale_updated = "sale.updated"                # a cash bill edited or voided, a flagged bill fixed
    # Stock and twin
    stock_changed = "stock.changed"              # lot quantities or reservations changed (import, count, move)
    twin_updated = "twin.updated"                # selling rates or at-risk lots recomputed
    # Agent (prompt 15)
    agent_cycle_started = "agent.cycle_started"  # a cycle (or a re-plan round) started
    agent_step = "agent.step"                    # a trace line: detect, refuse, plan, ask, answer, replan, commit
    # Offers
    request_created = "request.created"          # the agent asks an owner
    request_answered = "request.answered"        # the owner answered
    request_updated = "request.updated"          # cancelled, expired or superseded ("This offer changed")
    # Moves and documents
    move_committed = "move.committed"            # both owners agreed: units reserved, drafts written
    move_updated = "move.updated"                # picked up, delivered, discrepancy, cancelled
    document_drafted = "document.drafted"        # a draft created, revised or voided
    # Delivery (prompts 25, 26)
    route_updated = "route.updated"              # a new route plan version
    delivery_updated = "delivery.updated"        # the driver submitted a count
    stop_confirmed = "stop.confirmed"            # the owner confirmed or disputed the count
    # Other
    consent_changed = "consent.changed"          # a consent granted or withdrawn (status only)
    demo_reset = "demo.reset"                    # demo data reloaded: drop caches and re-fetch


EVENT_TYPES = frozenset(t.value for t in EventType)

# Request kinds the shop app shows. A failed stop's new-van-day question (`reschedule`, task c3) has its own Yes/No
# card in the shop app since task 24 (ADR-035), so it now reaches the shop's stream, push and default inbox like an
# offer. The office gets every kind.
SHOP_APP_REQUEST_KINDS = frozenset({"give", "take", "reschedule"})

# Pushed through FCM to wake a closed app (prompt 13 §4). Everything else is socket-only.
# delivery.updated (task 26): a count waiting for the shop owner's tap; to owners only, never the driver who made it.
PUSH_TYPES = frozenset({EventType.request_created, EventType.route_updated, EventType.sale_needs_answer,
                        EventType.delivery_updated})


class EventOut(BaseModel):
    """One event as a client receives it, already projected for that client (ARCHITECTURE §5.3)."""

    seq: int = Field(description="Route-wide cursor. A stream sees only some events, so gaps are normal.")
    type: EventType
    channel: str = Field(description="The stream it arrived on: route:{id}, delivery:{id} or shop:{id}")
    occurred_at: Utc
    entity: str
    entity_id: str
    version: int | None = Field(None, description="Entity version; ignore an event older than what you hold")
    actor_id: uuid.UUID | None = Field(None, description="Only shown to office roles, or when you are the actor")
    correlation_id: uuid.UUID | None = None
    data: dict[str, Any]


class EventPage(BaseModel):
    """Events after a cursor. `resync` means the gap can't be replayed (too old or too many): fetch the REST
    snapshots again and continue from `head_seq`."""

    events: list[EventOut]
    head_seq: int
    cursor: int = Field(description="Pass as `after_seq` for the next page; equals `head_seq` when you are caught up")
    resync: bool = False


class StreamControl(BaseModel):
    """Non-event messages on a socket (and SSE `event:` names): `ready` after the replay, `resync`, `ping`,
    `pong`, `error`."""

    type: Literal["ready", "resync", "ping", "pong", "error"]
    head_seq: int | None = None
    route_id: uuid.UUID | None = Field(None, description="The route the cursor belongs to; send it back with last_seq")
    code: str | None = None


def freeze(ev: Any) -> dict[str, Any]:
    """An `Event` row as a plain dict, so no ORM object crosses tasks after the commit."""
    return {
        "seq": int(ev.seq), "route_id": ev.route_id, "distributor_id": ev.distributor_id, "type": ev.type, "entity": ev.entity,
        "entity_id": str(ev.entity_id), "version": ev.entity_version, "audiences": tuple(ev.audiences),
        "payload": ev.payload, "actor_id": ev.actor_user_id, "correlation_id": ev.correlation_id,
        "occurred_at": ev.occurred_at,
    }
