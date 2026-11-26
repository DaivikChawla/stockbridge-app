"""The prototype's one-page demo (shop counter, dashboard and route on one screen), in memory.

Kept at `/` and `/api/*` until the new clients replace it (ARCHITECTURE §11). Not part of the API contract:
it is excluded from openapi.json and never touches the database.
"""
from __future__ import annotations

import uuid
from pathlib import Path

from fastapi import APIRouter, HTTPException
from fastapi.responses import FileResponse
from pydantic import BaseModel

from agent.agent import RouteAgent, day_str
from app.seed import demo_data
from app.seed.catalogue import BY_ID
from capture import capture, checksum
from speech import llm

router = APIRouter(include_in_schema=False)
UI = Path(__file__).parent / "static" / "index.html"

STATE: dict = {}


def reset() -> None:
    twin = demo_data.build()
    STATE.update(twin=twin, agent=RouteAgent(twin), pending_sales={}, bills=[])


reset()


@router.get("/")
def index() -> FileResponse:
    return FileResponse(UI)


@router.get("/api/state")
def state() -> dict:
    twin, agent = STATE["twin"], STATE["agent"]
    snap = twin.snapshot()
    for r in snap["at_risk"]:
        r["item"] = BY_ID[r["item_id"]].label
        r["shop"] = twin.shops[r["shop_id"]].name
        r["expiry"] = day_str(twin.today + r["days_to_expiry"])
    stock = [{"item_id": i, "item": BY_ID[i].label, "qty": twin.stock("sharma", i),
              "cover": None if twin.rate("sharma", i) == 0 else round(twin.days_of_cover("sharma", i), 1)}
             for i in sorted({l.item_id for l in twin.lots if l.shop_id == "sharma"})]
    return {**snap, "agent": agent.state(), "bills": STATE["bills"][-8:], "sharma_stock": stock,
            "llm": llm.available(), "samples": demo_data.SAMPLE_SALES,
            "whatif": {"no_action_30d": twin.simulate_expiry(30)}}


class Sale(BaseModel):
    transcript: str
    amount: int | None = None
    shop_id: str = "sharma"


@router.post("/api/sale")
def sale(s: Sale) -> dict:
    lines, parser = capture.parse(s.transcript)
    res = checksum.reconcile(lines, s.amount)
    sid = uuid.uuid4().hex[:8]
    STATE["pending_sales"][sid] = {"lines": lines, "amount": s.amount, "shop_id": s.shop_id, "transcript": s.transcript}
    out = {"sale_id": sid, "parser": parser, "lines": [ln.to_dict() for ln in lines], **res.to_dict()}
    if res.status == "match":
        out["saved"] = _save(sid, res.bill)
    return out


class Answer(BaseModel):
    sale_id: str
    line: int | None = None
    item_id: str | None = None
    confirm: bool = False


@router.post("/api/sale/answer")
def sale_answer(a: Answer) -> dict:
    p = STATE["pending_sales"].get(a.sale_id)
    if not p:
        raise HTTPException(404, "unknown sale")
    lines = p["lines"]
    if a.item_id is not None and a.line is not None:
        lines = checksum.apply_answer(lines, a.line, a.item_id)
        p["lines"] = lines
    res = checksum.reconcile(lines, p["amount"])
    out = {"sale_id": a.sale_id, "lines": [ln.to_dict() for ln in lines], **res.to_dict()}
    if res.status == "match" or (res.status == "cash_confirm" and a.confirm):
        out["saved"] = _save(a.sale_id, res.bill)
    return out


def _save(sid: str, bill: list[dict]) -> dict:
    p = STATE["pending_sales"].pop(sid)
    twin = STATE["twin"]
    for b in bill:
        twin.record_sale(p["shop_id"], b["item_id"], b["qty"])
    rec = {"sale_id": sid, "transcript": p["transcript"], "amount": p["amount"], "bill": bill,
           "total": sum(b["price"] * b["qty"] for b in bill)}
    STATE["bills"].append(rec)
    return rec


@router.post("/api/agent/cycle")
def cycle() -> dict:
    STATE["agent"].run_cycle()
    return state()


class Reply(BaseModel):
    request_id: str
    accept_qty: int


@router.post("/api/agent/respond")
def respond(r: Reply) -> dict:
    STATE["agent"].respond(r.request_id, r.accept_qty)
    return state()


class WhatIf(BaseModel):
    days: int = 30
    demand_multiplier: float = 1.0


@router.post("/api/whatif")
def whatif(w: WhatIf) -> dict:
    return STATE["twin"].simulate_expiry(w.days, w.demand_multiplier)


@router.post("/api/reset")
def do_reset() -> dict:
    reset()
    return state()
