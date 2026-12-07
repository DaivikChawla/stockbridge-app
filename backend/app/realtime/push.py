"""FCM push: wake a closed app for a new offer, a route change or a bill that needs the owner's tap.

The dispatcher listens to the broker like a stream. For `request.created`, `route.updated` and
`sale.needs_answer` it reads the recipients **now** from the database (enabled users with a live assignment to
the event's shop or route; never JanAI Café helpers), runs the same projection as the sockets, and sends a
**data-only** message per device. The message carries ids and a deep link only: no prices, names, items or
sales go through Google. The app opens the deep link and fetches the details over the API.

Push is a hint, not the record: if the process dies before sending, the socket replay still has the event.
Firebase Admin is synchronous, so sends run in a worker thread. Tokens are never logged.
"""
from __future__ import annotations

import asyncio
import logging
import uuid
import warnings
from dataclasses import dataclass
from datetime import timedelta
from typing import Any, Protocol

from sqlalchemy import delete
from sqlmodel import select

from app.db import sessionmaker
from app.models.enums import Role
from app.models.tables import AppUser, DeviceToken, Route, Shop, UserScope
from app.realtime.events import PUSH_TYPES, SHOP_APP_REQUEST_KINDS, EventType
from app.realtime.hub import Broker
from app.realtime.projection import Audience, Viewer, project

log = logging.getLogger("stockbridge.push")

FCM_BATCH = 500  # send_each's limit
QUEUE = 10_000
PUSH_TTL = timedelta(hours=1)


@dataclass(frozen=True)
class Push:
    token: str
    data: dict[str, str]  # FCM data values are strings
    collapse_key: str | None = None


class PushSender(Protocol):
    name: str

    def send(self, pushes: list[Push]) -> list[str]:
        """Send; return the tokens FCM says are dead (unregistered), so they can be deleted."""
        ...


class OffSender:
    """FCM isn't configured (`FCM_CREDENTIALS_FILE` unset): nothing is sent, and the log says so."""

    name = "off"

    def send(self, pushes: list[Push]) -> list[str]:
        if pushes:
            log.info("push skipped (FCM not configured): %d message(s) of type %s", len(pushes),
                     pushes[0].data.get("type"))
        return []


def to_message(p: Push) -> Any:
    from firebase_admin import messaging

    # The Android SDK's FirebaseMessaging.getToken() still hands out registration tokens, which is what the apps
    # register. Firebase Admin 7.8 marks `token` deprecated in favour of installation ids (`fid`); switch when
    # the apps send fids.
    with warnings.catch_warnings():
        warnings.simplefilter("ignore", DeprecationWarning)
        return messaging.Message(token=p.token, data=p.data, android=messaging.AndroidConfig(
            priority="high", ttl=PUSH_TTL, collapse_key=p.collapse_key))


class FcmSender:
    """Firebase Admin SDK with a service account from `FCM_CREDENTIALS_FILE` (never committed)."""

    name = "fcm"

    def __init__(self, credentials_file: str) -> None:
        import firebase_admin
        from firebase_admin import credentials

        try:
            self._app = firebase_admin.get_app("stockbridge-push")
        except ValueError:
            self._app = firebase_admin.initialize_app(credentials.Certificate(credentials_file),
                                                      name="stockbridge-push")

    def send(self, pushes: list[Push]) -> list[str]:
        from firebase_admin import messaging

        dead: list[str] = []
        sent = failed = 0
        for i in range(0, len(pushes), FCM_BATCH):
            chunk = pushes[i:i + FCM_BATCH]
            resp = messaging.send_each([to_message(p) for p in chunk], app=self._app)
            for p, r in zip(chunk, resp.responses, strict=True):
                if r.success:
                    sent += 1
                    continue
                failed += 1
                if isinstance(r.exception, messaging.UnregisteredError | messaging.SenderIdMismatchError):
                    dead.append(p.token)
        log.info("push sent=%d failed=%d dead=%d", sent, failed, len(dead))
        return dead


def build_sender(credentials_file: str) -> PushSender:
    return FcmSender(credentials_file) if credentials_file else OffSender()


PUSHED_REQUEST_KINDS = SHOP_APP_REQUEST_KINDS  # see events.py (task c3)


def pushable(rec: dict[str, Any]) -> bool:
    if rec.get("type") != EventType.request_created:
        return True
    payload = rec.get("payload") if isinstance(rec.get("payload"), dict) else {}
    return payload.get("kind", "take") in PUSHED_REQUEST_KINDS


def deep_link(rec: dict[str, Any], v: Viewer) -> str:
    """Where the app opens. The Android apps register the `stockbridge://` scheme (prompts 18 and 25)."""
    t = rec["type"]
    if v.audience == Audience.driver:
        return f"stockbridge://delivery/route/{v.route_id}"
    if t == EventType.request_created:
        return f"stockbridge://shop/{v.shop_id}/requests/{rec['entity_id']}"
    if t == EventType.sale_needs_answer:
        return f"stockbridge://shop/{v.shop_id}/sales/{rec['entity_id']}"
    if t == EventType.delivery_updated:
        return f"stockbridge://shop/{v.shop_id}/deliveries/{rec['entity_id']}"
    return f"stockbridge://shop/{v.shop_id}/route"


def push_data(rec: dict[str, Any], v: Viewer) -> dict[str, str]:
    # user_id: the login this push is for. One phone can hold several logins' FCM registrations (a shared counter
    # phone, a re-login), so the app shows a push only when it is for the user signed in now (task 22).
    data = {"type": rec["type"], "seq": str(rec["seq"]), "route_id": str(v.route_id), "entity": rec["entity"],
            "entity_id": rec["entity_id"], "deep_link": deep_link(rec, v), "user_id": str(v.user_id)}
    if v.shop_id is not None:
        data["shop_id"] = str(v.shop_id)
    return data


async def recipients(rec: dict[str, Any]) -> list[tuple[Viewer, list[DeviceToken]]]:
    """Who gets a push for `rec`, read from the database at send time."""
    out: list[tuple[Viewer, list[DeviceToken]]] = []
    owner_only = rec["type"] == EventType.delivery_updated
    async with sessionmaker()() as s:
        for ch in rec["audiences"]:
            kind, _, raw = ch.partition(":")
            try:
                target = uuid.UUID(raw)
            except ValueError:
                continue
            if kind == "shop":
                shop = await s.get(Shop, target)
                if shop is None or shop.route_id != rec["route_id"] or shop.distributor_id != rec["distributor_id"]:
                    continue
                users = (await s.exec(
                    select(AppUser).join(UserScope, UserScope.user_id == AppUser.id)
                    .where(UserScope.shop_id == shop.id, AppUser.distributor_id == shop.distributor_id,
                           # A count waits for the owner's own tap (task 26): helpers are not asked.
                           AppUser.role.in_([Role.shop_owner] if owner_only else [Role.shop_owner, Role.helper]),
                           AppUser.helper_org.is_(None),
                           AppUser.disabled_at.is_(None)))).all()
                viewers = [Viewer(Audience.shop, ch, u.id, shop.route_id, shop.id) for u in users]
                app = "shop"
            elif kind == "delivery" and rec["type"] == EventType.delivery_updated:
                continue  # the driver made the count: no push about it
            elif kind == "delivery":
                route = await s.get(Route, target)
                if route is None or route.id != rec["route_id"] or route.distributor_id != rec["distributor_id"]:
                    continue
                users = (await s.exec(
                    select(AppUser).join(UserScope, UserScope.user_id == AppUser.id)
                    .where(UserScope.route_id == route.id, AppUser.distributor_id == route.distributor_id,
                           AppUser.role == Role.delivery_partner, AppUser.disabled_at.is_(None)))).all()
                viewers = [Viewer(Audience.driver, ch, u.id, route.id) for u in users]
                app = "delivery"
            else:
                continue  # the dashboard is web: no FCM
            if not viewers:
                continue
            tokens = (await s.exec(select(DeviceToken).where(
                DeviceToken.user_id.in_([v.user_id for v in viewers]), DeviceToken.app == app))).all()
            by_user: dict[uuid.UUID, list[DeviceToken]] = {}
            for t in tokens:
                by_user.setdefault(t.user_id, []).append(t)
            out += [(v, by_user[v.user_id]) for v in viewers if v.user_id in by_user]
    return out


def pushes_for(rec: dict[str, Any], targets: list[tuple[Viewer, list[DeviceToken]]]) -> list[Push]:
    pushes = []
    for v, tokens in targets:
        if project(rec, v) is None:
            continue  # the same rule as the sockets: if this viewer may not see it, no push either
        data = push_data(rec, v)
        collapse = f"route-{v.route_id}" if rec["type"] == EventType.route_updated else None
        pushes += [Push(t.token, data, collapse) for t in tokens]
    return pushes


class PushDispatcher:
    def __init__(self, broker: Broker, sender: PushSender) -> None:
        self.sender = sender
        self.broker = broker
        self.sub = self._subscribe()
        self._closing = False

    def _subscribe(self) -> Any:
        return self.broker.subscribe(None, maxsize=QUEUE, types=PUSH_TYPES)

    async def run(self) -> None:
        while True:
            rec = await self.sub.next()
            if rec is None:
                if self._closing:
                    return
                # Overflow (FCM slow during a burst): pushes in the gap are lost (they are hints; the sockets and
                # replay still carry the events). Start listening again rather than stopping for good.
                log.warning("push queue %s; pushes were dropped, listening again", self.sub.reason)
                self.sub.close()
                self.sub = self._subscribe()
                continue
            if rec == "idle":
                continue
            try:
                await self.dispatch(rec)
            except Exception:  # noqa: BLE001  a failed push must never stop the next one
                log.exception("push failed for %s seq %s", rec["type"], rec["seq"])

    async def dispatch(self, rec: dict[str, Any]) -> int:
        if not pushable(rec):
            return 0
        pushes = pushes_for(rec, await recipients(rec))
        if not pushes:
            return 0
        dead = await asyncio.to_thread(self.sender.send, pushes)
        if dead:
            async with sessionmaker()() as s:
                await s.exec(delete(DeviceToken).where(DeviceToken.token.in_(dead)))
                await s.commit()
        return len(pushes)

    def close(self) -> None:
        self._closing = True
        self.sub.close()
