"""FCM device registration (prompt 13). The Android apps register their token after sign-in and on every token
refresh; they delete it on sign-out. Push sends ids and a deep link only (app/realtime/push.py)."""
from __future__ import annotations

import uuid
from typing import Literal

from fastapi import APIRouter, Depends, Request, Response, status
from pydantic import BaseModel, Field
from sqlalchemy import delete
from sqlalchemy.exc import IntegrityError
from sqlmodel import select

from app.authz import DRIVER, HELPER, OWNER, Principal, principal
from app.errors import ApiError, responses
from app.models.base import utcnow
from app.models.tables import DeviceToken
from app.schemas import Out, Utc
from app.writes import IdempotencyKey, begin_idempotent, body_hash, commit_idempotent, response_status

router = APIRouter(prefix="/v1", tags=["devices"])


class DeviceRegister(BaseModel):
    token: str = Field(min_length=20, max_length=4096, description="FCM registration token")
    app: Literal["shop", "delivery"]
    platform: Literal["android"] = "android"


class DeviceOut(Out):
    """The token itself is not echoed back."""

    id: uuid.UUID
    app: Literal["shop", "delivery"]
    platform: Literal["android"]
    created_at: Utc
    last_seen_at: Utc


@router.post("/devices", response_model=DeviceOut, status_code=status.HTTP_201_CREATED, operation_id="register_device",
             responses={200: {"model": DeviceOut, "description": "Already registered: refreshed"},
                        **responses(401, 403, 422)})
async def register_device(request: Request, body: DeviceRegister, response: Response,
                          idempotency_key: IdempotencyKey = None, p: Principal = Depends(principal)) -> DeviceOut:
    """Register or refresh this phone's FCM token for the signed-in user. Shop owners and helpers use the shop
    app; delivery partners the delivery app. Office roles use the web dashboard (no push)."""
    p.require(OWNER, HELPER, DRIVER)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))
    app = "delivery" if p.role == DRIVER else "shop"
    if body.app != app:
        raise ApiError(422, "wrong_app", "This account signs in to the other app", f"Use app={app}")
    dev = (await p.session.exec(select(DeviceToken).where(DeviceToken.user_id == p.id,
                                                          DeviceToken.token == body.token))).first()
    if dev is None:
        dev = DeviceToken(distributor_id=p.distributor_id, user_id=p.id, token=body.token, app=body.app,
                          platform=body.platform)
        try:
            # A phone can send the same new token twice at once (sign-in and FCM's onNewToken): the second insert
            # loses the race on (user_id, token) and becomes a refresh instead of a 500.
            async with p.session.begin_nested():
                p.session.add(dev)
                await p.session.flush()
        except IntegrityError:
            dev = (await p.session.exec(select(DeviceToken).where(DeviceToken.user_id == p.id,
                                                                  DeviceToken.token == body.token))).one()
            dev.last_seen_at = utcnow()
            response.status_code = status.HTTP_200_OK
            await p.session.flush()
    else:
        dev.last_seen_at = utcnow()
        response.status_code = status.HTTP_200_OK
        await p.session.flush()
    out = DeviceOut.model_validate(dev)
    await commit_idempotent(p, idem, out, response_status(response, status.HTTP_201_CREATED))
    return out


@router.delete("/devices/{device_id}", status_code=status.HTTP_204_NO_CONTENT, operation_id="delete_device",
               responses=responses(401))
async def delete_device(request: Request, device_id: uuid.UUID, idempotency_key: IdempotencyKey = None,
                        p: Principal = Depends(principal)) -> Response:
    """Sign-out: stop pushing to this phone. Deleting a device that is gone (or isn't yours) also answers 204, so
    retries are safe and ids can't be probed."""
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(""))
    await p.session.exec(delete(DeviceToken).where(DeviceToken.id == device_id, DeviceToken.user_id == p.id))
    await commit_idempotent(p, idem, None, status.HTTP_204_NO_CONTENT)
    return Response(status_code=status.HTTP_204_NO_CONTENT)
