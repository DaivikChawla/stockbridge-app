"""Consent records: grant and revoke, with timestamps (ARCHITECTURE §8.3).

One row per grant; revoking sets revoked_at; a new grant is a new row. Grants and revokes are audited.
"""
from __future__ import annotations

import uuid

from fastapi import APIRouter, Depends, Request, Response, status
from sqlmodel import select

from app.authz import ADMIN, HELPER, OWNER, Principal, get_shop, principal
from app.errors import ApiError, forbidden, not_found, responses
from app.models.base import utcnow
from app.models.enums import ConsentKind, Role
from app.models.tables import AppUser, Consent, Route, Shop, UserScope
from app.schemas import ConsentGrant, ConsentOut, ConsentStatus
from app.writes import EventDraft, IdempotencyKey, audit, begin_idempotent, body_hash, route_write

router = APIRouter(prefix="/v1", tags=["consents"])


def consent_out(c: Consent) -> ConsentOut:
    return ConsentOut(id=c.id, shop_id=c.shop_id, user_id=c.user_id, kind=c.kind, text_version=c.text_version,
                      locale=c.locale, granted_at=c.granted_at, revoked_at=c.revoked_at,
                      assisted_by_user_id=c.assisted_by_user_id, live=c.revoked_at is None)


@router.get("/shops/{shop_id}/consents", response_model=list[ConsentOut], operation_id="list_consents",
            responses=responses(401, 403, 404))
async def list_consents(shop_id: uuid.UUID, p: Principal = Depends(principal)) -> list[ConsentOut]:
    """The full history for the shop's own users. A JanAI Café helper sees only the grants they witnessed."""
    shop = await get_shop(p, shop_id, OWNER, HELPER)
    q = select(Consent).where(Consent.shop_id == shop.id, Consent.distributor_id == p.distributor_id)
    if p.is_cafe_helper:
        q = q.where(Consent.assisted_by_user_id == p.id)
    return [consent_out(c) for c in (await p.session.exec(q.order_by(Consent.granted_at))).all()]


@router.get("/shops/{shop_id}/consent-status", response_model=list[ConsentStatus], operation_id="get_consent_status",
            responses=responses(401, 403, 404))
async def consent_status(shop_id: uuid.UUID, p: Principal = Depends(principal)) -> list[ConsentStatus]:
    """Distributor view: whether each kind is live, nothing more."""
    shop = await get_shop(p, shop_id, ADMIN, OWNER, HELPER)
    live = {c.kind: c for c in (await p.session.exec(select(Consent).where(
        Consent.shop_id == shop.id, Consent.distributor_id == p.distributor_id, Consent.revoked_at.is_(None)))).all()}
    return [ConsentStatus(kind=k, live=k.value in live, since=live[k.value].granted_at if k.value in live else None)
            for k in ConsentKind]


async def _owner_of(p: Principal, shop_id: uuid.UUID) -> AppUser | None:
    return (await p.session.exec(
        select(AppUser).join(UserScope, UserScope.user_id == AppUser.id)
        .where(UserScope.shop_id == shop_id, AppUser.role == Role.shop_owner, AppUser.disabled_at.is_(None))
        .order_by(AppUser.created_at))).first()


async def _same_route(p: Principal, shop: Shop, route: Route) -> None:
    """The shop may have moved route while this request waited for the lock: its event must not land on the old
    route's stream (event seqs are per route)."""
    await p.session.refresh(shop)
    if shop.route_id != route.id:
        raise ApiError(409, "route_changed", "The shop moved to another route; try again")


def _consent_event(c: Consent, route_id: uuid.UUID) -> EventDraft:
    """Consent changes reach the dashboard and the twin (data_use decides whether a shop is in it).
    The payload carries status only, never the text or who was present."""
    return EventDraft(type="consent.changed", entity="consent", entity_id=str(c.id),
                      audiences=[f"route:{route_id}", f"shop:{c.shop_id}"],
                      payload={"shop_id": c.shop_id, "kind": c.kind, "live": c.revoked_at is None})


@router.post("/shops/{shop_id}/consents", response_model=ConsentOut, status_code=status.HTTP_201_CREATED,
             operation_id="grant_consent", responses={200: {"model": ConsentOut,
                                                            "description": "Already granted: the live grant"},
                                                       **responses(401, 403, 404, 409, 422)})
async def grant_consent(request: Request, shop_id: uuid.UUID, body: ConsentGrant, response: Response,
                        idempotency_key: IdempotencyKey = None, p: Principal = Depends(principal)) -> ConsentOut:
    """The owner agrees. A JanAI Café helper can record it while the owner is present (`assisted_by` is the helper;
    journey h). Granting a kind that is already live returns the live grant (200), so outbox retries are safe."""
    shop = await get_shop(p, shop_id, OWNER, HELPER)
    if p.role == HELPER and not p.is_cafe_helper:
        raise forbidden("Only the owner, or a JanAI Café helper with the owner present, can record consent.")
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))
    if p.role == OWNER:
        owner_id, assisted = p.id, None
    else:
        owner = await _owner_of(p, shop.id)
        if owner is None:
            raise ApiError(422, "owner_missing", "This shop has no owner account yet")
        owner_id, assisted = owner.id, p.id

    async def mutate(route: Route) -> tuple[ConsentOut, list[EventDraft]]:
        await _same_route(p, shop, route)
        live = (await p.session.exec(select(Consent).where(
            Consent.shop_id == shop.id, Consent.kind == body.kind, Consent.revoked_at.is_(None)))).first()
        if live is not None:
            response.status_code = status.HTTP_200_OK
            return consent_out(live), []
        c = Consent(distributor_id=p.distributor_id, shop_id=shop.id, user_id=owner_id, kind=body.kind,
                    text_version=body.text_version, locale=body.locale, assisted_by_user_id=assisted)
        p.session.add(c)
        audit(p.session, p.distributor_id, p.id, "consent.granted", "consent", c.id,
              {"shop_id": shop.id, "kind": body.kind, "text_version": body.text_version, "owner_user_id": owner_id,
               "assisted_by_user_id": assisted})
        await p.session.flush()
        return consent_out(c), [_consent_event(c, route.id)]

    return await route_write(request, p, shop.route_id, mutate, idem, status.HTTP_201_CREATED, response)


@router.post("/consents/{consent_id}/revoke", response_model=ConsentOut, operation_id="revoke_consent",
             responses=responses(401, 403, 404))
async def revoke_consent(request: Request, consent_id: uuid.UUID, idempotency_key: IdempotencyKey = None,
                         p: Principal = Depends(principal)) -> ConsentOut:
    """Only the shop's owner revokes. Revoking twice is harmless."""
    c = await p.session.get(Consent, consent_id)
    if c is None or c.distributor_id != p.distributor_id:
        raise not_found("consent")
    shop = await get_shop(p, c.shop_id, OWNER, HELPER)
    if p.role != OWNER:
        raise forbidden("Only the shop owner can withdraw consent.")
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(""))

    async def mutate(route: Route) -> tuple[ConsentOut, list[EventDraft]]:
        await _same_route(p, shop, route)
        await p.session.refresh(c, with_for_update=True)
        if c.revoked_at is not None:
            return consent_out(c), []
        c.revoked_at = utcnow()
        audit(p.session, p.distributor_id, p.id, "consent.revoked", "consent", c.id,
              {"shop_id": c.shop_id, "kind": c.kind})
        return consent_out(c), [_consent_event(c, route.id)]

    return await route_write(request, p, shop.route_id, mutate, idem)
