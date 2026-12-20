"""Phone + OTP sign-in. The OTP is simulated in demo mode: a fixed code, and the apps show "Simulated OTP"."""
from __future__ import annotations

import hashlib
import hmac
import secrets
import time
import uuid
from collections import defaultdict, deque
from collections.abc import Callable

from fastapi import APIRouter, Depends, Request, status
from sqlmodel import select
from sqlmodel.ext.asyncio.session import AsyncSession

from app.authz import OFFICE, Principal, principal
from app.config import get_settings
from app.db import bind_tenant, get_session
from app.errors import ApiError, responses, unauthorized
from app.limits import RateLimit
from app.models.tables import AppUser, Distributor, Route, Shop, UserScope
from app.schemas import (
    DistributorBrief,
    Me,
    OtpRequest,
    OtpRequested,
    OtpVerify,
    RouteBrief,
    SessionOut,
    ShopBrief,
    UserOut,
)
from app.security import issue_token, new_session_id

router = APIRouter(prefix="/v1", tags=["auth"])

# Small in-process limiter per phone: 5 code requests and 5 wrong codes per 10 minutes. One API instance (ADR-010).
_WINDOW_S, _MAX = 600, 5
_OTP_TTL_S = 300
_sent: dict[str, deque[float]] = defaultdict(deque)
_failed: dict[str, deque[float]] = defaultdict(deque)
# In-memory single-use WhatsApp OTPs keyed by phone: (HMAC-SHA256 digest, monotonic expiry).
_otps: dict[str, tuple[str, float]] = {}
# p88: each map keyed by a typed phone holds at most this many phones (the oldest go first), and one client address
# may ask for 30 codes in 10 minutes: plenty for a team's phones behind one Wi-Fi, too few to spray numbers.
MAX_PHONES = 10_000
_by_address = RateLimit(30, 600.0)


def _client_address(request: Request) -> str:
    forwarded = request.headers.get("x-forwarded-for", "")
    first = forwarded.split(",")[0].strip()
    return first or (request.client.host if request.client else "unknown")


def _make_room(bucket: dict, phone: str, oldest: Callable[[str], float]) -> None:
    """Drop the oldest phone when a new one would pass MAX_PHONES."""
    while phone not in bucket and len(bucket) >= MAX_PHONES:
        del bucket[min(bucket, key=oldest)]


def _otp_digest(secret: str, phone: str, code: str) -> str:
    return hmac.new(secret.encode(), f"{phone}:{code}".encode(), hashlib.sha256).hexdigest()


def _prune_otps(now: float) -> None:
    for key in [k for k, (_, exp) in _otps.items() if exp <= now]:
        del _otps[key]


def _consume_whatsapp_otp(secret: str, phone: str, code: str) -> bool:
    now = time.monotonic()
    _prune_otps(now)
    entry = _otps.get(phone)
    if entry is None:
        return False
    digest, _ = entry
    if hmac.compare_digest(digest, _otp_digest(secret, phone, code)):
        del _otps[phone]
        return True
    return False


def _rate_limit(phone: str, bucket: dict[str, deque[float]] | None = None, record: bool = True) -> None:
    bucket = _sent if bucket is None else bucket
    now = time.monotonic()
    for key in [k for k, q in bucket.items() if not q or now - q[-1] > _WINDOW_S]:
        del bucket[key]  # drop idle phones so the map can't grow without bound
    _make_room(bucket, phone, lambda k: bucket[k][-1] if bucket[k] else 0.0)
    q = bucket[phone]
    while q and now - q[0] > _WINDOW_S:
        q.popleft()
    if len(q) >= _MAX:
        raise ApiError(429, "too_many_requests", "Too many codes asked for", "Wait a few minutes and try again.",
                       headers={"Retry-After": str(int(_WINDOW_S - (now - q[0])) + 1)})
    if record:
        q.append(now)


def otp_recipient(phone: str, demo_to: str, *, is_registered_real_user: bool) -> str:
    """Send OTP directly to registered non-demo users; route demo/unknown phones to demo_to."""
    if is_registered_real_user and not phone.startswith("+9190000"):
        return phone
    return demo_to


@router.post("/auth/otp/request", status_code=status.HTTP_202_ACCEPTED, response_model=OtpRequested,
             operation_id="request_otp", responses=responses(422, 429, 501))
async def request_otp(body: OtpRequest, request: Request,
                      session: AsyncSession = Depends(get_session)) -> OtpRequested:
    """Send a code. The answer is the same whether or not the phone is registered."""
    from messaging.whatsapp import OutboundMessage, is_live, sender

    s = get_settings()
    if not s.demo_mode:
        raise ApiError(501, "otp_provider_missing", "SMS sign-in is not set up", "Only demo mode is available.")
    _by_address.hit(_client_address(request))
    _rate_limit(body.phone)
    if s.whatsapp_otp_enabled and is_live():
        # p88: a WhatsApp message goes out only for a phone with an active account; the answer looks the same.
        user = (await session.exec(select(AppUser).where(AppUser.phone == body.phone))).first()
        if user is None or user.disabled_at is not None:
            return OtpRequested(simulated=False, label="WhatsApp OTP")
        # p94: a real registered user gets the code on their own WhatsApp; seeded demo phones still go to demo_to.
        target = otp_recipient(body.phone, s.whatsapp_demo_to, is_registered_real_user=True)
        if not target:
            return OtpRequested(simulated=False, label="WhatsApp OTP")
        code = f"{secrets.randbelow(1_000_000):06d}"
        now = time.monotonic()
        _prune_otps(now)
        _make_room(_otps, body.phone, lambda k: _otps[k][1])
        _otps[body.phone] = (_otp_digest(s.jwt_secret, body.phone, code), now + _OTP_TTL_S)
        res = sender().send(OutboundMessage(
            shop_id=uuid.UUID(int=0),
            request_id=None,
            key="auth.otp",
            locale="en",
            text=f"Your Stockbridge login code is {code}. It expires in 5 minutes.",
            reason="otp",
            to=target,
        ))
        return OtpRequested(simulated=res.simulated, label="WhatsApp OTP" if not res.simulated else res.label)
    return OtpRequested(simulated=True, label="Simulated OTP")


def user_out(u: AppUser) -> UserOut:
    return UserOut(id=u.id, phone=u.phone, name=u.name, role=u.role, helper_org=u.helper_org, locale=u.locale,
                   disabled=u.disabled_at is not None)


async def build_me(session: AsyncSession, user: AppUser, shop_ids: frozenset, route_ids: frozenset) -> Me:
    dist = await session.get(Distributor, user.distributor_id)
    assert dist is not None
    if user.role in OFFICE:
        shops = (await session.exec(select(Shop).order_by(Shop.name))).all()
        routes = (await session.exec(select(Route).order_by(Route.name))).all()
    else:
        shops = (await session.exec(select(Shop).where(Shop.id.in_(shop_ids)).order_by(Shop.name))).all() \
            if shop_ids else []
        routes = (await session.exec(select(Route).where(Route.id.in_(route_ids)).order_by(Route.name))).all() \
            if route_ids else []
    return Me(user=user_out(user),
              distributor=DistributorBrief(id=dist.id, name=dist.name, synthetic=dist.is_synthetic),
              shops=[ShopBrief.model_validate(s) for s in shops],
              routes=[RouteBrief.model_validate(r) for r in routes])


@router.post("/auth/otp/verify", response_model=SessionOut, operation_id="verify_otp",
             responses=responses(401, 422, 429, 501))
async def verify_otp(body: OtpVerify, session: AsyncSession = Depends(get_session)) -> SessionOut:
    s = get_settings()
    if not s.demo_mode:
        raise ApiError(501, "otp_provider_missing", "SMS sign-in is not set up", "Only demo mode is available.")
    _rate_limit(body.phone, _failed, record=False)  # 429 after 5 wrong codes in 10 minutes
    user = (await session.exec(select(AppUser).where(AppUser.phone == body.phone))).first()
    used_wa = _consume_whatsapp_otp(s.jwt_secret, body.phone, body.code) if user is not None else False
    valid_demo = s.demo_mode and body.code == s.demo_otp
    if user is None or user.disabled_at is not None or not (used_wa or valid_demo):
        _failed[body.phone].append(time.monotonic())
        raise unauthorized("otp_invalid", "That code didn't work.")
    bind_tenant(session, user.distributor_id)
    rows = (await session.exec(select(UserScope).where(UserScope.user_id == user.id))).all()
    me = await build_me(session, user, frozenset(r.shop_id for r in rows if r.shop_id),
                        frozenset(r.route_id for r in rows if r.route_id))
    sid = new_session_id()
    token, exp = issue_token(user.id, user.distributor_id, user.role, sid)
    return SessionOut(token=token, expires_at=exp, simulated_otp=not used_wa, me=me, session_id=sid)


@router.get("/me", response_model=Me, tags=["me"], operation_id="get_me", responses=responses(401))
async def get_me(p: Principal = Depends(principal)) -> Me:
    """The signed-in user and the shops and routes they can reach right now."""
    return await build_me(p.session, p.user, p.shop_ids, p.route_ids)
