"""Issue #60: a draft that rests on a Simulated answer says so everywhere: the API, the live event, the PDF and the
Simulated Tally export. A draft from the owners' own answers does not."""
from __future__ import annotations

import re
import zlib

import pytest
from sqlmodel import select

from app.db import sessionmaker
from app.models.tables import AuditEvent, Event, Move
from tests import agent_helpers as h
from tests.demo_ids import ACCOUNTANT, ADMIN, ROUTE_ID, SHARMA_OWNER

pytestmark = pytest.mark.db


@pytest.fixture(autouse=True)
def _fresh_code_limiter():
    """These tests sign every owner in; earlier tests in the run may have used up a phone's 5 codes a window."""
    from app.api import auth

    auth._sent.clear()
    auth._failed.clear()


def pdf_text(pdf: bytes) -> str:
    """The PDF's page streams, inflated (fpdf2 compresses them)."""
    out = []
    for raw in re.findall(rb"stream\r?\n(.*?)\r?\nendstream", pdf, re.S):
        try:
            out.append(zlib.decompress(raw).decode("latin-1"))
        except zlib.error:
            out.append(raw.decode("latin-1"))
    return "\n".join(out)


async def _all_simulated(client, admin, cid) -> None:
    while reqs := await h.pending(cid):
        for r in reqs:
            res = await client.post(f"/v1/demo/requests/{r.id}/answer", headers=admin, json={"accepted_qty": r.qty})
            assert res.status_code == 200, res.text
        await h.run()


async def _answer_all(client, login, cid, simulate) -> None:
    """Answer every request until the cycle settles: `simulate(req)` True means the demo panel answers it.
    Owners' sign-ins are kept, so the per-phone code limiter (5 in 10 minutes) is never hit."""
    heads: dict[str, dict[str, str]] = {}

    async def as_(phone: str) -> dict[str, str]:
        if phone not in heads:
            heads[phone] = await login(phone)
        return heads[phone]

    for _ in range(30):
        reqs = await h.pending(cid)
        if not reqs:
            return
        for r in reqs:
            if simulate(r):
                url, who = f"/v1/demo/requests/{r.id}/answer", await as_(ADMIN)
            else:
                url, who = f"/v1/requests/{r.id}/answer", await as_(await h.owner_phone_of(r.shop_id))
            res = await client.post(url, headers=who, json={"accepted_qty": r.qty})
            assert res.status_code == 200, res.text
        await h.run()


async def _move_docs(client, admin) -> list[dict]:
    docs = (await client.get("/v1/documents", headers=admin)).json()["items"]
    return [d for d in docs if d["type"] != "brand_claim"]


async def test_drafts_from_simulated_answers_say_simulated(seeded, client, login):
    cid = await h.start(client, login)
    admin = await login(ADMIN)
    await _all_simulated(client, admin, cid)
    docs = await _move_docs(client, admin)
    assert docs and all(d["simulated"] is True for d in docs)
    moves = (await client.get(f"/v1/routes/{ROUTE_ID}/moves", headers=admin)).json()["items"]
    approved = [m for m in moves if m["status"] == "approved"]
    assert approved and all(m["simulated"] is True for m in approved)  # the weekly figure says Simulated too
    detail = (await client.get(f"/v1/agent-cycles/{cid}", headers=admin)).json()["moves"]
    assert {m["id"] for m in detail if m["simulated"]} >= {m["id"] for m in approved}  # same flag on both endpoints
    claims = [d for d in (await client.get("/v1/documents", headers=admin)).json()["items"]
              if d["type"] == "brand_claim"]
    assert all(d["simulated"] is False for d in claims)  # a claim rests on no answer
    one = docs[0]
    assert (await client.get(f"/v1/documents/{one['id']}", headers=admin)).json()["simulated"] is True
    pdf = await client.get(f"/v1/documents/{one['id']}/pdf", headers=admin)
    assert pdf.status_code == 200 and "SIMULATED APPROVAL" in pdf_text(pdf.content)

    async with sessionmaker()() as s:  # the first live event already carries it
        evs = (await s.exec(select(Event).where(Event.type == "document.drafted"))).all()
        drafted = [e for e in evs if e.payload.get("document_id") == one["id"]]
        assert drafted and all(e.payload["simulated"] is True for e in drafted)

    acct = await login(ACCOUNTANT)
    early = await client.get(f"/v1/documents/{one['id']}/tally", headers=acct)
    assert early.status_code == 409  # not approved for export yet
    ok = await client.post(f"/v1/documents/{one['id']}/approve-export", headers={**acct, "Idempotency-Key":
                                                                                    "6f1d0c6e-8a43-4c55-9a77-1b8f7a0c2d11"})
    assert ok.status_code == 200, ok.text
    assert ok.json()["status"] == "exported" and ok.json()["simulated"] is True
    csv = await client.get(f"/v1/documents/{one['id']}/tally", headers=acct)
    assert csv.status_code == 200 and csv.headers["content-type"].startswith("text/csv")
    header, *rows = csv.text.strip().splitlines()
    assert header.startswith("export,voucher_type") and header.endswith("simulated_approval")
    assert rows and all(r.startswith("Simulated Tally export,") and r.endswith(",yes") for r in rows)
    async with sessionmaker()() as s:
        exp = (await s.exec(select(AuditEvent).where(AuditEvent.action == "document.export_approved"))).one()
        assert exp.detail["simulated"] is True
    assert ok.json()["reversal_needed"] is False

    # Exported, then the move is cancelled: the list says a reversal is needed and the file is no longer served.
    async with sessionmaker()() as s:
        m = await s.get(Move, one["move_id"])
        m.status = "cancelled"
        s.add(m)
        await s.commit()
    got = (await client.get(f"/v1/documents/{one['id']}", headers=acct)).json()
    assert got["status"] == "exported" and got["reversal_needed"] is True
    gone = await client.get(f"/v1/documents/{one['id']}/tally", headers=acct)
    assert gone.status_code == 409 and gone.json()["code"] == "reversal_needed"


async def _what_if(client, admin) -> list[dict]:
    r = await client.post(f"/v1/routes/{ROUTE_ID}/what-if", headers=admin, json={})
    assert r.status_code == 200, r.text
    return r.json()["lots"]


async def test_what_if_labels_savings_from_simulated_yeses(seeded, client, login):
    """Units already approved on a Simulated yes are counted apart, so the page never shows them as real savings."""
    cid = await h.start(client, login)
    admin = await login(ADMIN)
    await _all_simulated(client, admin, cid)
    lots = await _what_if(client, admin)
    assert sum(lt["approved_qty"] for lt in lots) > 0
    for lt in lots:
        assert lt["simulated_approved_qty"] == lt["approved_qty"] <= lt["moved_qty"]


async def test_what_if_savings_from_owners_are_not_simulated(seeded, client, login):
    cid = await h.start(client, login)
    await _answer_all(client, login, cid, lambda r: False)
    lots = await _what_if(client, await login(ADMIN))
    assert sum(lt["approved_qty"] for lt in lots) > 0
    assert all(lt["simulated_approved_qty"] == 0 and lt["approved_qty"] <= lt["moved_qty"] for lt in lots)


async def test_drafts_from_the_owners_answers_are_not_simulated(seeded, client, login):
    cid = await h.start(client, login)
    await _answer_all(client, login, cid, lambda r: False)
    admin = await login(ADMIN)
    docs = await _move_docs(client, admin)
    assert docs and all(d["simulated"] is False for d in docs)
    moves = (await client.get(f"/v1/routes/{ROUTE_ID}/moves", headers=admin)).json()["items"]
    assert moves and all(m["simulated"] is False for m in moves)
    # The order the 500-row cap relies on: newest van day first, newest move first within a day, no van day last.
    # (Two stable sorts: by id descending, then by van day descending, where "" puts no van day last.)
    expected = sorted(sorted(moves, key=lambda m: m["id"], reverse=True), key=lambda m: m["run_on"] or "", reverse=True)
    assert [m["id"] for m in moves] == [m["id"] for m in expected]
    pdf = await client.get(f"/v1/documents/{docs[0]['id']}/pdf", headers=admin)
    assert "SIMULATED APPROVAL" not in pdf_text(pdf.content)
    assert "DRAFT for the accountant" in pdf_text(pdf.content)  # the reader itself works


async def test_one_simulated_yes_marks_the_move(seeded, client, login):
    """The holder answered for real, the receiver's yes was Simulated: the move's drafts are Simulated."""
    cid = await h.start(client, login)
    await _answer_all(client, login, cid, lambda r: r.kind != "give")
    admin = await login(ADMIN)
    docs = await _move_docs(client, admin)
    assert docs and all(d["simulated"] is True for d in docs)
    moves_url = f"/v1/routes/{ROUTE_ID}/moves"
    listed = {m["id"]: m["simulated"] for m in (await client.get(moves_url, headers=admin)).json()["items"]}
    detail = {m["id"]: m["simulated"] for m in (await client.get(f"/v1/agent-cycles/{cid}", headers=admin)).json()["moves"]}
    assert detail and all(listed[k] == v for k, v in detail.items())  # one flag, both endpoints
    assert all(detail[d["move_id"]] for d in docs)  # one Simulated yes marks the move


async def test_tally_and_what_if_are_office_and_admin_only(seeded, client, login):
    owner = await login(SHARMA_OWNER)
    acct = await login(ACCOUNTANT)
    from tests.demo_ids import ROUTE_ID

    assert (await client.post(f"/v1/routes/{ROUTE_ID}/what-if", headers=acct, json={})).status_code == 403
    assert (await client.post(f"/v1/routes/{ROUTE_ID}/what-if", headers=owner, json={})).status_code in (403, 404)
    assert (await client.get("/v1/evals", headers=owner)).status_code == 403
    assert (await client.get("/v1/evals", headers=acct)).status_code == 200
