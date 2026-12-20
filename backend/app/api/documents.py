"""Document drafts: list, read, PDF, and the accountant's approval of the (simulated) Tally export.

Drafts only (AGENTS.md §5): the agent writes them when both owners approve a move; nothing is posted until an
accountant approves the export. A shop reads only documents addressed to it or where it is the buyer.
"""
from __future__ import annotations

import uuid
from datetime import date

from fastapi import APIRouter, Depends, Query, Request
from fastapi.responses import Response
from sqlmodel import col, select

from app.agent.service import Ctx, doc_payload, simulated_moves
from app.authz import ACCOUNTANT, OFFICE, Principal, lot_stand_in, principal, sees_shop
from app.errors import ApiError, forbidden, not_found, responses
from app.models.base import utcnow
from app.models.tables import Batch, CatalogueItem, Distributor, Document, Lot, Move, Route, Shop
from app.schemas_agent import DocumentOut, DocumentPage
from app.writes import EventDraft, IdempotencyKey, audit, begin_idempotent, body_hash, route_write
from docs_gen.pdf import FILL, DocView, Party, render
from docs_gen.tally import tally_csv
from twin.store import IST

router = APIRouter(prefix="/v1", tags=["documents"])


async def _out(p: Principal, docs: list[Document]) -> list[DocumentOut]:
    """Documents as the API shows them, each with its Simulated flag (issue #60) and whether an exported one now
    needs a reversal (its move was cancelled after export)."""
    sim = await simulated_moves(p.session, p.distributor_id, [d.move_id for d in docs])
    exported = sorted({d.move_id for d in docs if d.status == "exported" and d.move_id}, key=str)
    cancelled = set((await p.session.exec(select(Move.id).where(
        Move.distributor_id == p.distributor_id, col(Move.id).in_(exported), Move.status == "cancelled"))).all()
    ) if exported else set()
    # A shop never gets another shop's lot id (a receiver's invoice is for the giver's lot): a stand-in (task 24b).
    lot_shop = dict((await p.session.exec(select(Lot.id, Lot.shop_id).where(
        col(Lot.id).in_({d.lot_id for d in docs})))).all()) if docs and p.role not in OFFICE else {}
    return [DocumentOut.model_validate(d).model_copy(update={
        "simulated": d.move_id in sim, "reversal_needed": d.status == "exported" and d.move_id in cancelled,
        "lot_id": d.lot_id if p.role in OFFICE or lot_shop.get(d.lot_id) in p.shop_ids else lot_stand_in(d.id)})
        for d in docs]


async def _visible(p: Principal, doc: Document | None) -> Document:
    if doc is None or doc.distributor_id != p.distributor_id:
        raise not_found("document")
    if p.role in OFFICE:
        return doc
    for sid in (doc.shop_id, doc.counterparty_shop_id):
        shop = await p.session.get(Shop, sid) if sid else None
        if shop is not None and p.reads_bill_lines and sees_shop(p, shop):
            return doc
    raise not_found("document")


@router.get("/documents", response_model=DocumentPage, operation_id="list_documents", responses=responses(401, 404))
async def list_documents(shop_id: uuid.UUID | None = None, type_: str | None = Query(None, alias="type"),
                         status: str | None = None, limit: int = Query(100, ge=1, le=500),
                         p: Principal = Depends(principal)) -> DocumentPage:
    """Office: all drafts. A shop's owner or counter helper: pass `shop_id` for that shop's own documents."""
    q = select(Document).where(Document.distributor_id == p.distributor_id)
    if p.role not in OFFICE:
        shop = await p.session.get(Shop, shop_id) if shop_id else None
        if shop is None or not p.reads_bill_lines or not sees_shop(p, shop):
            raise not_found("shop")
    if shop_id:
        q = q.where((Document.shop_id == shop_id) | (Document.counterparty_shop_id == shop_id))
    if type_:
        q = q.where(Document.type == type_)
    if status:
        q = q.where(Document.status == status)
    rows = (await p.session.exec(q.order_by(col(Document.created_at).desc(), Document.number).limit(limit))).all()
    return DocumentPage(items=await _out(p, list(rows)))


@router.get("/documents/{document_id}", response_model=DocumentOut, operation_id="get_document",
            responses=responses(401, 404))
async def get_document(document_id: uuid.UUID, p: Principal = Depends(principal)) -> DocumentOut:
    return (await _out(p, [await _visible(p, await p.session.get(Document, document_id))]))[0]


async def doc_view(p: Principal, doc: Document) -> DocView:
    dist = await p.session.get(Distributor, doc.distributor_id)
    shop = await p.session.get(Shop, doc.shop_id)
    other = await p.session.get(Shop, doc.counterparty_shop_id) if doc.counterparty_shop_id else None
    assert dist is not None and shop is not None
    row = (await p.session.exec(select(Batch, CatalogueItem).join(Lot, Lot.batch_id == Batch.id).join(
        CatalogueItem, (CatalogueItem.id == Batch.item_id) & (CatalogueItem.distributor_id == Batch.distributor_id))
        .where(Lot.id == doc.lot_id))).first()
    batch, item = row if row else (None, None)
    lines = [{**ln, "category": item.category if item else "", "expiry_on": batch.expiry_on.isoformat() if batch else None}
             for ln in doc.lines]
    distributor = Party(dist.name, dist.city, dist.gstin)
    as_party = lambda s: Party(s.name, s.address, s.gstin)  # noqa: E731
    if doc.type == "clearance_bill":
        supplier, recipient = as_party(shop), as_party(other) if other else Party(FILL, "", None)
    elif doc.type == "brand_claim":
        supplier = distributor
        recipient = Party(f"Claims desk, brand of {item.name if item else 'the item'}", FILL, None)
    else:
        supplier, recipient = distributor, as_party(shop)
    simulated = bool(await simulated_moves(p.session, doc.distributor_id, [doc.move_id]))
    return DocView(type=doc.type, number=doc.number, status=doc.status,
                   issued_on=doc.created_at.astimezone(IST).date() if doc.created_at else date.today(),
                   supplier=supplier, recipient=recipient, lines=lines, synthetic=dist.is_synthetic,
                   simulated=simulated)


@router.get("/documents/{document_id}/pdf", operation_id="get_document_pdf", response_class=Response,
            responses={**responses(401, 404), 200: {"content": {"application/pdf": {}}, "description": "The draft"}})
async def document_pdf(document_id: uuid.UUID, p: Principal = Depends(principal)) -> Response:
    """The draft as a PDF, with GST fields where they apply and the draft disclaimer on top."""
    doc = await _visible(p, await p.session.get(Document, document_id))
    pdf = render(await doc_view(p, doc))
    return Response(pdf, media_type="application/pdf",
                    headers={"Content-Disposition": f'inline; filename="{doc.number}-draft.pdf"'})


@router.get("/documents/{document_id}/tally", operation_id="get_document_tally_export", response_class=Response,
            responses={**responses(401, 403, 404, 409),
                       200: {"content": {"text/csv": {}}, "description": "The Simulated Tally export (CSV)"}})
async def document_tally(document_id: uuid.UUID, p: Principal = Depends(principal)) -> Response:
    """The approved draft as the Tally import file (**Simulated**: nothing is sent to Tally). Office only, and only
    once the accountant has approved the export. Columns: `docs/TALLY_EXPORT.md`."""
    doc = await _visible(p, await p.session.get(Document, document_id))
    if p.role not in OFFICE:
        raise forbidden("Only the office downloads the Tally export.")
    if doc.status != "exported":
        raise ApiError(409, "document_not_exported", "The accountant has not approved this draft for export yet",
                       f"status {doc.status}")
    move = await p.session.get(Move, doc.move_id) if doc.move_id else None
    if move is not None and move.status == "cancelled":  # void_docs logged "reversal needed": never re-download it
        raise ApiError(409, "reversal_needed", "The move was cancelled after export: the accountant posts a reversal")
    return Response(tally_csv(await doc_view(p, doc)), media_type="text/csv",
                    headers={"Content-Disposition": f'attachment; filename="{doc.number}-tally-simulated.csv"'})


@router.post("/documents/{document_id}/approve-export", response_model=DocumentOut,
             operation_id="approve_document_export", responses=responses(401, 403, 404, 409))
async def approve_export(document_id: uuid.UUID, request: Request, idempotency_key: IdempotencyKey = None,
                         p: Principal = Depends(principal)) -> DocumentOut:
    """The accountant checked the draft and approves its export to Tally (Simulated: nothing leaves the server).
    Only an accountant; the approval is in the audit log."""
    doc = await _visible(p, await p.session.get(Document, document_id))
    if p.role != ACCOUNTANT:
        raise forbidden("Only the accountant approves a document for export.")
    shop = await p.session.get(Shop, doc.shop_id)
    assert shop is not None
    idem = await begin_idempotent(p, request, idempotency_key, body_hash(str(document_id)))

    async def mutate(route: Route) -> tuple[DocumentOut, list[EventDraft]]:
        fresh = (await p.session.exec(select(Document).where(Document.id == document_id).with_for_update()
                                      .execution_options(populate_existing=True))).one()
        if fresh.status not in ("draft", "revised"):
            raise ApiError(409, "document_not_draft", "Only a draft can be approved", f"status {fresh.status}")
        now = utcnow()
        fresh.status, fresh.approved_by_user_id, fresh.approved_at = "exported", p.id, now
        fresh.version, fresh.updated_at = fresh.version + 1, now
        p.session.add(fresh)
        sim = bool(await simulated_moves(p.session, p.distributor_id, [fresh.move_id]))
        audit(p.session, p.distributor_id, p.id, "document.export_approved", "document", fresh.id,
              {"number": fresh.number, "amount_paise": fresh.amount_paise, "export": "Simulated Tally export",
               **({"simulated": True} if sim else {})})
        ctx = Ctx(session=p.session, route=route, now=now, actor=p.id)
        shops = tuple(s for s in (fresh.shop_id, fresh.counterparty_shop_id) if s is not None)
        ctx.event("document.drafted", "document", fresh.id, doc_payload(fresh, sim), shops=shops,
                  version=fresh.version)
        return DocumentOut.model_validate(fresh).model_copy(update={"simulated": sim}), ctx.drafts

    return await route_write(request, p, shop.route_id, mutate, idem)
