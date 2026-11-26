"""Consent records: grant and revoke, with timestamps (ARCHITECTURE §8.3).

One row per grant; revoking sets revoked_at; a new grant is a new row. Grants and revokes are audited.
"""
from __future__ import annotations

import uuid

from fastapi import APIRouter, Depends, Response, status
from sqlalchemy.exc import IntegrityError
from sqlmodel import select

from app.authz import ADMIN, HELPER, OWNER, Principal, get_shop, principal
from app.errors import ApiError, forbidden, not_found, responses
from app.models.base import utcnow
from app.models.enums import ConsentKind, Role
from app.models.tables import AppUser, Consent, UserScope
from app.schemas import ConsentGrant, ConsentOut, ConsentStatus
from app.writes import audit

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


@router.post("/shops/{shop_id}/consents", response_model=ConsentOut, status_code=status.HTTP_201_CREATED,
             operation_id="grant_consent", responses={200: {"model": ConsentOut,
                                                            "description": "Already granted: the live grant"},
                                                       **responses(401, 403, 404, 422)})
async def grant_consent(shop_id: uuid.UUID, body: ConsentGrant, response: Response,
                        p: Principal = Depends(principal)) -> ConsentOut:
    """The owner agrees. A helper can record it while the owner is present (`assisted_by` is the helper).
    Granting a kind that is already live returns the live grant (200), so outbox retries are safe."""
    shop = await get_shop(p, shop_id, OWNER, HELPER)
    if p.role == OWNER:
        owner_id, assisted = p.id, None
    else:
        owner = await _owner_of(p, shop.id)
        if owner is None:
            raise ApiError(422, "owner_missing", "This shop has no owner account yet")
        owner_id, assisted = owner.id, p.id
    q = select(Consent).where(Consent.shop_id == shop.id, Consent.kind == body.kind, Consent.revoked_at.is_(None))
    live = (await p.session.exec(q)).first()
    if live is not None:
        response.status_code = status.HTTP_200_OK
        return consent_out(live)
    c = Consent(distributor_id=p.distributor_id, shop_id=shop.id, user_id=owner_id, kind=body.kind,
                text_version=body.text_version, locale=body.locale, assisted_by_user_id=assisted)
    p.session.add(c)
    audit(p.session, p.distributor_id, p.id, "consent.granted", "consent", c.id,
          {"shop_id": shop.id, "kind": body.kind, "text_version": body.text_version, "assisted": assisted is not None})
    try:
        await p.session.commit()
    except IntegrityError:  # a concurrent grant of the same kind won
        await p.session.rollback()
        live = (await p.session.exec(q)).first()
        if live is None:
            raise
        response.status_code = status.HTTP_200_OK
        return consent_out(live)
    return consent_out(c)


@router.post("/consents/{consent_id}/revoke", response_model=ConsentOut, operation_id="revoke_consent",
             responses=responses(401, 403, 404))
async def revoke_consent(consent_id: uuid.UUID, p: Principal = Depends(principal)) -> ConsentOut:
    """Only the shop's owner revokes. Revoking twice is harmless."""
    c = await p.session.get(Consent, consent_id)
    if c is None or c.distributor_id != p.distributor_id:
        raise not_found("consent")
    await get_shop(p, c.shop_id, OWNER, HELPER)
    if p.role != OWNER:
        raise forbidden("Only the shop owner can withdraw consent.")
    if c.revoked_at is None:
        c.revoked_at = utcnow()
        audit(p.session, p.distributor_id, p.id, "consent.revoked", "consent", c.id,
              {"shop_id": c.shop_id, "kind": c.kind})
        await p.session.commit()
    return consent_out(c)
