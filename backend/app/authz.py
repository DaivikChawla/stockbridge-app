"""Who is calling, and what they can reach.

Order of checks on every request (ARCHITECTURE §8.1, §9):
1. the token is valid, and the user still exists, is enabled and has the same role and distributor;
2. the session is bound to that distributor (tenant guard in app/db.py);
3. scope comes from user_scope rows, read now, never from the token;
4. anything outside the tenant or the scope is 404 (ids can't be probed); a visible resource the role
   may not act on is 403.
"""
from __future__ import annotations

import uuid
from dataclasses import dataclass

import jwt
from fastapi import Depends
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlmodel import select
from sqlmodel.ext.asyncio.session import AsyncSession

from app.db import bind_tenant, get_session
from app.errors import forbidden, not_found, unauthorized
from app.models.enums import Role
from app.models.tables import AppUser, Route, Shop, UserScope
from app.security import read_token

bearer = HTTPBearer(auto_error=False, description="JWT from POST /v1/auth/otp/verify")

ADMIN = Role.distributor_admin
ACCOUNTANT = Role.accountant
OWNER = Role.shop_owner
HELPER = Role.helper
DRIVER = Role.delivery_partner
OFFICE = (ADMIN, ACCOUNTANT)
SHOP_ROLES = (OWNER, HELPER)


@dataclass
class Principal:
    user: AppUser
    shop_ids: frozenset[uuid.UUID]
    route_ids: frozenset[uuid.UUID]
    session: AsyncSession

    @property
    def id(self) -> uuid.UUID:
        return self.user.id

    @property
    def role(self) -> Role:
        return Role(self.user.role)

    @property
    def distributor_id(self) -> uuid.UUID:
        return self.user.distributor_id

    @property
    def is_cafe_helper(self) -> bool:
        """A JanAI Café helper: onboarding and stock counts for assigned shops only."""
        return self.role == HELPER and bool(self.user.helper_org)

    @property
    def reads_bill_lines(self) -> bool:
        """Only the shop's own owner and counter helpers ever see its bills (§8.1)."""
        return self.role == OWNER or (self.role == HELPER and not self.is_cafe_helper)

    def require(self, *roles: Role) -> None:
        if self.role not in roles:
            raise forbidden()


async def principal(creds: HTTPAuthorizationCredentials | None = Depends(bearer),
                    session: AsyncSession = Depends(get_session)) -> Principal:
    if creds is None or creds.scheme.lower() != "bearer":
        raise unauthorized()
    return await load_principal(session, creds.credentials)


async def load_principal(session: AsyncSession, token: str) -> Principal:
    """Check a token against the database and bind the session to the user's tenant. Used by REST (above) and
    by the live streams, which open their own short sessions (app/realtime/stream.py)."""
    try:
        claims = read_token(token)
        user_id = uuid.UUID(claims["sub"])
        distributor_id = uuid.UUID(claims["distributor_id"])
    except (jwt.PyJWTError, ValueError, KeyError, TypeError):
        raise unauthorized("token_invalid") from None
    user = await session.get(AppUser, user_id, populate_existing=True)
    # Role and tenant come from the database, so a demotion or a disabled account takes effect at once.
    if (user is None or user.disabled_at is not None or user.distributor_id != distributor_id
            or user.role != claims.get("role")):
        raise unauthorized("token_revoked")
    bind_tenant(session, user.distributor_id)
    rows = (await session.exec(select(UserScope).where(UserScope.user_id == user.id))).all()
    return Principal(user=user, session=session,
                     shop_ids=frozenset(r.shop_id for r in rows if r.shop_id),
                     route_ids=frozenset(r.route_id for r in rows if r.route_id))


def sees_shop(p: Principal, shop: Shop) -> bool:
    if p.role in OFFICE:
        return True
    if p.role == DRIVER:
        return shop.route_id in p.route_ids
    return shop.id in p.shop_ids


async def get_shop(p: Principal, shop_id: uuid.UUID, *roles: Role) -> Shop:
    """The shop if the caller can see it (else 404) and their role may do this (else 403)."""
    shop = await p.session.get(Shop, shop_id)
    if shop is None or shop.distributor_id != p.distributor_id or not sees_shop(p, shop):
        raise not_found("shop")
    if roles and p.role not in roles:
        raise forbidden()
    return shop


async def get_route(p: Principal, route_id: uuid.UUID) -> Route:
    route = await p.session.get(Route, route_id)
    if route is None or route.distributor_id != p.distributor_id:
        raise not_found("route")
    if p.role in OFFICE or (p.role == DRIVER and route.id in p.route_ids):
        return route
    raise not_found("route")


# The namespace of the stand-in lot id a shop sees for another shop's lot (minimal data, task 24b).
LOT_STAND_IN = uuid.UUID("5f1c2e0a-24b0-4d6e-9a3c-7b8e1d2f4a60")


def lot_stand_in(holder_id: uuid.UUID) -> uuid.UUID:
    """A stable id in place of another shop's lot, per request or document, so it can't be matched across them."""
    return uuid.uuid5(LOT_STAND_IN, str(holder_id))
