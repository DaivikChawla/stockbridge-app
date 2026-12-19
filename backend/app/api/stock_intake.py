"""Owner-confirmed receipts for existing catalogue packs."""
from __future__ import annotations

import uuid
from datetime import date
from typing import Annotated

from fastapi import APIRouter, Depends, File, Header, Request, UploadFile, status
from pydantic import BaseModel, Field, StringConstraints
from sqlalchemy.dialects.postgresql import insert
from sqlmodel import select
from starlette.concurrency import run_in_threadpool

from app.api.stock import today_for
from app.authz import OWNER, Principal, get_shop, principal
from app.config import get_settings
from app.errors import ApiError, not_found, responses
from app.models.base import utcnow
from app.models.tables import Batch, CatalogueItem, Lot, Route, Shop, StockReceipt
from app.stock_workbook import MAX_ROWS, MAX_UPLOAD, StockWorkbookRow, parse_workbook
from app.writes import EventDraft, audit, begin_idempotent, body_hash, route_write

router = APIRouter(prefix="/v1", tags=["stock-intake"])
PackCode = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=40)]
Money = Annotated[int, Field(ge=0, le=2_000_000_000, strict=True)]


class StockIntakeIn(BaseModel):
    item_id: str = Field(min_length=1, max_length=120)
    batch_code: PackCode
    expiry_on: date
    qty: int = Field(gt=0, le=100_000, strict=True)
    mrp_paise: Money
    purchase_cost_paise: Money


class StockIntakeOut(BaseModel):
    receipt_id: uuid.UUID
    lot_id: uuid.UUID
    qty: int


async def intake_shop(p: Principal, shop_id: uuid.UUID) -> Shop:
    if not get_settings().manual_stock_intake_enabled:
        raise not_found("stock intake")
    return await get_shop(p, shop_id, OWNER)


@router.get("/shops/{shop_id}/stock-intake", status_code=status.HTTP_204_NO_CONTENT,
            operation_id="stock_intake_available", responses=responses(401, 403, 404))
async def stock_intake_available(shop_id: uuid.UUID, p: Principal = Depends(principal)) -> None:
    """The Stock tab shows Add stock only when the server enables it for this owner."""
    await intake_shop(p, shop_id)


@router.post("/shops/{shop_id}/stock-intake", response_model=StockIntakeOut,
             status_code=status.HTTP_201_CREATED, operation_id="receive_stock",
             responses=responses(401, 403, 404, 409, 422))
async def receive_stock(request: Request, shop_id: uuid.UUID, body: StockIntakeIn,
                        idempotency_key: Annotated[uuid.UUID, Header(alias="Idempotency-Key")],
                        p: Principal = Depends(principal)) -> StockIntakeOut:
    """Add rather than replace quantities. The confirmed receipt and stock commit together."""
    shop = await intake_shop(p, shop_id)
    digest = body_hash(body.model_dump_json())
    idem = await begin_idempotent(p, request, idempotency_key, digest)

    async def mutate(route: Route) -> tuple[StockIntakeOut, list[EventDraft]]:
        s = p.session
        await s.refresh(shop)
        if shop.route_id != route.id:
            raise ApiError(409, "route_changed", "The shop moved to another route; try again")
        return await receive_row(p, shop, route, body, idempotency_key, digest)

    return await route_write(request, p, shop.route_id, mutate, idem, status_code=201)


async def receive_row(p: Principal, shop: Shop, route: Route, body: StockIntakeIn,
                      idempotency_key: uuid.UUID, digest: str) -> tuple[StockIntakeOut, list[EventDraft]]:
    s = p.session
    shop_id = shop.id
    previous = (await s.exec(select(StockReceipt).where(
        StockReceipt.shop_id == shop_id, StockReceipt.client_key == idempotency_key))).first()
    if previous is not None:
        if previous.client_hash != digest:
            raise ApiError(422, "idempotency_mismatch", "This draft was confirmed with different details")
        return StockIntakeOut(receipt_id=previous.id, lot_id=previous.lot_id, qty=previous.qty), []

    item = await s.get(CatalogueItem, (p.distributor_id, body.item_id), with_for_update=True)
    if item is None or not item.active:
        raise ApiError(422, "intake_pack_unavailable", "Choose an active catalogue pack")
    if body.mrp_paise != item.mrp_paise:
        raise ApiError(422, "intake_mrp_mismatch", "The printed MRP must match the selected pack")
    if body.expiry_on < await today_for(p, route.id):
        raise ApiError(422, "intake_expired", "The batch has already expired")

    candidate = Batch(distributor_id=p.distributor_id, item_id=item.id, batch_code=body.batch_code,
                      expiry_on=body.expiry_on)
    # Batches are shared across routes. Concurrent receipts at different shops must reuse the same batch.
    await s.exec(insert(Batch).values(**candidate.model_dump()).on_conflict_do_nothing(
        index_elements=["distributor_id", "item_id", "batch_code"]))
    batch = (await s.exec(select(Batch).where(
        Batch.distributor_id == p.distributor_id, Batch.item_id == item.id,
        Batch.batch_code == body.batch_code))).one()
    if batch.expiry_on != body.expiry_on:
        raise ApiError(409, "intake_expiry_mismatch", "This batch already has a different expiry date")

    lot = (await s.exec(select(Lot).where(Lot.shop_id == shop_id, Lot.batch_id == batch.id))).first()
    now = utcnow()
    if lot is None:
        lot = Lot(distributor_id=p.distributor_id, shop_id=shop_id, batch_id=batch.id, qty=body.qty,
                  source="delivery", stock_changed_at=now)
    else:
        lot.qty += body.qty
        lot.version += 1
        lot.stock_changed_at = lot.updated_at = now
    s.add(lot)
    await s.flush()
    receipt = StockReceipt(distributor_id=p.distributor_id, shop_id=shop_id, lot_id=lot.id,
                           received_by_user_id=p.id, client_key=idempotency_key, client_hash=digest,
                           qty=body.qty, mrp_paise=body.mrp_paise, purchase_cost_paise=body.purchase_cost_paise)
    s.add(receipt)
    audit(s, p.distributor_id, p.id, "stock.received", "lot", lot.id)
    event = EventDraft(type="stock.changed", entity="lot", entity_id=str(lot.id), entity_version=lot.version,
                       audiences=[f"route:{route.id}", f"shop:{shop_id}"],
                       payload={"shop_id": shop_id, "lot_ids": [lot.id], "reason": "stock_receipt"})
    return StockIntakeOut(receipt_id=receipt.id, lot_id=lot.id, qty=body.qty), [event]


class StockIntakeBatchIn(BaseModel):
    rows: list[StockIntakeIn] = Field(min_length=1, max_length=MAX_ROWS)


class StockIntakeBatchOut(BaseModel):
    qty: int


@router.post("/shops/{shop_id}/stock-intake/workbook", response_model=list[StockWorkbookRow],
             operation_id="preview_stock_workbook", responses=responses(401, 403, 404, 422))
async def preview_stock_workbook(shop_id: uuid.UUID, file: UploadFile = File(...),
                                 p: Principal = Depends(principal)) -> list[StockWorkbookRow]:
    """Read a workbook into editable text fields. Nothing is written."""
    await intake_shop(p, shop_id)
    return await run_in_threadpool(parse_workbook, await file.read(MAX_UPLOAD + 1))


@router.post("/shops/{shop_id}/stock-intake/batch", response_model=StockIntakeBatchOut,
             status_code=status.HTTP_201_CREATED, operation_id="receive_stock_batch",
             responses=responses(401, 403, 404, 409, 422))
async def receive_stock_batch(request: Request, shop_id: uuid.UUID, body: StockIntakeBatchIn,
                              idempotency_key: Annotated[uuid.UUID, Header(alias="Idempotency-Key")],
                              p: Principal = Depends(principal)) -> StockIntakeBatchOut:
    """Confirm all workbook rows in one transaction."""
    shop = await intake_shop(p, shop_id)
    digest = body_hash(body.model_dump_json())
    idem = await begin_idempotent(p, request, idempotency_key, digest)

    async def mutate(route: Route) -> tuple[StockIntakeBatchOut, list[EventDraft]]:
        await p.session.refresh(shop)
        if shop.route_id != route.id:
            raise ApiError(409, "route_changed", "The shop moved to another route; try again")
        events = []
        # Acquire shared catalogue locks in the same order across routes.
        for index, row in sorted(enumerate(body.rows), key=lambda pair: pair[1].item_id):
            key = uuid.uuid5(idempotency_key, f"workbook:{index}")
            try:
                _, drafts = await receive_row(p, shop, route, row, key, digest)
            except ApiError as exc:
                raise ApiError(exc.problem.status, exc.problem.code, exc.problem.title, detail=str(index + 1)) from exc
            events.extend(drafts)
        return StockIntakeBatchOut(qty=sum(row.qty for row in body.rows)), events

    return await route_write(request, p, shop.route_id, mutate, idem, status_code=201)
