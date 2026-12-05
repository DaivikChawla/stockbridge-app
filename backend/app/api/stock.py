"""Catalogue, batches, lots, the simulated Tally/Busy import and stock counts."""
from __future__ import annotations

import csv
import io
import uuid
from datetime import date, timedelta

from fastapi import APIRouter, Depends, File, Query, Request, UploadFile, status
from sqlalchemy import tuple_
from sqlalchemy.exc import IntegrityError
from sqlmodel import select

from app.authz import ADMIN, HELPER, OFFICE, OWNER, SHOP_ROLES, Principal, get_shop, principal
from app.config import get_settings
from app.errors import ApiError, forbidden, not_found, responses
from app.models.base import utcnow
from app.models.enums import Role
from app.models.tables import AuditEvent, Batch, CatalogueItem, Lot, Route, StockCount
from app.schemas import (
    BatchCreate,
    BatchOut,
    CatalogueItemAdmin,
    CatalogueItemCreate,
    CatalogueItemOut,
    CatalogueItemUpdate,
    ImportResult,
    ImportRowError,
    LotView,
    StockCountCreate,
    StockCountOut,
    StockCountPage,
)
from app.writes import (
    EventDraft,
    IdempotencyKey,
    audit,
    begin_idempotent,
    body_hash,
    commit_idempotent,
    replay_after_clash,
    route_write,
)

router = APIRouter(prefix="/v1")

# ---------------------------------------------------------------- catalogue


@router.get("/catalogue", response_model=list[CatalogueItemOut], tags=["catalogue"], operation_id="list_catalogue",
            responses=responses(401, 403))
async def list_catalogue(include_inactive: bool = False, p: Principal = Depends(principal)) -> list[CatalogueItem]:
    """The distributor's items with MRPs, spoken aliases and local names (en/hi). Drivers never see prices."""
    p.require(*OFFICE, *SHOP_ROLES)
    q = select(CatalogueItem).where(CatalogueItem.distributor_id == p.distributor_id)
    if not include_inactive:
        q = q.where(CatalogueItem.active)
    return list((await p.session.exec(q.order_by(CatalogueItem.category, CatalogueItem.id))).all())


@router.get("/catalogue/items", response_model=list[CatalogueItemAdmin], tags=["catalogue"],
            operation_id="list_catalogue_with_costs", responses=responses(401, 403))
async def list_catalogue_with_costs(p: Principal = Depends(principal)) -> list[CatalogueItem]:
    """Office view: adds the distributor's landed cost per unit."""
    p.require(*OFFICE)
    q = select(CatalogueItem).where(CatalogueItem.distributor_id == p.distributor_id)
    return list((await p.session.exec(q.order_by(CatalogueItem.category, CatalogueItem.id))).all())


async def _item(p: Principal, item_id: str) -> CatalogueItem:
    item = await p.session.get(CatalogueItem, (p.distributor_id, item_id))
    if item is None:
        raise not_found("catalogue item")
    return item


@router.post("/catalogue/items", response_model=CatalogueItemAdmin, status_code=status.HTTP_201_CREATED,
             tags=["catalogue"], operation_id="create_catalogue_item", responses=responses(401, 403, 409, 422))
async def create_catalogue_item(request: Request, body: CatalogueItemCreate, idempotency_key: IdempotencyKey = None,
                                p: Principal = Depends(principal)) -> CatalogueItemAdmin:
    p.require(ADMIN)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))
    item = CatalogueItem(distributor_id=p.distributor_id, **body.model_dump(mode="json"))
    p.session.add(item)
    try:
        await p.session.flush()
    except IntegrityError:
        await p.session.rollback()
        await replay_after_clash(p, idem)
        raise ApiError(409, "item_exists", "An item with this id already exists") from None
    out = CatalogueItemAdmin.model_validate(item)
    await commit_idempotent(p, idem, out, status.HTTP_201_CREATED)
    return out


@router.patch("/catalogue/items/{item_id}", response_model=CatalogueItemAdmin, tags=["catalogue"],
              operation_id="update_catalogue_item", responses=responses(401, 403, 404, 422))
async def update_catalogue_item(request: Request, item_id: str, body: CatalogueItemUpdate,
                                idempotency_key: IdempotencyKey = None,
                                p: Principal = Depends(principal)) -> CatalogueItemAdmin:
    p.require(ADMIN)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json(exclude_unset=True)))
    item = await _item(p, item_id)
    for k, v in body.model_dump(exclude_unset=True, mode="json").items():
        if v is None:
            raise ApiError(422, "validation_error", "Check the request", f"{k} can't be null")
        setattr(item, k, v)
    item.version += 1
    item.updated_at = utcnow()
    await p.session.flush()
    out = CatalogueItemAdmin.model_validate(item)
    await commit_idempotent(p, idem, out, status.HTTP_200_OK)
    return out


# ---------------------------------------------------------------- batches


@router.get("/batches", response_model=list[BatchOut], tags=["batches"], operation_id="list_batches",
            responses=responses(401, 403))
async def list_batches(item_id: str | None = None, p: Principal = Depends(principal)) -> list[Batch]:
    p.require(*OFFICE)
    q = select(Batch).where(Batch.distributor_id == p.distributor_id)
    if item_id:
        q = q.where(Batch.item_id == item_id)
    return list((await p.session.exec(q.order_by(Batch.expiry_on, Batch.batch_code))).all())


@router.post("/batches", response_model=BatchOut, status_code=status.HTTP_201_CREATED, tags=["batches"],
             operation_id="create_batch", responses=responses(401, 403, 404, 409, 422))
async def create_batch(request: Request, body: BatchCreate, idempotency_key: IdempotencyKey = None,
                       p: Principal = Depends(principal)) -> BatchOut:
    p.require(ADMIN)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))
    await _item(p, body.item_id)
    if body.mfg_on and body.mfg_on > body.expiry_on:
        raise ApiError(422, "validation_error", "Check the request", "mfg_on is after expiry_on")
    batch = Batch(distributor_id=p.distributor_id, **body.model_dump())
    p.session.add(batch)
    try:
        await p.session.flush()
    except IntegrityError:
        await p.session.rollback()
        await replay_after_clash(p, idem)
        raise ApiError(409, "batch_exists", "This batch code already exists for the item") from None
    out = BatchOut.model_validate(batch)
    await commit_idempotent(p, idem, out, status.HTTP_201_CREATED)
    return out


# ---------------------------------------------------------------- lots


async def today_for(p: Principal, route_id: uuid.UUID) -> date:
    route = await p.session.get(Route, route_id)
    return route.twin_today if route and route.twin_today else date.today()


async def lot_views(p: Principal, shop_id: uuid.UUID, today: date) -> list[LotView]:
    rows = (await p.session.exec(
        select(Lot, Batch, CatalogueItem)
        .join(Batch, (Batch.id == Lot.batch_id) & (Batch.distributor_id == Lot.distributor_id))
        .join(CatalogueItem, (CatalogueItem.id == Batch.item_id)
              & (CatalogueItem.distributor_id == Batch.distributor_id))
        .where(Lot.shop_id == shop_id, Lot.distributor_id == p.distributor_id)
        .order_by(Batch.expiry_on, CatalogueItem.id))).all()
    return [LotView(id=lot.id, shop_id=lot.shop_id, batch_id=b.id, item_id=it.id, item_name=it.name, pack=it.pack,
                    batch_code=b.batch_code, expiry_on=b.expiry_on, days_to_expiry=(b.expiry_on - today).days,
                    qty=lot.qty, reserved_qty=lot.reserved_qty, source=lot.source, version=lot.version,
                    stock_changed_at=lot.stock_changed_at) for lot, b, it in rows]


@router.get("/shops/{shop_id}/lots", response_model=list[LotView], tags=["lots"], operation_id="list_shop_lots",
            responses=responses(401, 403, 404))
async def list_shop_lots(shop_id: uuid.UUID, p: Principal = Depends(principal)) -> list[LotView]:
    """A shop's stock by batch and expiry. The shop's own users and the office only."""
    shop = await get_shop(p, shop_id, *OFFICE, *SHOP_ROLES)
    return await lot_views(p, shop.id, await today_for(p, shop.route_id))


# ---------------------------------------------------------------- simulated Tally/Busy import

IMPORT_COLUMNS = ["item_id", "batch_code", "expiry_on", "mfg_on", "qty"]
IMPORT_MAX_ROWS = 500
IMPORT_MAX_BYTES = 256 * 1024


def _parse_csv(raw: bytes) -> tuple[list[dict], list[ImportRowError]]:
    errors: list[ImportRowError] = []
    try:
        text = raw.decode("utf-8-sig")
    except UnicodeDecodeError:
        return [], [ImportRowError(row=0, message="The file must be UTF-8 CSV")]
    reader = csv.DictReader(io.StringIO(text))
    header = [h.strip() for h in (reader.fieldnames or [])]
    if header != IMPORT_COLUMNS:
        return [], [ImportRowError(row=0, message=f"Header must be exactly: {','.join(IMPORT_COLUMNS)}")]
    rows = []
    for n, rec in enumerate(reader, start=1):
        if n > IMPORT_MAX_ROWS:
            return [], [ImportRowError(row=n, message=f"At most {IMPORT_MAX_ROWS} rows per file")]
        rec = {k.strip(): (v or "").strip() for k, v in rec.items() if k}
        row: dict = {"row": n, "item_id": rec["item_id"], "batch_code": rec["batch_code"]}
        if not row["item_id"]:
            errors.append(ImportRowError(row=n, field="item_id", message="Missing"))
        if not row["batch_code"] or len(row["batch_code"]) > 40:
            errors.append(ImportRowError(row=n, field="batch_code", message="Missing or longer than 40 characters"))
        for f in ("expiry_on", "mfg_on"):
            try:
                row[f] = date.fromisoformat(rec[f]) if rec[f] else None
            except ValueError:
                errors.append(ImportRowError(row=n, field=f, message="Use YYYY-MM-DD"))
                row[f] = None
        if row.get("expiry_on") is None and not any(e.row == n and e.field == "expiry_on" for e in errors):
            errors.append(ImportRowError(row=n, field="expiry_on", message="Missing"))
        if row.get("mfg_on") and row.get("expiry_on") and row["mfg_on"] > row["expiry_on"]:
            errors.append(ImportRowError(row=n, field="mfg_on", message="After expiry_on"))
        try:
            row["qty"] = int(rec["qty"])
            if not 0 < row["qty"] <= 100_000:
                raise ValueError
        except ValueError:
            errors.append(ImportRowError(row=n, field="qty", message="Whole number from 1 to 100000"))
        rows.append(row)
    if not rows and not errors:
        errors.append(ImportRowError(row=1, message="The file has no data rows"))
    return rows, errors


@router.post("/shops/{shop_id}/imports/tally", response_model=ImportResult, status_code=status.HTTP_201_CREATED,
             tags=["catalogue"], operation_id="import_tally_csv", responses=responses(401, 403, 404, 409, 422))
async def import_tally_csv(request: Request, shop_id: uuid.UUID, file: UploadFile = File(...),
                           idempotency_key: IdempotencyKey = None,
                           p: Principal = Depends(principal)) -> ImportResult:
    """**Simulated** Tally/Busy export: load opening stock for a shop from a CSV.

    Columns `item_id,batch_code,expiry_on,mfg_on,qty` (see backend/README.md). All or nothing: any row error
    returns 422 with every error and changes nothing. An existing batch keeps its dates; a row that disagrees
    is an error. Re-importing a batch tops up the shop's lot.
    """
    return await _import(request, shop_id, file, idempotency_key, p, sample_bill=False)


@router.post("/shops/{shop_id}/imports/sample-bill", response_model=ImportResult,
             status_code=status.HTTP_201_CREATED, tags=["catalogue"], operation_id="import_sample_bill",
             responses=responses(401, 403, 404, 409, 422))
async def import_sample_bill(request: Request, shop_id: uuid.UUID, file: UploadFile = File(...),
                             idempotency_key: IdempotencyKey = None,
                             p: Principal = Depends(principal)) -> ImportResult:
    """**Simulated, demo mode only** (404 otherwise): the shop app's "read a bill photo" during JanAI Café setup.
    No photo is read; the app sends the sample bill's lines in the Tally CSV format. Once per shop: a second call
    for a shop that already loaded its sample bill changes nothing and answers `already_loaded: true`."""
    if not get_settings().demo_mode:
        raise not_found("route")
    return await _import(request, shop_id, file, idempotency_key, p, sample_bill=True)


async def _import(request: Request, shop_id: uuid.UUID, file: UploadFile, idempotency_key: uuid.UUID | None,
                  p: Principal, sample_bill: bool) -> ImportResult:
    shop = await get_shop(p, shop_id, ADMIN, HELPER)
    if p.role == HELPER and not p.is_cafe_helper:
        raise forbidden("Only the distributor or a JanAI Café helper can load stock files.")
    raw = await file.read(IMPORT_MAX_BYTES + 1)
    if len(raw) > IMPORT_MAX_BYTES:
        raise ApiError(422, "file_too_large", "The file is too large", f"At most {IMPORT_MAX_BYTES // 1024} KB")
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(raw))
    rows, errors = _parse_csv(raw)

    async def mutate(route: Route) -> tuple[ImportResult, list[EventDraft]]:
        await p.session.refresh(shop)
        if shop.route_id != route.id:
            raise ApiError(409, "route_changed", "The shop moved to another route; try again")
        # Under the route lock: a shop loads its sample bill once, so a repeat (another tap, another helper,
        # a retry with a new key) never tops up the stock again.
        if sample_bill and (await p.session.exec(select(AuditEvent.id).where(
                AuditEvent.distributor_id == p.distributor_id, AuditEvent.action == SAMPLE_BILL_ACTION,
                AuditEvent.entity_id == str(shop.id)))).first() is not None:
            return ImportResult(shop_id=shop.id, rows=0, batches_created=0, batches_reused=0, lots_created=0,
                                lots_topped_up=0, already_loaded=True), []
        items = {i.id for i in (await p.session.exec(
            select(CatalogueItem).where(CatalogueItem.distributor_id == p.distributor_id))).all()}
        batches = {(b.item_id, b.batch_code): b for b in (await p.session.exec(
            select(Batch).where(Batch.distributor_id == p.distributor_id))).all()}
        errs = list(errors)
        for r in rows:
            if r["item_id"] and r["item_id"] not in items:
                errs.append(ImportRowError(row=r["row"], field="item_id", message="Not in the catalogue"))
            b = batches.get((r["item_id"], r["batch_code"]))
            if b and r.get("expiry_on") and (b.expiry_on != r["expiry_on"] or (r["mfg_on"] and b.mfg_on
                                                                             and b.mfg_on != r["mfg_on"])):
                errs.append(ImportRowError(row=r["row"], field="expiry_on",
                                           message=f"Batch {b.batch_code} is already known with other dates"))
        seen: dict[tuple[str, str], tuple] = {}
        for r in rows:
            k = (r["item_id"], r["batch_code"])
            if k in seen and seen[k] != (r.get("expiry_on"), r.get("mfg_on")):
                errs.append(ImportRowError(row=r["row"], field="expiry_on", message="Same batch, different dates"))
            seen.setdefault(k, (r.get("expiry_on"), r.get("mfg_on")))
        if errs:
            raise ApiError(422, "import_invalid", "The file has errors; nothing was imported",
                           errors=[e.model_dump() for e in sorted(errs, key=lambda e: e.row)])
        lots = {lot.batch_id: lot for lot in (await p.session.exec(
            select(Lot).where(Lot.shop_id == shop.id, Lot.distributor_id == p.distributor_id))).all()}
        res = ImportResult(shop_id=shop.id, rows=len(rows), batches_created=0, batches_reused=0, lots_created=0,
                           lots_topped_up=0)
        now = utcnow()
        changed: list[Lot] = []
        for r in rows:
            k = (r["item_id"], r["batch_code"])
            b = batches.get(k)
            if b is None:
                b = Batch(distributor_id=p.distributor_id, item_id=r["item_id"], batch_code=r["batch_code"],
                          expiry_on=r["expiry_on"], mfg_on=r["mfg_on"])
                p.session.add(b)
                batches[k] = b
                res.batches_created += 1
            else:
                res.batches_reused += 1
            lot = lots.get(b.id)
            if lot is None:
                lot = Lot(distributor_id=p.distributor_id, shop_id=shop.id, batch_id=b.id, qty=r["qty"],
                          source="opening", stock_changed_at=now)
                p.session.add(lot)
                lots[b.id] = lot
                res.lots_created += 1
            else:
                lot.qty += r["qty"]
                lot.version += 1
                lot.stock_changed_at = lot.updated_at = now
                res.lots_topped_up += 1
            changed.append(lot)
        await p.session.flush()
        audit(p.session, p.distributor_id, p.id, SAMPLE_BILL_ACTION if sample_bill else "import.simulated_tally",
              "shop", shop.id, {"rows": res.rows, "simulated": True})
        lot_ids = sorted({str(lot.id) for lot in changed})
        ev = EventDraft(type="stock.changed", entity="shop", entity_id=str(shop.id),
                        audiences=[f"route:{shop.route_id}", f"shop:{shop.id}"],
                        payload={"shop_id": shop.id, "lot_ids": lot_ids, "reason": "simulated_import"})
        return res, [ev]

    return await route_write(request, p, shop.route_id, mutate, idem, status_code=201)


SAMPLE_BILL_ACTION = "import.sample_bill"


# ---------------------------------------------------------------- stock counts


def _count_out(c: StockCount) -> StockCountOut:
    return StockCountOut.model_validate(c)


@router.post("/stock-counts", response_model=StockCountOut, status_code=status.HTTP_201_CREATED,
             tags=["stock-counts"], operation_id="create_stock_count", responses=responses(401, 403, 404, 409, 422))
async def create_stock_count(request: Request, body: StockCountCreate,
                             idempotency_key: IdempotencyKey = None,
                             p: Principal = Depends(principal)) -> StockCountOut:
    """The helper's weekly check. Applied (the lot is set to the count) unless the lot's stock changed after
    `observed_at`, in which case it's recorded as `flagged` and a person decides."""
    lot = await p.session.get(Lot, body.lot_id)
    if lot is None or lot.distributor_id != p.distributor_id:
        raise not_found("lot")
    shop = await get_shop(p, lot.shop_id, OWNER, HELPER)
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(body.model_dump_json()))

    async def mutate(route: Route) -> tuple[StockCountOut, list[EventDraft]]:
        fresh = (await p.session.exec(select(Lot).where(Lot.id == body.lot_id).with_for_update()
                                      .execution_options(populate_existing=True))).one()
        await p.session.refresh(shop)
        if shop.route_id != route.id:
            raise ApiError(409, "route_changed", "The shop moved to another route; try again")
        observed = body.observed_at
        # Stale (stock changed after the count) or from a clock running ahead: a person decides.
        flagged = observed < fresh.stock_changed_at or observed > utcnow() + timedelta(minutes=5)
        count = StockCount(distributor_id=p.distributor_id, shop_id=fresh.shop_id, lot_id=fresh.id,
                           counted_qty=body.counted_qty, system_qty=fresh.qty, observed_at=observed,
                           status="flagged" if flagged else "applied", counted_by_user_id=p.id)
        p.session.add(count)
        events = []
        if not flagged and fresh.qty != body.counted_qty:
            if body.counted_qty < fresh.reserved_qty:
                count.status = "flagged"  # units promised to a move aren't there; a person decides
            else:
                fresh.qty = body.counted_qty
                fresh.version += 1
                fresh.stock_changed_at = fresh.updated_at = utcnow()
                events.append(EventDraft(type="stock.changed", entity="lot", entity_id=str(fresh.id),
                                         entity_version=fresh.version,
                                         audiences=[f"route:{route.id}", f"shop:{fresh.shop_id}"],
                                         payload={"shop_id": fresh.shop_id, "lot_ids": [fresh.id],
                                                  "reason": "stock_count"}))
        await p.session.flush()
        return _count_out(count), events

    return await route_write(request, p, shop.route_id, mutate, idem, status_code=201)


@router.get("/shops/{shop_id}/stock-counts", response_model=StockCountPage, tags=["stock-counts"],
            operation_id="list_stock_counts", responses=responses(401, 403, 404, 422))
async def list_stock_counts(shop_id: uuid.UUID, limit: int = Query(50, ge=1, le=200), cursor: str | None = None,
                            p: Principal = Depends(principal)) -> StockCountPage:
    shop = await get_shop(p, shop_id, ADMIN, OWNER, HELPER)
    q = select(StockCount).where(StockCount.shop_id == shop.id, StockCount.distributor_id == p.distributor_id)
    if cursor:
        last = await p.session.get(StockCount, _cursor(cursor))
        if last is None or last.shop_id != shop.id:
            raise ApiError(422, "cursor_invalid", "Bad cursor")
        q = q.where(tuple_(StockCount.created_at, StockCount.id) < tuple_(last.created_at, last.id))
    rows = list((await p.session.exec(q.order_by(StockCount.created_at.desc(), StockCount.id.desc())
                                      .limit(limit + 1))).all())
    nxt = str(rows[limit - 1].id) if len(rows) > limit else None
    return StockCountPage(items=[_count_out(c) for c in rows[:limit]], next_cursor=nxt)


def _cursor(cursor: str) -> uuid.UUID:
    try:
        return uuid.UUID(cursor)
    except ValueError:
        raise ApiError(422, "cursor_invalid", "Bad cursor") from None


__all__ = ["router", "lot_views", "today_for", "Role"]
