"""Owner messages: the rendered text, the voice reply, and questions about a request (prompt 16).

Who: the request's own shop (its owner and counter helpers) and the distributor admin, exactly as for the
inbox. The accountant, drivers and café helpers get 404 (requests quote the shop's selling rate). A bill's
voice reply follows the bill rule: only the shop's owner and counter helpers.

The owner messaging agent (`messaging/explain.py`) answers from that one request's data: Lyzr if configured,
else the NIM model, else a template. Which one answered goes in the agent trace and the audit log; the
question text is not stored. No database transaction is open while a model or Sarvam is called.
"""
from __future__ import annotations

import asyncio
import time
import uuid
from collections import deque
from typing import Annotated, Literal

from fastapi import APIRouter, Depends, Request
from fastapi.responses import Response
from pydantic import BaseModel, Field
from sqlmodel import select

from app.agent.service import Ctx
from app.api.agent import shop_for_own_data
from app.authz import ACCOUNTANT, ADMIN, Principal, principal, sees_shop
from app.errors import ApiError, not_found, responses
from app.models.base import utcnow
from app.models.enums import Locale, Role
from app.models.tables import AgentCycle, Answer, AppUser, CatalogueItem, Proposal, Sale, SaleLine, Shop
from app.models.tables import Request as AskRow
from app.writes import EventDraft, audit, route_write
from messaging import explain, lyzr
from messaging import templates as T
from speech import llm, tts

router = APIRouter(prefix="/v1", tags=["messages"])

ASK_PER_MIN = 10
MAX_EXPLAIN_LINES = 50  # per cycle; later questions go to the audit log only
TTS_MISSES_PER_MIN = 6
_ask_log: dict[uuid.UUID, deque[float]] = {}
_tts_log: dict[uuid.UUID, deque[float]] = {}
WHO = {"lyzr": "Lyzr", "nim": "the NIM model", "template": "a template (no model)"}


def _limit(book: dict[uuid.UUID, deque[float]], user: uuid.UUID, per_min: int) -> None:
    now = time.monotonic()
    for u in [u for u, d in book.items() if not d or now - d[-1] > 60]:
        del book[u]  # forget users idle for a minute (per process: one API process, ADR-010)
    q = book.setdefault(user, deque())
    while q and now - q[0] > 60:
        q.popleft()
    if len(q) >= per_min:
        raise ApiError(429, "rate_limited", "Too many requests", "Try again in a minute",
                       headers={"Retry-After": "60"})
    q.append(now)


class MessageOut(BaseModel):
    key: str = Field(description="The template key that was rendered (request.give.take_back, sale.saved …)")
    locale: Locale
    text: str
    needs_native_review: bool = Field(description="Hindi wording not yet checked by a native speaker")
    needs_brand_review: bool = Field(description="Wording not yet checked against the brand voice guide")
    tts_available: bool = Field(description="False: hide Listen (no voice service configured)")


class AskIn(BaseModel):
    question: str = Field(min_length=1, max_length=explain.MAX_QUESTION, pattern=r"\S")
    locale: Locale | None = Field(None, description="Reply language; default the caller's own")
    history: list[Annotated[str, Field(max_length=explain.MAX_QUESTION)]] = Field(
        default_factory=list, max_length=explain.MAX_HISTORY,
                               description="The owner's earlier questions about this request (answers are not sent "
                                           "back, so they can't be forged)")


class AskOut(BaseModel):
    answer: str
    answered_by: Literal["lyzr", "nim", "template"]
    locale: Locale
    simulated: Literal[False] = False


# ---------------------------------------------------------------- loading


async def _request_for(p: Principal, request_id: uuid.UUID) -> tuple[AskRow, Shop]:
    req = await p.session.get(AskRow, request_id)
    if req is None or req.distributor_id != p.distributor_id:
        raise not_found("request")
    shop = await shop_for_own_data(p, req.shop_id)
    if p.role == ACCOUNTANT:
        raise not_found("request")
    return req, shop


async def _item_names(p: Principal, item_id: str | None) -> dict[str, str]:
    if not item_id:
        return {}
    item = await p.session.get(CatalogueItem, (p.distributor_id, item_id))
    return T.local_item_names(item.local_names) if item else {}


def _locale(p: Principal, locale: Locale | None) -> str:
    return (locale.value if locale else None) or (p.user.locale if p.user.locale in T.LOCALES else "en")


def _mode(req: AskRow) -> str:
    return req.message_key.rsplit(".", 1)[-1]


async def render_request(p: Principal, req: AskRow, locale: str) -> T.Rendered:
    """The message for the request's current state, from its stored params only."""
    names = await _item_names(p, req.message_params.get("item_id"))
    params = req.message_params
    if req.status == "pending":
        return T.render(req.message_key, locale, params, item_names=names)
    base = {"qty": req.qty, "item": params.get("item", "")}
    row = (await p.session.exec(select(Answer, AppUser.role).join(AppUser, AppUser.id == Answer.user_id)
                                .where(Answer.request_id == req.id))).first()
    ans, role = row if row else (None, None)
    # A demo answer from the dashboard never reads to the owner as their own "you said yes".
    simulated = ans is not None and role != Role.shop_owner
    if req.status in ("accepted", "partial"):
        return T.render("request.answered_simulated" if simulated else "request.answered", locale,
                        {**base, "accepted_qty": ans.accepted_qty if ans else req.qty}, item_names=names)
    if req.status == "declined" and simulated:
        return T.render("request.declined_simulated", locale, base, item_names=names)
    key = {"declined": "request.declined", "expired": "request.expired"}.get(req.status, "request.changed")
    return T.render(key, locale, base, item_names=names)


async def render_sale(p: Principal, sale: Sale, locale: str) -> T.Rendered:
    lines = len((await p.session.exec(select(SaleLine.id).where(SaleLine.sale_id == sale.id))).all())
    params = {"total_paise": sale.total_paise, "paid_paise": sale.paid_paise or 0, "lines": lines}
    return T.render(f"sale.{sale.status}", locale, params)


def _out(r: T.Rendered) -> MessageOut:
    return MessageOut(key=r.key, locale=Locale(r.locale), text=r.text, needs_native_review=r.needs_native_review,
                      needs_brand_review=r.needs_brand_review, tts_available=tts.available())


async def _audio(p: Principal, r: T.Rendered) -> Response:
    if not tts.available():
        raise ApiError(503, "tts_unavailable", "Voice reply is unavailable", "not_configured")
    path = tts.cache_path(tts.cache_key(*_tts_id(), r.locale, r.text[:tts.MAX_CHARS]))
    if not await asyncio.to_thread(path.exists):
        _limit(_tts_log, p.id, TTS_MISSES_PER_MIN)  # only live calls count: replays from cache are free
    if p.session.in_transaction():
        await p.session.commit()  # no pooled connection held while Sarvam works
    try:
        audio, cached = await tts.speak(r.text, r.locale)
    except tts.TtsUnavailable as exc:
        raise ApiError(503, "tts_unavailable", "Voice reply is unavailable", exc.reason) from None
    return Response(content=audio, media_type="audio/wav",
                    headers={"Cache-Control": "private, max-age=86400", "X-Audio-Cache": "hit" if cached else "miss"})


def _tts_id() -> tuple[str, str]:
    from app.config import get_settings

    s = get_settings()
    return s.sarvam_tts_model, s.sarvam_tts_speaker


AUDIO = {200: {"content": {"audio/wav": {}}, "description": "The message read aloud (WAV)"},
         **responses(401, 404, 422, 429, 503)}


# ---------------------------------------------------------------- endpoints


@router.get("/requests/{request_id}/message", response_model=MessageOut, operation_id="get_request_message",
            tags=["requests"], responses=responses(401, 404, 422))
async def request_message(request_id: uuid.UUID, locale: Locale | None = None,
                          p: Principal = Depends(principal)) -> MessageOut:
    """The request as the owner reads it, in their language (or `locale`), for its current state."""
    req, _ = await _request_for(p, request_id)
    return _out(await render_request(p, req, _locale(p, locale)))


@router.get("/requests/{request_id}/audio", response_class=Response, operation_id="get_request_audio",
            tags=["requests"], responses=AUDIO)
async def request_audio(request_id: uuid.UUID, locale: Locale | None = None,
                        p: Principal = Depends(principal)) -> Response:
    """Listen: the request read aloud (Sarvam Bulbul), cached per message. 503 `tts_unavailable` → hide Listen."""
    req, _ = await _request_for(p, request_id)
    return await _audio(p, await render_request(p, req, _locale(p, locale)))


@router.get("/sales/{sale_id}/audio", response_class=Response, operation_id="get_sale_audio", tags=["sales"],
            responses=AUDIO)
async def sale_audio(sale_id: uuid.UUID, locale: Locale | None = None, p: Principal = Depends(principal)) -> Response:
    """The bill outcome read aloud ("Bill saved: ₹50, 2 items"). Only the shop's owner and counter helpers."""
    sale = await p.session.get(Sale, sale_id)
    shop = await p.session.get(Shop, sale.shop_id) if sale else None
    if sale is None or shop is None or sale.distributor_id != p.distributor_id or not p.reads_bill_lines \
            or not sees_shop(p, shop):
        raise not_found("sale")
    return await _audio(p, await render_sale(p, sale, _locale(p, locale)))


@router.get("/sales/{sale_id}/message", response_model=MessageOut, operation_id="get_sale_message", tags=["sales"],
            responses=responses(401, 404, 422))
async def sale_message(sale_id: uuid.UUID, locale: Locale | None = None, p: Principal = Depends(principal)) -> MessageOut:
    sale = await p.session.get(Sale, sale_id)
    shop = await p.session.get(Shop, sale.shop_id) if sale else None
    if sale is None or shop is None or sale.distributor_id != p.distributor_id or not p.reads_bill_lines \
            or not sees_shop(p, shop):
        raise not_found("sale")
    return _out(await render_sale(p, sale, _locale(p, locale)))


@router.post("/requests/{request_id}/ask", response_model=AskOut, operation_id="ask_about_request",
             tags=["requests"], responses=responses(401, 404, 422, 429))
async def ask(request_id: uuid.UUID, body: AskIn, request: Request, p: Principal = Depends(principal)) -> AskOut:
    """Ask about this request ("kyun bhejna hai?", "credit note kab milega?"). Answered from this request's
    data only, by Lyzr if configured, else the NIM model, else a template. Not idempotent: a question changes
    no data, and asking again asks again."""
    req, shop = await _request_for(p, request_id)
    _limit(_ask_log, p.id, ASK_PER_MIN)
    locale = _locale(p, body.locale)
    facts = explain.OfferFacts(key=req.message_key, kind=req.kind, mode=_mode(req), status=req.status, qty=req.qty,
                               params=dict(req.message_params),
                               item_names=await _item_names(p, req.message_params.get("item_id")))
    # Other shops' names are used only by the output check, never in a prompt, log or trace.
    others = list((await p.session.exec(select(Shop.name).where(Shop.route_id == shop.route_id,
                                                                 Shop.id != shop.id))).all())
    if p.session.in_transaction():
        await p.session.commit()
    user_ref = f"shop-{shop.id}"
    lyzr_model = ((lambda s, u: lyzr.chat(s + "\n\n" + u, user_ref=user_ref)) if lyzr.available() else None)
    nim_model = ((lambda s, u: (r := llm.chat_text(s, u), "ok" if r else "error")) if llm.available() else None)
    ans = await asyncio.to_thread(explain.answer, facts, locale, body.question, body.history, lyzr=lyzr_model,
                                  nim=nim_model, other_shop_names=others, own_shop_name=shop.name)

    async def mutate(route) -> tuple[AskOut, list[EventDraft]]:
        prop = await p.session.get(Proposal, req.proposal_id)
        assert prop is not None
        cycle = (await p.session.exec(select(AgentCycle).where(AgentCycle.id == prop.cycle_id).with_for_update()
                                      .execution_options(populate_existing=True))).one()
        ctx = Ctx(session=p.session, route=route, now=utcnow(), actor=p.id)
        skipped = "; ".join(f"{WHO[w].split(' (')[0]}: {why.replace('_', ' ')}" for w, why in ans.tried)
        who = shop.name if p.role != ADMIN else f"The office (for {shop.name})"
        # A busy shop can't grow the trace without end: past the cap, the audit row alone records the question.
        if sum(1 for t in cycle.trace if t.get("step") == "explain") < MAX_EXPLAIN_LINES:
            item = req.message_params.get("item", "an item")
            ctx.step(cycle, "explain", f"{who} asked about {req.qty} × {item}. Answered by {WHO[ans.answered_by]}"
                     + (f" ({skipped})." if skipped else "."), prop.round, request_id=str(req.id),
                     answered_by=ans.answered_by, skipped=[{"by": w, "reason": why} for w, why in ans.tried],
                     locale=ans.locale)
        audit(p.session, p.distributor_id, p.id, "message.explained", "request", req.id,
              {"shop_id": shop.id, "asked_by_role": p.role.value, "answered_by": ans.answered_by,
               "skipped": [list(t) for t in ans.tried], "locale": ans.locale})
        return AskOut(answer=ans.text, answered_by=ans.answered_by, locale=Locale(ans.locale)), ctx.drafts

    return await route_write(request, p, shop.route_id, mutate)

