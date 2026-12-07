"""Phone + OTP sign-in. The OTP is simulated in demo mode: a fixed code, and the apps show "Simulated OTP"."""
from __future__ import annotations

import time
from collections import defaultdict, deque

from fastapi import APIRouter, Depends, status
from sqlmodel import select
from sqlmodel.ext.asyncio.session import AsyncSession

from app.authz import OFFICE, Principal, principal
from app.config import get_settings
from app.db import bind_tenant, get_session
from app.errors import ApiError, responses, unauthorized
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
_sent: dict[str, deque[float]] = defaultdict(deque)
_failed: dict[str, deque[float]] = defaultdict(deque)


def _rate_limit(phone: str, bucket: dict[str, deque[float]] | None = None, record: bool = True) -> None:
    bucket = _sent if bucket is None else bucket
    now = time.monotonic()
    for key in [k for k, q in bucket.items() if not q or now - q[-1] > _WINDOW_S]:
        del bucket[key]  # drop idle phones so the map can't grow without bound
    q = bucket[phone]
    while q and now - q[0] > _WINDOW_S:
        q.popleft()
    if len(q) >= _MAX:
        raise ApiError(429, "too_many_requests", "Too many codes asked for", "Wait a few minutes and try again.",
                       headers={"Retry-After": str(int(_WINDOW_S - (now - q[0])) + 1)})
    if record:
        q.append(now)


@router.post("/auth/otp/request", status_code=status.HTTP_202_ACCEPTED, response_model=OtpRequested,
             operation_id="request_otp", responses=responses(422, 429, 501))
async def request_otp(body: OtpRequest) -> OtpRequested:
    """Send a code. The answer is the same whether or not the phone is registered."""
    s = get_settings()
    if not s.demo_mode:
        raise ApiError(501, "otp_provider_missing", "SMS sign-in is not set up", "Only demo mode is available.")
    _rate_limit(body.phone)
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
    if user is None or user.disabled_at is not None or body.code != s.demo_otp:
        _failed[body.phone].append(time.monotonic())
        raise unauthorized("otp_invalid", "That code didn't work.")
    bind_tenant(session, user.distributor_id)
    rows = (await session.exec(select(UserScope).where(UserScope.user_id == user.id))).all()
    me = await build_me(session, user, frozenset(r.shop_id for r in rows if r.shop_id),
                        frozenset(r.route_id for r in rows if r.route_id))
    sid = new_session_id()
    token, exp = issue_token(user.id, user.distributor_id, user.role, sid)
    return SessionOut(token=token, expires_at=exp, simulated_otp=True, me=me, session_id=sid)


@router.get("/me", response_model=Me, tags=["me"], operation_id="get_me", responses=responses(401))
async def get_me(p: Principal = Depends(principal)) -> Me:
    """The signed-in user and the shops and routes they can reach right now."""
    return await build_me(p.session, p.user, p.shop_ids, p.route_ids)
