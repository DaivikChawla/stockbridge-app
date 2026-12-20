"""Distributor, routes, shops and users."""
from __future__ import annotations

import uuid

from fastapi import APIRouter, Depends, Request, status
from sqlalchemy import delete
from sqlalchemy.exc import IntegrityError
from sqlmodel import select

from app.api.auth import user_out
from app.authz import ADMIN, DRIVER, HELPER, OFFICE, OWNER, SHOP_ROLES, Principal, get_route, get_shop, principal
from app.config import get_settings
from app.errors import ApiError, forbidden, not_found, responses
from app.models.base import utcnow
from app.models.enums import ConsentKind, Role
from app.models.tables import AppUser, Consent, Distributor, Route, Shop, UserScope
from app.schemas import (
    DistributorOut,
    DistributorUpdate,
    Policy,
    RouteOut,
    ShopCreate,
    ShopOut,
    ShopSetup,
    ShopUpdate,
    UserCreate,
    UserDetail,
    UserUpdate,
)
from app.seed.load import seeded_user_ids
from app.writes import (
    IdempotencyKey,
    IdempotentReplay,
    audit,
    begin_idempotent,
    body_hash,
    commit_idempotent,
    replay_after_clash,
    stored_response,
)

router = APIRouter(prefix="/v1")


# ---------------------------------------------------------------- distributor


def distributor_out(d: Distributor) -> DistributorOut:
    return DistributorOut(id=d.id, name=d.name, city=d.city, gstin=d.gstin, policy=Policy(**d.policy),
                          synthetic=d.is_synthetic)


@router.get("/distributor", response_model=DistributorOut, tags=["distributor"], operation_id="get_distributor",
            responses=responses(401, 403))
async def get_distributor(p: Principal = Depends(principal)) -> DistributorOut:
    p.require(*OFFICE)
    d = await p.session.get(Distributor, p.distributor_id)
    assert d is not None
    return distributor_out(d)


@router.patch("/distributor", response_model=DistributorOut, tags=["distributor"],
              operation_id="update_distributor", responses=responses(401, 403, 422))
async def update_distributor(request: Request, body: DistributorUpdate, idempotency_key: IdempotencyKey = None,
                             p: Principal = Depends(principal)) -> DistributorOut:
    """Change the twin policy (return window, minimum sell days, clearance discount…)."""
    p.require(ADMIN)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))
    d = await p.session.get(Distributor, p.distributor_id)
    assert d is not None
    d.policy = body.policy.model_dump()
    d.version += 1
    d.updated_at = utcnow()
    audit(p.session, d.id, p.id, "distributor.policy_changed", "distributor", d.id, d.policy)
    out = distributor_out(d)
    await commit_idempotent(p, idem, out, status.HTTP_200_OK)
    return out


# ---------------------------------------------------------------- routes


@router.get("/routes", response_model=list[RouteOut], tags=["routes"], operation_id="list_routes",
            responses=responses(401, 403))
async def list_routes(p: Principal = Depends(principal)) -> list[Route]:
    """Office roles see every route; a delivery partner sees the routes they drive."""
    if p.role in OFFICE:
        q = select(Route)
    elif p.role == DRIVER:
        q = select(Route).where(Route.id.in_(p.route_ids or [uuid.UUID(int=0)]))
    else:
        raise forbidden()
    return list((await p.session.exec(q.where(Route.distributor_id == p.distributor_id).order_by(Route.name))).all())


@router.get("/routes/{route_id}", response_model=RouteOut, tags=["routes"], operation_id="get_route",
            responses=responses(401, 404))
async def read_route(route_id: uuid.UUID, p: Principal = Depends(principal)) -> Route:
    return await get_route(p, route_id)


# ---------------------------------------------------------------- shops


def shop_out(s: Shop) -> ShopOut:
    return ShopOut(
        id=s.id, route_id=s.route_id, name=s.name, shop_type=s.shop_type, address=s.address, lat=s.lat, lng=s.lng,
        languages=s.languages, weekly_budget_paise=s.weekly_budget_paise,
        spent_this_week_paise=s.spent_this_week_paise,
        budget_left_paise=max(0, s.weekly_budget_paise - s.spent_this_week_paise), onboarded_at=s.onboarded_at)


@router.get("/shops", response_model=list[ShopOut], tags=["shops"], operation_id="list_shops",
            responses=responses(401, 403))
async def list_shops(route_id: uuid.UUID | None = None, p: Principal = Depends(principal)) -> list[ShopOut]:
    """Office roles see every shop; owners and helpers see their assigned shops. Drivers get stops (prompt 13)."""
    q = select(Shop).where(Shop.distributor_id == p.distributor_id)
    if p.role in SHOP_ROLES:
        q = q.where(Shop.id.in_(p.shop_ids or [uuid.UUID(int=0)]))
    elif p.role not in OFFICE:
        raise forbidden()
    if route_id is not None:
        q = q.where(Shop.route_id == route_id)
    return [shop_out(s) for s in (await p.session.exec(q.order_by(Shop.name))).all()]


@router.get("/shops/{shop_id}", response_model=ShopOut, tags=["shops"], operation_id="get_shop",
            responses=responses(401, 403, 404))
async def read_shop(shop_id: uuid.UUID, p: Principal = Depends(principal)) -> ShopOut:
    return shop_out(await get_shop(p, shop_id, *OFFICE, *SHOP_ROLES))


@router.post("/shops", response_model=ShopOut, status_code=status.HTTP_201_CREATED, tags=["shops"],
             operation_id="create_shop", responses=responses(401, 403, 404, 422))
async def create_shop(request: Request, body: ShopCreate, idempotency_key: IdempotencyKey = None,
                      p: Principal = Depends(principal)) -> ShopOut:
    p.require(ADMIN)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))
    await get_route(p, body.route_id)
    shop = Shop(distributor_id=p.distributor_id, **body.model_dump())
    p.session.add(shop)
    audit(p.session, p.distributor_id, p.id, "shop.created", "shop", shop.id, {"name": shop.name})
    await p.session.flush()
    out = shop_out(shop)
    await commit_idempotent(p, idem, out, status.HTTP_201_CREATED)
    return out


@router.patch("/shops/{shop_id}", response_model=ShopOut, tags=["shops"], operation_id="update_shop",
              responses=responses(401, 403, 404, 422))
async def update_shop(request: Request, shop_id: uuid.UUID, body: ShopUpdate, idempotency_key: IdempotencyKey = None,
                      p: Principal = Depends(principal)) -> ShopOut:
    shop = await get_shop(p, shop_id, ADMIN)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json(exclude_unset=True)))
    for k, v in body.model_dump(exclude_unset=True).items():
        if v is None:
            raise ApiError(422, "validation_error", "Check the request", f"{k} can't be null")
        setattr(shop, k, v)
    shop.version += 1
    shop.updated_at = utcnow()
    await p.session.flush()
    out = shop_out(shop)
    await commit_idempotent(p, idem, out, status.HTTP_200_OK)
    return out


@router.post("/shops/{shop_id}/setup", response_model=ShopOut, tags=["shops"], operation_id="complete_shop_setup",
             responses=responses(401, 403, 404, 409, 422))
async def complete_shop_setup(request: Request, shop_id: uuid.UUID, body: ShopSetup,
                              idempotency_key: IdempotencyKey = None, p: Principal = Depends(principal)) -> ShopOut:
    """Onboarding from the shop app (journey h): the weekly reorder budget, set by the owner, or by a JanAI Café helper
    assigned to the shop, once, to finish onboarding. The first call marks the shop onboarded and records the helper
    who assisted. After that only the owner changes the budget. Needs the shop's live data_use consent (409
    `consent_required`). Office roles use `PATCH /shops/{id}`."""
    shop = await get_shop(p, shop_id, OWNER, HELPER)
    if p.role == HELPER and not p.is_cafe_helper:
        raise forbidden("Only the owner or a JanAI Café helper can set up the shop.")
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))
    # Lock the row: reorders spend the budget with a conditional update on the same row.
    await p.session.refresh(shop, with_for_update=True)
    # A retry of this same request may have waited on the lock while the first one committed: answer it with the
    # first one's response, not a 403 for "already set up".
    if idem is not None and (stored := await stored_response(p, idem)) is not None:
        raise IdempotentReplay(stored)
    if p.role == HELPER and shop.onboarded_at is not None:
        raise forbidden("This shop is already set up. The owner changes the budget from the shop app.")
    data_use = (await p.session.exec(select(Consent).where(
        Consent.shop_id == shop.id, Consent.distributor_id == p.distributor_id,
        Consent.kind == ConsentKind.data_use, Consent.revoked_at.is_(None)))).first()
    if data_use is None:
        raise ApiError(409, "consent_required", "The owner has not agreed to data use yet",
                       "Record the owner's data_use consent first.")
    shop.weekly_budget_paise = body.weekly_budget_paise
    first = shop.onboarded_at is None
    if first:
        shop.onboarded_at = utcnow()
        if p.role == HELPER:
            shop.assisted_by_user_id = p.id
    shop.version += 1
    shop.updated_at = utcnow()
    audit(p.session, p.distributor_id, p.id, "shop.setup", "shop", shop.id,
          {"weekly_budget_paise": body.weekly_budget_paise, "first": first, "assisted": p.role == HELPER})
    await p.session.flush()
    out = shop_out(shop)
    await commit_idempotent(p, idem, out, status.HTTP_200_OK)
    return out


# ---------------------------------------------------------------- users


async def _scopes(p: Principal, user_id: uuid.UUID) -> tuple[list[uuid.UUID], list[uuid.UUID]]:
    rows = (await p.session.exec(select(UserScope).where(UserScope.user_id == user_id))).all()
    return [r.shop_id for r in rows if r.shop_id], [r.route_id for r in rows if r.route_id]


async def _detail(p: Principal, u: AppUser) -> UserDetail:
    shops, routes = await _scopes(p, u.id)
    return UserDetail(**user_out(u).model_dump(), shop_ids=shops, route_ids=routes)


def _check_scope_shape(role: Role, shop_ids: list, route_ids: list) -> None:
    if role in (Role.shop_owner, Role.helper) and route_ids:
        raise ApiError(422, "scope_invalid", "Owners and helpers are assigned to shops, not routes")
    if role == Role.delivery_partner and shop_ids:
        raise ApiError(422, "scope_invalid", "Delivery partners are assigned to routes, not shops")
    if role in (Role.distributor_admin, Role.accountant) and (shop_ids or route_ids):
        raise ApiError(422, "scope_invalid", "Office roles see the whole distributor; don't assign shops or routes")


async def _set_scopes(p: Principal, user_id: uuid.UUID, shop_ids: list | None, route_ids: list | None) -> None:
    for sid in shop_ids or []:
        await get_shop(p, sid)
    for rid in route_ids or []:
        await get_route(p, rid)
    if shop_ids is not None:
        await p.session.exec(delete(UserScope).where(UserScope.distributor_id == p.distributor_id,
                                                   UserScope.user_id == user_id, UserScope.shop_id.is_not(None)))
        for sid in dict.fromkeys(shop_ids):
            p.session.add(UserScope(distributor_id=p.distributor_id, user_id=user_id, shop_id=sid))
    if route_ids is not None:
        await p.session.exec(delete(UserScope).where(UserScope.distributor_id == p.distributor_id,
                                                   UserScope.user_id == user_id, UserScope.route_id.is_not(None)))
        for rid in dict.fromkeys(route_ids):
            p.session.add(UserScope(distributor_id=p.distributor_id, user_id=user_id, route_id=rid))


@router.get("/users", response_model=list[UserDetail], tags=["users"], operation_id="list_users",
            responses=responses(401, 403))
async def list_users(p: Principal = Depends(principal)) -> list[UserDetail]:
    p.require(ADMIN)
    users = (await p.session.exec(select(AppUser).where(AppUser.distributor_id == p.distributor_id)
                                  .order_by(AppUser.name))).all()
    scopes: dict[uuid.UUID, list[UserScope]] = {}
    for r in (await p.session.exec(select(UserScope).where(UserScope.distributor_id == p.distributor_id))).all():
        scopes.setdefault(r.user_id, []).append(r)  # one read for everyone, not one per person
    return [UserDetail(**user_out(u).model_dump(), shop_ids=[r.shop_id for r in scopes.get(u.id, []) if r.shop_id],
                       route_ids=[r.route_id for r in scopes.get(u.id, []) if r.route_id]) for u in users]


@router.post("/users", response_model=UserDetail, status_code=status.HTTP_201_CREATED, tags=["users"],
             operation_id="create_user", responses=responses(401, 403, 404, 409, 422))
async def create_user(request: Request, body: UserCreate, idempotency_key: IdempotencyKey = None,
                      p: Principal = Depends(principal)) -> UserDetail:
    p.require(ADMIN)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))
    _check_scope_shape(body.role, body.shop_ids, body.route_ids)
    user = AppUser(distributor_id=p.distributor_id, phone=body.phone, name=body.name, role=body.role,
                   helper_org=body.helper_org, locale=body.locale)
    p.session.add(user)
    try:
        await p.session.flush()
    except IntegrityError:
        await p.session.rollback()
        await replay_after_clash(p, idem)
        raise ApiError(409, "phone_taken", "This phone number already has an account") from None
    await _set_scopes(p, user.id, body.shop_ids, body.route_ids)
    audit(p.session, p.distributor_id, p.id, "user.created", "app_user", user.id, {"role": body.role})
    await p.session.flush()
    out = await _detail(p, user)
    await commit_idempotent(p, idem, out, status.HTTP_201_CREATED)
    return out


@router.patch("/users/{user_id}", response_model=UserDetail, tags=["users"], operation_id="update_user",
              responses=responses(401, 403, 404, 422))
async def update_user(request: Request, user_id: uuid.UUID, body: UserUpdate, idempotency_key: IdempotencyKey = None,
                      p: Principal = Depends(principal)) -> UserDetail:
    """Role, scope or a disabled account take effect at once: the user's live streams end and must reconnect."""
    p.require(ADMIN)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json(exclude_unset=True)))
    user = await p.session.get(AppUser, user_id)
    if user is None or user.distributor_id != p.distributor_id:
        raise not_found("user")
    data = body.model_dump(exclude_unset=True)
    if (get_settings().demo_lock_seeded_users and user.id in seeded_user_ids()
            and any(k in data for k in ("role", "disabled", "shop_ids", "route_ids"))):
        # p88 (off unless set): the demo's own accounts keep their role, shops and access, so a stray edit on the
        # dashboard can't lock a phone out mid-demo. Name and language stay editable.
        raise ApiError(409, "seeded_user_locked", "This demo account is locked", "Its role and access can't change.")
    for k in ("name", "role", "locale", "disabled", "shop_ids", "route_ids"):
        if k in data and data[k] is None:
            raise ApiError(422, "validation_error", "Check the request", f"{k} can't be null")
    if user.id == p.id and (data.get("disabled") or data.get("role", ADMIN) != ADMIN):
        raise ApiError(422, "self_lockout", "You can't disable or demote yourself")
    role = Role(data.get("role", user.role))
    cur_shops, cur_routes = await _scopes(p, user.id)
    _check_scope_shape(role, data.get("shop_ids", cur_shops) or [], data.get("route_ids", cur_routes) or [])
    for k in ("name", "role", "helper_org", "locale"):
        if k in data:
            if data[k] is None and k != "helper_org":
                raise ApiError(422, "validation_error", "Check the request", f"{k} can't be null")
            setattr(user, k, data[k])
    if "disabled" in data:
        user.disabled_at = utcnow() if data["disabled"] else None
    await _set_scopes(p, user.id, data.get("shop_ids"), data.get("route_ids"))
    user.version += 1
    user.updated_at = utcnow()
    audit(p.session, p.distributor_id, p.id, "user.updated", "app_user", user.id,
          {k: v for k, v in data.items() if k != "name"})
    await p.session.flush()
    out = await _detail(p, user)
    await commit_idempotent(p, idem, out, status.HTTP_200_OK)
    request.app.state.broker.evict(user_id=user.id)
    return out
