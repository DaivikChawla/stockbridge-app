"""Documents (PDF drafts, accountant-only export), reorder within the budget, and the khata over the API."""
from __future__ import annotations

import pytest
from sqlmodel import select

from app.db import sessionmaker
from app.models.tables import AuditEvent, Shop
from tests import agent_helpers as h
from tests.demo_ids import ACCOUNTANT, ADMIN, BANSAL, BANSAL_OWNER, CAFE_HELPER, DHILLON, SHARMA, SHARMA_OWNER

pytestmark = pytest.mark.db


async def _settled_cycle(client, login):
    cid = await h.start(client, login)
    await h.answer_all(client, login, cid, lambda r: r.qty)
    return cid


async def test_document_pdfs_render_with_gst_fields_and_draft_label(seeded, client, login):
    await _settled_cycle(client, login)
    admin = await login(ADMIN)
    docs = (await client.get("/v1/documents", headers=admin)).json()["items"]
    kinds = {d["type"] for d in docs}
    assert {"brand_claim", "credit_note", "invoice", "clearance_bill"} <= kinds
    for kind in ("brand_claim", "credit_note", "invoice", "clearance_bill"):
        d = next(x for x in docs if x["type"] == kind)
        assert d["status"] == "draft" and d["label"] == "Draft for the accountant"
        r = await client.get(f"/v1/documents/{d['id']}/pdf", headers=admin)
        assert r.status_code == 200 and r.headers["content-type"] == "application/pdf"
        assert r.content.startswith(b"%PDF") and len(r.content) > 1000
    from app.api.documents import doc_view
    from app.authz import load_principal
    from docs_gen.pdf import title_for

    inv = next(x for x in docs if x["type"] == "invoice")
    async with sessionmaker()() as s:
        from app.models.tables import Document
        token = admin["Authorization"].split()[1]
        p = await load_principal(s, token)
        view = await doc_view(p, await s.get(Document, inv["id"]))
        assert title_for(view) == "Tax invoice" and view.supplier.gstin is None  # never invented
        clr = await s.get(Document, next(x for x in docs if x["type"] == "clearance_bill")["id"])
        assert title_for(await doc_view(p, clr)).startswith("Bill of supply")


async def test_only_the_accountant_approves_export_and_it_is_audited(seeded, client, login):
    await _settled_cycle(client, login)
    admin, acc = await login(ADMIN), await login(ACCOUNTANT)
    doc = (await client.get("/v1/documents?type=invoice", headers=admin)).json()["items"][0]
    assert (await client.post(f"/v1/documents/{doc['id']}/approve-export", headers=admin)).status_code == 403
    r = await client.post(f"/v1/documents/{doc['id']}/approve-export", headers=acc)
    assert r.status_code == 200 and r.json()["status"] == "exported" and r.json()["approved_by_user_id"]
    assert (await client.post(f"/v1/documents/{doc['id']}/approve-export", headers=acc)).status_code == 409
    log = (await client.get("/v1/audit-events?action=document.export_approved", headers=acc)).json()["items"]
    assert log and log[0]["detail"]["export"] == "Simulated Tally export"
    # A shop sees its own drafts and not others'.
    sh = await login(SHARMA_OWNER)
    own = (await client.get(f"/v1/documents?shop_id={SHARMA}", headers=sh)).json()["items"]
    assert own and all(SHARMA_str in (d["shop_id"], d["counterparty_shop_id"]) for d in own)
    assert (await client.get(f"/v1/documents?shop_id={BANSAL}", headers=sh)).status_code == 404
    other = next(d for d in (await client.get("/v1/documents", headers=admin)).json()["items"]
                 if SHARMA_str not in (d["shop_id"], d["counterparty_shop_id"]))
    assert (await client.get(f"/v1/documents/{other['id']}/pdf", headers=sh)).status_code == 404


SHARMA_str = str(SHARMA)


async def test_reorder_suggestion_respects_budget_and_owner_sends_it(seeded, client, login):
    sh = await login(SHARMA_OWNER)
    r = await client.post(f"/v1/shops/{SHARMA}/reorder-suggestions", headers=sh)
    assert r.status_code == 201, r.text
    sug = r.json()
    assert sug["total_paise"] <= sug["budget_left_paise"]
    assert all(ln["reason"] for ln in sug["lines"])
    if not sug["lines"]:
        return
    # The owner trims one line and sends; budget is spent; the distributor sees it.
    first = sug["lines"][0]
    lines = [{"item_id": first["item_id"], "qty": max(0, first["qty"] - 1)}]
    sent = await client.post(f"/v1/reorder-suggestions/{sug['id']}/send", headers=sh, json={"lines": lines})
    assert sent.status_code == 200 and sent.json()["status"] == "sent"
    assert (await client.post(f"/v1/reorder-suggestions/{sug['id']}/send", headers=sh, json={"lines": lines})
            ).status_code == 409
    admin = await login(ADMIN)
    from tests.demo_ids import ROUTE_ID
    seen = (await client.get(f"/v1/routes/{ROUTE_ID}/reorders", headers=admin)).json()["items"]
    assert [x["id"] for x in seen] == [sug["id"]]
    # The accountant sees the order and its money, never the shop's selling rate (ARCHITECTURE 8.1, task 32).
    assert seen[0]["lines"][0]["reason"]
    acc = await login(ACCOUNTANT)
    for url in (f"/v1/routes/{ROUTE_ID}/reorders", f"/v1/shops/{SHARMA}/reorder-suggestions"):
        got = (await client.get(url, headers=acc)).json()["items"]
        assert got[0]["total_paise"] == seen[0]["total_paise"]
        assert all(ln["reason"] == "" and ln["days_of_cover"] is None for x in got for ln in x["lines"])
    async with sessionmaker()() as s:
        shop = (await s.exec(select(Shop).where(Shop.id == SHARMA))).one()
        assert shop.spent_this_week_paise <= shop.weekly_budget_paise
        assert (await s.exec(select(AuditEvent).where(AuditEvent.action == "reorder.sent"))).first()
    # A second order for the same van day is refused, whatever its size (one sent order per shop and van day,
    # ADR-033). Over-budget refusal on a first order is covered in test_shop_books.py.
    big = await client.post(f"/v1/shops/{SHARMA}/reorder-suggestions", headers=sh)
    lines = [{"item_id": ln["item_id"], "qty": 500} for ln in big.json()["lines"]][:1]
    if lines:
        r = await client.post(f"/v1/reorder-suggestions/{big.json()['id']}/send", headers=sh, json={"lines": lines})
        assert r.status_code == 409 and r.json()["code"] == "already_sent"
    # Another shop's owner can't read or send it.
    bh = await login(BANSAL_OWNER)
    assert (await client.get(f"/v1/shops/{SHARMA}/reorder-suggestions", headers=bh)).status_code == 404


async def test_khata_is_voice_addable_and_private(seeded, client, login):
    sh = await login(SHARMA_OWNER)
    # Task 24b: never written before the owner saw the read-back (ADR-033).
    r = await client.post(f"/v1/shops/{SHARMA}/khata/heard", headers=sh, json={"text": "Sharma ji 120 udhaar"})
    assert r.status_code == 409 and r.json()["code"] == "read_back_required"
    wrong = {"customer_label": "Sharma ji", "amount_paise": 1200}
    r = await client.post(f"/v1/shops/{SHARMA}/khata/heard", headers=sh,
                          json={"text": "Sharma ji 120 udhaar", "read_back": wrong})
    assert r.status_code == 409
    seen = {"customer_label": "Sharma ji", "amount_paise": 12000}
    r = await client.post(f"/v1/shops/{SHARMA}/khata/heard", headers=sh,
                          json={"text": "Sharma ji 120 udhaar", "read_back": seen})
    assert r.status_code == 201 and r.json()["amount_paise"] == 12000 and r.json()["source"] == "voice"
    await client.post(f"/v1/shops/{SHARMA}/khata/heard", headers=sh, json={
        "text": "Sharma ji ne 50 diye", "read_back": {"customer_label": "Sharma ji", "amount_paise": -5000}})
    await client.post(f"/v1/shops/{SHARMA}/khata", headers=sh, json={"customer_label": "Pinky", "amount_paise": 3000})
    bad = await client.post(f"/v1/shops/{SHARMA}/khata/heard", headers=sh, json={"text": "udhaar likho"})
    assert bad.status_code == 422 and bad.json()["code"] == "not_understood"
    book = (await client.get(f"/v1/shops/{SHARMA}/khata", headers=sh)).json()
    assert {b["customer_label"]: b["balance_paise"] for b in book["balances"]} == {"Sharma ji": 7000, "Pinky": 3000}
    assert book["total_due_paise"] == 10000
    for phone in (ADMIN, ACCOUNTANT, BANSAL_OWNER, CAFE_HELPER):
        hh = await login(phone)
        assert (await client.get(f"/v1/shops/{SHARMA}/khata", headers=hh)).status_code == 404
    cafe = await login(CAFE_HELPER)
    assert (await client.get(f"/v1/shops/{DHILLON}/khata", headers=cafe)).status_code == 404
