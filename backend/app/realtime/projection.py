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
- Drivers get **allow-listed fields only** (items, counts, places, times; never prices, rates or sales).
"""
from __future__ import annotations

import uuid
from collections.abc import Callable
from dataclasses import dataclass
from enum import StrEnum
from typing import Any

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
                     "status": True, "items": _ITEMS}
DRIVER_ROUTE_PLAN: Spec = {"plan_id": True, "version": True, "date": True, "stops": DRIVER_STOP,
                           "changed_stop_ids": True}
DRIVER_DELIVERY: Spec = {"delivery_id": True, "stop_id": True, "shop_id": True, "move_id": True, "status": True,
                         "counted_qty": True, "confirmed_qty": True, "plan_version": True, "items": _ITEMS}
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


_RATE_WORDS = ("rate", "sales", "sold")


def _no_rates(value: Any) -> Any:
    """The accountant reads lots, moves and documents, never selling rates or sales (§8.1)."""
    if isinstance(value, dict):
        return {k: _no_rates(v) for k, v in value.items()
                if k not in ("office", "by_shop") and not any(w in k.lower() for w in _RATE_WORDS)}
    if isinstance(value, list):
        return [_no_rates(v) for v in value]
    return value


def _full(data: dict[str, Any], _: Viewer) -> dict[str, Any]:
    return data


def _accountant(data: dict[str, Any], _: Viewer) -> dict[str, Any]:
    return _no_rates(data)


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
    return {**head, "stop": for_shop(stops[0], v) if stops else None}


def _driver(spec: Spec) -> Rule:
    def rule(data: dict[str, Any], _: Viewer) -> dict[str, Any]:
        return pick(data, spec)
    return rule


A, C, D, S = Audience.admin, Audience.accountant, Audience.driver, Audience.shop

RULES: dict[tuple[str, Audience], Rule] = {
    (T.sale_saved, A): _admin_sale, (T.sale_saved, S): _shop_match("shop_id"),
    (T.sale_updated, A): _admin_sale, (T.sale_updated, S): _shop_match("shop_id"),
    (T.sale_needs_answer, S): _shop_match("shop_id"),
    (T.stock_changed, A): _full, (T.stock_changed, C): _accountant, (T.stock_changed, S): _shop_match("shop_id"),
    (T.twin_updated, A): _full, (T.twin_updated, S): _shop_twin,
    (T.agent_cycle_started, A): _full, (T.agent_cycle_started, C): _accountant,
    (T.agent_step, A): _full, (T.agent_step, C): _accountant,
    (T.request_created, A): _full, (T.request_created, S): _shop_match("shop_id"),
    (T.request_answered, A): _full, (T.request_answered, S): _shop_match("shop_id"),
    (T.request_updated, A): _full, (T.request_updated, S): _shop_match("shop_id"),
    (T.move_committed, A): _full, (T.move_committed, C): _accountant,
    (T.move_committed, S): _shop_match("from_shop_id", "to_shop_id"),
    (T.move_updated, A): _full, (T.move_updated, C): _accountant,
    (T.move_updated, S): _shop_match("from_shop_id", "to_shop_id"),
    (T.document_drafted, A): _full, (T.document_drafted, C): _accountant,
    (T.document_drafted, S): _shop_match("shop_id"),
    (T.route_updated, A): _full, (T.route_updated, C): _accountant, (T.route_updated, D): _driver(DRIVER_ROUTE_PLAN),
    (T.route_updated, S): _shop_route_plan,
    (T.delivery_updated, A): _full, (T.delivery_updated, C): _accountant,
    (T.delivery_updated, D): _driver(DRIVER_DELIVERY), (T.delivery_updated, S): _shop_match("shop_id"),
    (T.stop_confirmed, A): _full, (T.stop_confirmed, C): _accountant,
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
