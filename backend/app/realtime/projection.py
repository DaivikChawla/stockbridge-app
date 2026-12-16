"""What each audience receives of an event (ARCHITECTURE §5.3 and §8.1). Fail closed: a type or audience
without a rule here sends nothing.

Two filters run on every event, live or replayed:
1. **Channel.** The writer lists the channels an event goes to; a stream only sees events listing its channel.
2. **Projection.** The rule for (type, audience) builds what that audience may see, or returns None.

Conventions for canonical payloads (writers in later prompts follow them):
- `shop_id` names the shop an event is about. Shop rules compare it with the stream's shop; missing → nothing.
- `office`: a sub-object only office roles see (other shops' selling rates, value at risk). Shops and drivers
  never get it.
- `by_shop`: `{shop_id: {...}}` per-shop detail. Office roles get all of it; a shop gets its own entry merged
  in and nothing else; drivers never.
- Drivers and the accountant get **allow-listed fields only**: drivers items, counts, places and times (never
  prices, rates or sales); the accountant ids, quantities, statuses and document amounts (never selling rates,
  sales or trace text). A field a writer adds later reaches them only after it is added to a spec here.
- Shops get the canonical payload minus `office` and other shops' `by_shop` entries. Writers keep anything
  about another shop inside `office` or `by_shop` (tests in later prompts check their payloads).
"""
from __future__ import annotations

import uuid
from collections.abc import Callable
from dataclasses import dataclass
from enum import StrEnum
from typing import Any

from app.realtime.events import SHOP_APP_REQUEST_KINDS
from app.realtime.events import EventType as T


class Audience(StrEnum):
    admin = "admin"            # route:{id}, distributor_admin
    accountant = "accountant"  # route:{id}, accountant
    driver = "driver"          # delivery:{id}, assigned delivery_partner
    shop = "shop"              # shop:{id}, its owner and counter helpers (not JanAI Café helpers)


OFFICE = (Audience.admin, Audience.accountant)


@dataclass(frozen=True)
class Viewer:
    audience: Audience
    channel: str
    user_id: uuid.UUID
    route_id: uuid.UUID
    shop_id: uuid.UUID | None = None


Rule = Callable[[dict[str, Any], Viewer], dict[str, Any] | None]

# ---------------------------------------------------------------- allow-lists

Spec = dict[str, Any]  # key -> True (a scalar, or a list of scalars) | nested Spec (an object or a list of them)


def _scalar(v: Any) -> bool:
    return v is None or isinstance(v, str | int | float | bool)


def pick(value: Any, spec: Spec | bool) -> Any:
    """Keep only the fields `spec` names, recursively. A field where `spec` expects a scalar but finds an
    object is dropped, so a nested price object can't slip through a scalar slot."""
    if spec is True:
        if _scalar(value):
            return value
        if isinstance(value, list) and all(_scalar(v) for v in value):
            return value
        return None
    if isinstance(value, list):
        return [pick(v, spec) for v in value if isinstance(v, dict)]
    if isinstance(value, dict):
        return {k: pick(value[k], s) for k, s in spec.items() if k in value}
    return None


_ITEMS: Spec = {"item_id": True, "name": True, "local_names": True, "qty": True, "batch_code": True,
                "expiry_on": True, "lot_id": True, "move_id": True, "kind": True}
DRIVER_STOP: Spec = {"stop_id": True, "shop_id": True, "shop_name": True, "address": True, "lat": True,
                     "lng": True, "order": True, "eta": True, "window_start": True, "window_end": True,
                     "status": True, "fail_reason": True, "items": _ITEMS}
DRIVER_ROUTE_PLAN: Spec = {"plan_id": True, "version": True, "date": True, "stops": DRIVER_STOP,
                           "changed_stop_ids": True}
DRIVER_DELIVERY: Spec = {"delivery_id": True, "stop_id": True, "shop_id": True, "move_id": True, "status": True,
                         "counted_qty": True, "confirmed_qty": True, "plan_version": True, "items": _ITEMS}
_MOVE: Spec = {"move_id": True, "status": True, "from_shop_id": True, "to_shop_id": True, "item_id": True,
               "batch_code": True, "lot_id": True, "qty": True, "approved_qty": True, "delivered_qty": True,
               "document_ids": True, "reason": True}
ACCOUNTANT: dict[str, Spec] = {
    "stock.changed": {"shop_id": True, "lot_ids": True, "reason": True},
    "agent.cycle_started": {"cycle_id": True, "round": True, "status": True, "trigger": True},
    "agent.step": {"cycle_id": True, "round": True, "step": True},  # no free text: trace lines quote rates
    "move.committed": _MOVE,
    "move.updated": _MOVE,
    "document.drafted": {"document_id": True, "kind": True, "number": True, "status": True, "simulated": True,
                         "shop_id": True,
                         "counterparty_shop_id": True, "move_id": True, "total_paise": True, "tax_paise": True,
                         "lines": {"item_id": True, "name": True, "qty": True, "unit_price_paise": True,
                                   "amount_paise": True, "batch_code": True}},
    "route.updated": DRIVER_ROUTE_PLAN,
    "delivery.updated": DRIVER_DELIVERY,
    "stop.confirmed": DRIVER_DELIVERY,
}
# The dashboard gets item totals for a sale, never bill lines, amounts per bill or the payer (§8.1).
ADMIN_SALE: Spec = {"shop_id": True, "day": True, "status": True, "item_qty": {"item_id": True, "qty": True}}

# ---------------------------------------------------------------- helpers


def _same_shop(data: dict[str, Any], v: Viewer, *keys: str) -> bool:
    if v.shop_id is None:
        return False
    mine = str(v.shop_id)
    return any(data.get(k) is not None and str(data.get(k)) == mine for k in keys)


def for_shop(data: dict[str, Any], v: Viewer) -> dict[str, Any]:
    """Drop office-only detail and other shops' entries; merge in this shop's own entry."""
    out = {k: val for k, val in data.items() if k not in ("office", "by_shop")}
    own = (data.get("by_shop") or {}).get(str(v.shop_id)) if isinstance(data.get("by_shop"), dict) else None
    if isinstance(own, dict):
        out.update({k: val for k, val in own.items() if k not in ("office", "by_shop")})
    return out


def _full(data: dict[str, Any], _: Viewer) -> dict[str, Any]:
    return data


def _accountant(type_: str) -> Rule:
    """The accountant reads lots, moves, documents and the plan, never selling rates or sales (§8.1)."""
    spec = ACCOUNTANT[type_]

    def rule(data: dict[str, Any], _: Viewer) -> dict[str, Any]:
        return pick(data, spec)
    return rule


def _empty(_: dict[str, Any], __: Viewer) -> dict[str, Any]:
    return {}


def _shop_match(*keys: str) -> Rule:
    def rule(data: dict[str, Any], v: Viewer) -> dict[str, Any] | None:
        return for_shop(data, v) if _same_shop(data, v, *keys) else None
    return rule


def _admin_sale(data: dict[str, Any], _: Viewer) -> dict[str, Any]:
    return pick(data, ADMIN_SALE)


def _shop_twin(data: dict[str, Any], v: Viewer) -> dict[str, Any] | None:
    by_shop = data.get("by_shop")
    if not isinstance(by_shop, dict) or str(v.shop_id) not in by_shop:
        return None
    return {"shop_id": str(v.shop_id), **for_shop({"by_shop": by_shop}, v)}


def _shop_route_plan(data: dict[str, Any], v: Viewer) -> dict[str, Any] | None:
    """A shop sees only its own stop (time window, items), or `stop: null` when its stop was removed."""
    mine = str(v.shop_id)
    stops = [s for s in data.get("stops") or [] if isinstance(s, dict) and str(s.get("shop_id")) == mine]
    removed = mine in {str(s) for s in data.get("removed_shop_ids") or []}
    if not stops and not removed:
        return None
    head = {k: data[k] for k in ("plan_id", "version", "date") if k in data}
    if not stops:
        return {**head, "stop": None}
    # The stop the van will still make comes first: a rebuild can keep a failed leg as its own `retry` stop next to
    # a new pending one (task c4).
    stop = for_shop(sorted(stops, key=lambda s: s.get("status") != "pending")[0], v)
    # A drop carries the giver's stock: the receiver never gets the giver's lot (minimal data, task c4).
    items = stop.get("items")
    if isinstance(items, list):
        stop["items"] = [{k: val for k, val in i.items() if not (k == "lot_id" and i.get("kind") == "drop")}
                         if isinstance(i, dict) else i for i in items]
    return {**head, "stop": stop}


def _shop_request(data: dict[str, Any], v: Viewer) -> dict[str, Any] | None:
    """The shop's own request, if it is a kind the shop app can show (events.SHOP_APP_REQUEST_KINDS)."""
    if data.get("kind", "take") not in SHOP_APP_REQUEST_KINDS:
        return None
    if not _same_shop(data, v, "shop_id"):
        return None
    out = for_shop(data, v)
    if out is not None and data.get("kind") != "give":  # another shop's lot never reaches it, even in old events (24b)
        out = {k: val for k, val in out.items() if k != "lot_id"}
    return out


def _shop_move(data: dict[str, Any], v: Viewer) -> dict[str, Any] | None:
    """A move as one of its two shops sees it: its own side only (minimal data, AGENTS.md §5, task c4). The giver
    never gets the receiver's shop id; the receiver never gets the giver's shop id or lot. `document_ids` become the
    drafts this shop is a party to (its own `by_shop` entry), never the other shop's; an event without `by_shop`
    (written before c4) gives none. The office reads the full payload."""
    sides = [k for k in ("from_shop_id", "to_shop_id") if _same_shop(data, v, k)]
    if not sides:
        return None
    hidden = {"to_shop_id"} if sides == ["from_shop_id"] else {"from_shop_id", "lot_id"}
    out = {k: val for k, val in for_shop(data, v).items() if k not in hidden}
    own = data.get("by_shop") if isinstance(data.get("by_shop"), dict) else {}
    out["document_ids"] = list((own.get(str(v.shop_id)) or {}).get("document_ids") or [])
    return out


def _driver(spec: Spec) -> Rule:
    def rule(data: dict[str, Any], _: Viewer) -> dict[str, Any]:
        return pick(data, spec)
    return rule


A, C, D, S = Audience.admin, Audience.accountant, Audience.driver, Audience.shop

RULES: dict[tuple[str, Audience], Rule] = {
    (T.counter_changed, S): _shop_match("shop_id"),
    (T.sale_saved, A): _admin_sale, (T.sale_saved, S): _shop_match("shop_id"),
    (T.sale_updated, A): _admin_sale, (T.sale_updated, S): _shop_match("shop_id"),
    (T.sale_needs_answer, S): _shop_match("shop_id"),
    (T.stock_changed, A): _full, (T.stock_changed, C): _accountant(T.stock_changed), (T.stock_changed, S): _shop_match("shop_id"),
    (T.twin_updated, A): _full, (T.twin_updated, S): _shop_twin,
    (T.agent_cycle_started, A): _full, (T.agent_cycle_started, C): _accountant(T.agent_cycle_started),
    (T.agent_step, A): _full, (T.agent_step, C): _accountant(T.agent_step),
    (T.request_created, A): _full, (T.request_created, S): _shop_request,
    (T.request_answered, A): _full, (T.request_answered, S): _shop_request,
    (T.request_updated, A): _full, (T.request_updated, S): _shop_request,
    (T.move_committed, A): _full, (T.move_committed, C): _accountant(T.move_committed),
    (T.move_committed, S): _shop_move,
    (T.move_updated, A): _full, (T.move_updated, C): _accountant(T.move_updated),
    (T.move_updated, S): _shop_move,
    (T.document_drafted, A): _full, (T.document_drafted, C): _accountant(T.document_drafted),
    (T.document_drafted, S): _shop_match("shop_id"),
    (T.route_updated, A): _full, (T.route_updated, C): _accountant(T.route_updated), (T.route_updated, D): _driver(DRIVER_ROUTE_PLAN),
    (T.route_updated, S): _shop_route_plan,
    (T.delivery_updated, A): _full, (T.delivery_updated, C): _accountant(T.delivery_updated),
    (T.delivery_updated, D): _driver(DRIVER_DELIVERY), (T.delivery_updated, S): _shop_match("shop_id"),
    (T.stop_confirmed, A): _full, (T.stop_confirmed, C): _accountant(T.stop_confirmed),
    (T.stop_confirmed, D): _driver(DRIVER_DELIVERY), (T.stop_confirmed, S): _shop_match("shop_id"),
    (T.consent_changed, A): _full, (T.consent_changed, S): _shop_match("shop_id"),
    (T.demo_reset, A): _empty, (T.demo_reset, C): _empty, (T.demo_reset, D): _empty, (T.demo_reset, S): _empty,
}


def project(rec: dict[str, Any], v: Viewer) -> dict[str, Any] | None:
    """The event as `v` may see it (an `EventOut` dict), or None if `v` gets nothing of it."""
    if v.channel not in rec["audiences"] or rec["route_id"] != v.route_id:
        return None
    rule = RULES.get((rec["type"], v.audience))
    if rule is None:
        return None
    payload = rec["payload"] if isinstance(rec["payload"], dict) else {}
    data = rule(payload, v)
    if data is None:
        return None
    actor = rec["actor_id"]
    if v.audience not in OFFICE and actor != v.user_id:
        actor = None  # minimal data: a shop or driver doesn't learn who else acted
    occurred = rec["occurred_at"]
    return {
        "seq": rec["seq"], "type": rec["type"], "channel": v.channel,
        "occurred_at": occurred.isoformat() if hasattr(occurred, "isoformat") else occurred,
        "entity": rec["entity"], "entity_id": rec["entity_id"], "version": rec["version"],
        "actor_id": str(actor) if actor else None,
        "correlation_id": str(rec["correlation_id"]) if rec["correlation_id"] else None,
        "data": data,
    }
