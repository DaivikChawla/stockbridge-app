"""The shop app's inbox (task 22): one request by id, every state for past offers, and the optional reason for a No."""
from __future__ import annotations

import pytest
from sqlmodel import select

from app.db import sessionmaker
from app.models.tables import AgentCycle, Answer, AuditEvent
from tests import agent_helpers as h
from tests.demo_ids import ACCOUNTANT, ADMIN, BANSAL_OWNER, SHARMA_OWNER

pytestmark = pytest.mark.db


async def test_get_one_request_has_the_inbox_access(seeded, client, login):
    await h.start(client, login)
    req = (await h.pending())[0]
    owner = await login(await h.owner_phone_of(req.shop_id))
    r = await client.get(f"/v1/requests/{req.id}", headers=owner)
    assert r.status_code == 200, r.text
    body = r.json()
    assert body["id"] == str(req.id) and body["qty"] == req.qty and body["decline_reason"] is None
    assert (await client.get(f"/v1/requests/{req.id}", headers=await login(ADMIN))).status_code == 200
    assert (await client.get(f"/v1/requests/{req.id}", headers=await login(ACCOUNTANT))).status_code == 404
    other = BANSAL_OWNER if await h.owner_phone_of(req.shop_id) != BANSAL_OWNER else SHARMA_OWNER
    assert (await client.get(f"/v1/requests/{req.id}", headers=await login(other))).status_code == 404


async def test_decline_reason_is_kept_and_only_goes_with_a_no(seeded, client, login):
    cid = await h.start(client, login)
    take = next(r for r in await h.pending(cid) if r.kind == "take")
    owner = await login(await h.owner_phone_of(take.shop_id))
    url = f"/v1/requests/{take.id}/answer"
    bad = await client.post(url, headers=owner, json={"accepted_qty": take.qty, "reason": "no_space"})
    assert bad.status_code == 422
    assert (await client.post(url, headers=owner, json={"accepted_qty": 0, "reason": "sold_out"})).status_code == 422
    out = await h.answer(client, login, take, 0, reason="no_space")
    assert out["status"] == "declined" and out["accepted_qty"] == 0 and out["decline_reason"] == "no_space"
    async with sessionmaker()() as s:
        ans = (await s.exec(select(Answer).where(Answer.request_id == take.id))).one()
        assert ans.reason == "no_space"
        audit = (await s.exec(select(AuditEvent).where(AuditEvent.entity_id == take.id,
                                                       AuditEvent.action == "request.declined"))).one()
        assert audit.detail["reason"] == "no_space"
        cycle = await s.get(AgentCycle, cid)
        assert any("no space on the shelf" in t["msg"] for t in cycle.trace if t["step"] == "decline")


async def test_status_all_lists_past_offers(seeded, client, login):
    cid = await h.start(client, login)
    take = next(r for r in await h.pending(cid) if r.kind == "take")
    await h.answer(client, login, take, 0)
    owner = await login(await h.owner_phone_of(take.shop_id))
    shop = take.shop_id
    waiting = (await client.get(f"/v1/shops/{shop}/requests", headers=owner)).json()["items"]
    assert str(take.id) not in {r["id"] for r in waiting}
    every = (await client.get(f"/v1/shops/{shop}/requests", params={"status": "all"}, headers=owner)).json()["items"]
    answered = next(r for r in every if r["id"] == str(take.id))
    assert answered["status"] == "declined" and answered["decline_reason"] is None
    stamps = [r["created_at"] for r in every]
    assert stamps == sorted(stamps, reverse=True)


async def test_a_take_never_carries_giver_fields(seeded, client, login):
    """Even if a giver's field reached a take's stored params, REST and the shop's event feed drop it."""
    from app.models.tables import Request as AskRow

    cid = await h.start(client, login)
    take = next(r for r in await h.pending(cid) if r.kind == "take")
    async with sessionmaker()() as s:
        row = await s.get(AskRow, take.id)
        row.message_params = {**row.message_params, "holder_name": "Sri Sai Super Mart", "holder_weekly_sales": 1}
        s.add(row)
        await s.commit()
    owner = await login(await h.owner_phone_of(take.shop_id))
    for url in (f"/v1/requests/{take.id}", f"/v1/shops/{take.shop_id}/requests"):
        text = (await client.get(url, headers=owner)).text
        assert "holder_name" not in text and "Sri Sai Super Mart" not in text and "holder_weekly_sales" not in text
    await h.answer(client, login, take, take.qty)
    events = (await client.get(f"/v1/shops/{take.shop_id}/events", headers=owner)).text
    assert "holder_name" not in events and "holder_weekly_sales" not in events


async def test_documents_come_with_the_answered_request(seeded, client, login):
    from app.models.tables import Document

    cid = await h.start(client, login)
    await h.answer_all(client, login, cid, lambda r: r.qty)
    owner_of: dict = {}
    for r in await h.requests_of(cid):
        if r.status != "accepted":
            continue
        phone = owner_of.setdefault(r.shop_id, await h.owner_phone_of(r.shop_id))
        body = (await client.get(f"/v1/requests/{r.id}", headers=await login(phone))).json()
        async with sessionmaker()() as s:
            for did in body["document_ids"]:
                d = await s.get(Document, did)
                # Only drafts issued to this shop: a receiver never gets the giver's credit note or clearance bill
                # (that PDF names the giving shop).
                assert d.shop_id == r.shop_id
                if r.kind == "take":
                    assert d.type == "invoice"
                    assert d.move_id == r.move_id
    every = [d for r in await h.requests_of(cid) if r.status == "accepted"
             for d in (await client.get(f"/v1/requests/{r.id}",
                                        headers=await login(owner_of[r.shop_id]))).json()["document_ids"]]
    assert every  # a settled cycle drafted at least one document someone can open from their history


async def test_an_offer_past_its_deadline_is_closed_to_a_late_tap(seeded, client, login):
    from datetime import timedelta

    from app.models.base import utcnow
    from app.models.tables import Request as AskRow

    cid = await h.start(client, login)
    take = next(r for r in await h.pending(cid) if r.kind == "take")
    async with sessionmaker()() as s:
        row = await s.get(AskRow, take.id)
        row.expires_at = utcnow() - timedelta(minutes=1)
        s.add(row)
        await s.commit()
    owner = await login(await h.owner_phone_of(take.shop_id))
    r = await client.post(f"/v1/requests/{take.id}/answer", headers=owner, json={"accepted_qty": take.qty})
    assert r.status_code == 409 and r.json()["code"] == "request_closed"


async def test_a_take_never_carries_the_givers_lot_id_to_the_receiver(seeded, client, login):
    """Task 24b (minimal data): the receiving shop gets a stable stand-in for the giver's lot, never its id; a give
    keeps its own lot id; the office still sees the real one."""
    cid = await h.start(client, login)
    pending = await h.pending(cid)
    take = next(r for r in pending if r.kind == "take")
    give = next(r for r in pending if r.kind == "give")
    owner = await login(await h.owner_phone_of(take.shop_id))
    one = (await client.get(f"/v1/requests/{take.id}", headers=owner)).json()
    listed = next(r for r in (await client.get(f"/v1/shops/{take.shop_id}/requests", headers=owner)).json()["items"]
                  if r["id"] == str(take.id))
    assert one["lot_id"] != str(take.lot_id) and listed["lot_id"] == one["lot_id"]
    giver = await login(await h.owner_phone_of(give.shop_id))
    assert (await client.get(f"/v1/requests/{give.id}", headers=giver)).json()["lot_id"] == str(give.lot_id)
    office = (await client.get(f"/v1/requests/{take.id}", headers=await login(ADMIN))).json()
    assert office["lot_id"] == str(take.lot_id)


async def test_a_receivers_documents_never_carry_the_givers_lot_id(seeded, client, login):
    """Task 24b: a document a shop can read names another shop's lot only by a stand-in; the office sees the lot."""
    from app.models.tables import Document, Lot

    async with sessionmaker()() as s:
        lot = (await s.exec(select(Lot))).first()
        other = await s.get(Lot, lot.id)
        doc = (await s.exec(select(Document).where(Document.lot_id == other.id))).first()
    if doc is None:  # no draft yet: run a cycle to a committed move
        cid = await h.start(client, login)
        for r in await h.pending(cid):
            await h.answer(client, login, r, r.qty)
        async with sessionmaker()() as s:
            doc = (await s.exec(select(Document).where(Document.counterparty_shop_id.is_not(None)))).first()  # type: ignore[union-attr]
            lot = await s.get(Lot, doc.lot_id)
    viewer = doc.shop_id if doc.shop_id != lot.shop_id else doc.counterparty_shop_id
    if viewer is None:
        pytest.skip("no document with a counterparty in this seed")
    owner = await login(await h.owner_phone_of(viewer))
    seen = (await client.get(f"/v1/documents/{doc.id}", headers=owner)).json()
    assert seen["lot_id"] != str(lot.id)
    assert (await client.get(f"/v1/documents/{doc.id}", headers=await login(ADMIN))).json()["lot_id"] == str(lot.id)


async def test_a_stored_answer_reply_is_masked_on_replay(seeded, client, login):
    """Task 24b: a receiver's retry of an answer returns the stored reply with the giver's lot masked, even a reply
    stored before the masking (simulated here by writing the real lot id into the stored body)."""
    import uuid as _uuid

    from app.models.tables import IdempotencyRecord

    cid = await h.start(client, login)
    take = next(r for r in await h.pending(cid) if r.kind == "take")
    owner = await login(await h.owner_phone_of(take.shop_id))
    key = {"Idempotency-Key": str(_uuid.uuid4())}
    url = f"/v1/requests/{take.id}/answer"
    first = await client.post(url, headers={**owner, **key}, json={"accepted_qty": 0})
    assert first.status_code == 200 and first.json()["lot_id"] != str(take.lot_id)
    async with sessionmaker()() as s:
        rec = (await s.exec(select(IdempotencyRecord).where(
            IdempotencyRecord.key == _uuid.UUID(key["Idempotency-Key"])))).one()
        rec.response_body = {**rec.response_body, "lot_id": str(take.lot_id)}  # as stored before task 24b
        s.add(rec)
        await s.commit()
    again = await client.post(url, headers={**owner, **key}, json={"accepted_qty": 0})
    assert again.status_code == 200 and again.headers.get("Idempotent-Replayed") == "true"
    assert again.json()["lot_id"] == first.json()["lot_id"]
