"""Task 21 on Postgres: Manual tiles, the read-only parse, consent on Manual bills, cash confirmation and khata,
bill edits (window, checksum, stock, audit, privacy), the answer's version and taps, and `since`."""
from __future__ import annotations

import uuid
from datetime import UTC, datetime, timedelta

import pytest
from sqlalchemy import update
from sqlmodel import select

from app.db import sessionmaker
from app.models.tables import AuditEvent, Consent, KhataEntry, Lot, Sale, SaleEdit, StockCount
from tests.demo_ids import ACCOUNTANT, ADMIN, BANSAL_OWNER, CAFE_HELPER, DHILLON, DHILLON_OWNER, SHARMA, SHARMA_OWNER
from tests.test_counter import heard, lot_qty, pay

pytestmark = pytest.mark.db


async def manual(client, h, items, paid=None, source="upi", **extra):
    body = {"shop_id": str(SHARMA), "items": [{"item_id": i, "qty": q} for i, q in items],
            "payment_source": source, **extra}
    if paid is not None:
        body["paid_paise"] = paid
    return await client.post("/v1/sales", headers=h, json=body)


async def edit(client, h, sale, items, **extra):
    body = {"items": [{"item_id": i, "qty": q} for i, q in items], "version": sale["version"], **extra}
    return await client.post(f"/v1/sales/{sale['id']}/edit", headers=h, json=body)


async def age(sale_id, minutes: int) -> None:
    """Move a bill's settle time into the past."""
    async with sessionmaker()() as s:
        await s.exec(update(Sale).where(Sale.id == uuid.UUID(sale_id))  # type: ignore[call-overload]
                     .values(settled_at=datetime.now(UTC) - timedelta(minutes=minutes)))
        await s.commit()


async def owner_id() -> uuid.UUID:
    async with sessionmaker()() as s:
        from app.models.tables import AppUser
        return (await s.exec(select(AppUser.id).where(AppUser.phone == SHARMA_OWNER))).one()


async def horlicks_lot() -> uuid.UUID:
    async with sessionmaker()() as s:
        from app.models.tables import Batch
        row = (await s.exec(select(Lot).join(Batch, Batch.id == Lot.batch_id)
                            .where(Lot.shop_id == SHARMA, Batch.item_id == "horlicks_500", Lot.qty > Lot.reserved_qty)
                            .order_by(Batch.expiry_on))).first()
        return row.id


async def test_top_items_are_counted_before_today_and_padded_from_the_catalogue(client, login, seeded):
    h = await login(SHARMA_OWNER)
    r = await client.get(f"/v1/shops/{SHARMA}/top-items", headers=h)
    assert r.status_code == 200, r.text
    first = r.json()
    assert len(first) == 12 and len({t["item_id"] for t in first}) == 12
    sold = [t for t in first if t["units"] > 0]
    assert sold == sorted(sold, key=lambda t: -t["units"])  # most sold first
    assert all(t["units"] == 0 for t in first[len(sold):])  # padding after the sold ones
    # A bill made today doesn't move the tiles until tomorrow (hands learn the positions).
    assert (await manual(client, h, [("dettol_75", 9)], source="cash", owner_confirmed=True)).status_code == 201
    assert (await client.get(f"/v1/shops/{SHARMA}/top-items", headers=h)).json() == first
    assert (await client.get(f"/v1/shops/{SHARMA}/top-items?limit=3", headers=h)).json() == first[:3]
    hc = await login(CAFE_HELPER)
    assert (await client.get(f"/v1/shops/{DHILLON}/top-items", headers=hc)).status_code == 403
    hb = await login(BANSAL_OWNER)
    assert (await client.get(f"/v1/shops/{SHARMA}/top-items", headers=hb)).status_code == 404


async def test_parse_writes_nothing_and_needs_the_mic_consent(client, login, seeded):
    h = await login(SHARMA_OWNER)
    r = await client.post(f"/v1/counter/{SHARMA}/parse", headers=h, json={"text": "do maggi aur ek lays"})
    assert r.status_code == 200, r.text
    lines = r.json()["lines"]
    assert [(ln["qty"], ln["candidates"]) for ln in lines] == [(2, ["maggi_14", "maggi_56"]), (1, ["lays_10"])]
    assert (await client.get(f"/v1/counter/{SHARMA}", headers=h)).json()["lines"] == []  # nothing in the pool
    hd = await login(DHILLON_OWNER)  # no mic consent in the seed
    r = await client.post(f"/v1/counter/{DHILLON}/parse", headers=hd, json={"text": "ek lays"})
    assert r.status_code == 403 and r.json()["code"] == "consent_missing"


async def test_manual_bills_with_captured_data_need_their_consent(client, login, seeded):
    h = await login(SHARMA_OWNER)
    async with sessionmaker()() as s:
        await s.exec(update(Consent).where(Consent.shop_id == SHARMA, Consent.kind == "notification_access")  # type: ignore[call-overload]
                     .values(revoked_at=datetime.now(UTC)))
        await s.commit()
    r = await manual(client, h, [("tata_salt_1kg", 1)], paid=2800, notification_hash="late-alert-hash-0001",
                     upi_app="gpay")
    assert r.status_code == 403 and r.json()["code"] == "consent_missing"
    # Tiles and a typed amount capture nothing: still fine.
    assert (await manual(client, h, [("tata_salt_1kg", 1)], paid=2800)).status_code == 201
    # Spoken words need the mic consent.
    hd = await login(DHILLON_OWNER)
    r = await client.post("/v1/sales", headers=hd, json={"shop_id": str(DHILLON), "text": "ek lays",
                                                         "payment_source": "cash", "owner_confirmed": True})
    assert r.status_code == 403


async def test_a_replay_after_the_consent_is_withdrawn_is_refused(client, login, seeded):
    h = await login(SHARMA_OWNER)
    key = {"Idempotency-Key": str(uuid.uuid4())}
    body = {"shop_id": str(SHARMA), "items": [{"item_id": "lays_10", "qty": 1}], "paid_paise": 1000,
            "payment_source": "upi", "notification_hash": "replay-hash-000001", "upi_app": "phonepe"}
    assert (await client.post("/v1/sales", headers={**h, **key}, json=body)).status_code == 201
    async with sessionmaker()() as s:
        await s.exec(update(Consent).where(Consent.shop_id == SHARMA, Consent.kind == "notification_access")  # type: ignore[call-overload]
                     .values(revoked_at=datetime.now(UTC)))
        await s.commit()
    assert (await client.post("/v1/sales", headers={**h, **key}, json=body)).status_code == 403


async def test_cash_confirms_the_total_shown_and_khata_is_one_command(client, login, seeded):
    h = await login(SHARMA_OWNER)
    r = await manual(client, h, [("tata_salt_1kg", 1)], source="cash", owner_confirmed=True,
                     confirmed_total_paise=2500)
    assert r.status_code == 409 and r.json()["code"] == "total_changed"
    r = await manual(client, h, [("tata_salt_1kg", 1)], paid=2800, khata_label="Ramesh")
    assert r.status_code == 422
    r = await manual(client, h, [("tata_salt_1kg", 1)], source="cash", owner_confirmed=True,
                     confirmed_total_paise=2800, khata_label="Ramesh")
    assert r.status_code == 201 and r.json()["status"] == "cash_confirmed"
    sale = r.json()
    book = (await client.get(f"/v1/shops/{SHARMA}/khata", headers=h)).json()
    assert any(e["customer_label"] == "Ramesh" and e["amount_paise"] == 2800 for e in book["entries"])
    async with sessionmaker()() as s:
        assert (await s.exec(select(KhataEntry).where(KhataEntry.sale_id == uuid.UUID(sale["id"])))).one()
    # A khata bill's total may change (task 23, ADR-028 follow-up): the difference goes on the customer's khata as
    # its own line linked to the bill, so Ramesh owes the new total. The first line is never rewritten.
    r = await edit(client, h, sale, [("tata_salt_1kg", 2)], owner_confirmed=True, confirmed_total_paise=5600)
    assert r.status_code == 200, r.text
    book = (await client.get(f"/v1/shops/{SHARMA}/khata", headers=h)).json()
    assert {b["customer_label"]: b["balance_paise"] for b in book["balances"]}["Ramesh"] == 5600
    async with sessionmaker()() as s:
        lines = (await s.exec(select(KhataEntry).where(KhataEntry.sale_id == uuid.UUID(sale["id"]))
                              .order_by(KhataEntry.created_at))).all()
        assert [ln.amount_paise for ln in lines] == [2800, 2800]
    # Back down to one pack: a line of minus ₹28; the balance follows the bill again.
    r = await edit(client, h, r.json(), [("tata_salt_1kg", 1)], owner_confirmed=True, confirmed_total_paise=2800)
    assert r.status_code == 200, r.text
    book = (await client.get(f"/v1/shops/{SHARMA}/khata?customer=Ramesh", headers=h)).json()
    assert {b["customer_label"]: b["balance_paise"] for b in book["balances"]}["Ramesh"] == 2800
    assert [e["amount_paise"] for e in book["entries"]] == [-2800, 2800, 2800]
    assert all(e["sale_id"] == sale["id"] for e in book["entries"])


async def test_edit_a_saved_upi_bill_moves_stock_back_and_keeps_the_trail(client, login, seeded):
    h = await login(SHARMA_OWNER)
    lot = await horlicks_lot()
    before = await lot_qty(lot)
    sale = (await manual(client, h, [("horlicks_500", 1), ("lays_10", 2)], paid=27000)).json()
    assert sale["status"] == "saved" and sale["editable"] and sale["editable_until"]
    assert sale["captured_by"] == "owner" and sale["taps"] == 0
    assert await lot_qty(lot) == before - 1
    # Items that don't add up to what was paid: refused, nothing changes.
    r = await edit(client, h, sale, [("lays_10", 2)])
    assert r.status_code == 422 and r.json()["code"] == "does_not_add_up"
    assert await lot_qty(lot) == before - 1
    r = await edit(client, h, sale, [("horlicks_500", 1), ("kurkure_10", 2)])
    assert r.status_code == 200, r.text
    out = r.json()
    assert out["status"] == "saved" and out["version"] == sale["version"] + 1
    assert {ln["item_id"] for ln in out["lines"]} == {"horlicks_500", "kurkure_10"}
    assert await lot_qty(lot) == before - 1  # one back, one taken again
    assert len(out["edits"]) == 1 and out["edits"][0]["before_total_paise"] == 27000
    assert {b["item_id"] for b in out["edits"][0]["before"]} == {"horlicks_500", "lays_10"}
    # The stale version is a conflict; the history shows on the detail only.
    assert (await edit(client, h, sale, [("horlicks_500", 1), ("lays_10", 2)])).json()["code"] == "version_conflict"
    detail = (await client.get(f"/v1/sales/{sale['id']}", headers=h)).json()
    assert len(detail["edits"]) == 1
    page = (await client.get(f"/v1/sales?shop_id={SHARMA}", headers=h)).json()
    assert next(s for s in page["items"] if s["id"] == sale["id"])["edits"] == []
    async with sessionmaker()() as s:
        audit = (await s.exec(select(AuditEvent).where(AuditEvent.action == "sale.edited"))).one()
        assert set(audit.detail) == {"version", "before_status", "after_status"}  # no amounts, no lines
        assert (await s.exec(select(SaleEdit))).one().editor_role == "shop_owner"
    # Office roles never see bills or their history.
    for phone in (ADMIN, ACCOUNTANT):
        ho = await login(phone)
        assert (await client.get(f"/v1/sales/{sale['id']}", headers=ho)).status_code == 404
        assert (await edit(client, ho, out, [("lays_10", 1)])).status_code in (403, 404)


async def test_the_edit_window_and_what_cant_be_changed(client, login, seeded):
    h = await login(SHARMA_OWNER)
    sale = (await manual(client, h, [("lays_10", 1)], paid=1000)).json()
    await age(sale["id"], 11)
    shown = (await client.get(f"/v1/sales/{sale['id']}", headers=h)).json()
    assert not shown["editable"] and shown["editable_until"] is None
    r = await edit(client, h, shown, [("kurkure_10", 1)])
    assert r.status_code == 409 and r.json()["code"] == "edit_window_closed"
    # A flagged bill is the owner's to fix at any time, and may stay flagged until it adds up.
    flagged = (await manual(client, h, [("lays_10", 1)], paid=3800)).json()
    assert flagged["status"] == "flagged" and flagged["editable"] and flagged["editable_until"] is None
    await age(flagged["id"], 60)
    r = await edit(client, h, flagged, [("lays_10", 2)])
    assert r.status_code == 200 and r.json()["status"] == "flagged"
    r = await edit(client, h, r.json(), [("maggi_14", 2), ("lays_10", 1)])
    assert r.status_code == 200 and r.json()["status"] == "saved"
    # A bill waiting for an answer is answered, not edited.
    await heard(client, h, "ek good day ek surf de do")
    asked = (await pay(client, h, 3000)).json()["sale"]
    assert asked["status"] == "needs_answer" and not asked["editable"]
    assert (await edit(client, h, asked, [("lays_10", 3)])).json()["code"] == "not_editable"


async def test_a_cash_edit_needs_the_new_total_confirmed(client, login, seeded):
    h = await login(SHARMA_OWNER)
    sale = (await manual(client, h, [("tata_salt_1kg", 1)], source="cash", owner_confirmed=True)).json()
    r = await edit(client, h, sale, [("tata_salt_1kg", 2)])
    assert r.status_code == 422
    r = await edit(client, h, sale, [("tata_salt_1kg", 2)], owner_confirmed=True, confirmed_total_paise=2800)
    assert r.status_code == 409 and r.json()["code"] == "total_changed"
    r = await edit(client, h, sale, [("tata_salt_1kg", 2)], owner_confirmed=True, confirmed_total_paise=5600)
    assert r.status_code == 200 and r.json()["status"] == "cash_confirmed" and r.json()["total_paise"] == 5600


async def test_no_edit_after_the_shelf_was_counted(client, login, seeded):
    h = await login(SHARMA_OWNER)
    lot = await horlicks_lot()
    sale = (await manual(client, h, [("horlicks_500", 1)], paid=25000)).json()
    async with sessionmaker()() as s:
        row = await s.get(Lot, lot)
        s.add(StockCount(distributor_id=row.distributor_id, shop_id=SHARMA, lot_id=lot, counted_qty=row.qty,
                         system_qty=row.qty, observed_at=datetime.now(UTC), status="applied",
                         counted_by_user_id=await owner_id()))
        await s.commit()
    r = await edit(client, h, sale, [("kurkure_10", 25)])
    assert r.status_code == 409 and r.json()["code"] == "stock_counted"


async def test_answers_count_taps_and_a_stale_version_is_refused(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "ek good day ek surf de do")
    sale = (await pay(client, h, 3000)).json()["sale"]
    q = sale["question"]
    pick = {"line": q["line"], "item_id": q["options"][0]["item_id"]}
    r = await client.post(f"/v1/sales/{sale['id']}/answer", headers=h, json={**pick, "version": sale["version"] + 1})
    assert r.status_code == 409 and r.json()["code"] == "not_waiting"
    r = await client.post(f"/v1/sales/{sale['id']}/answer", headers=h, json={**pick, "version": sale["version"]})
    assert r.status_code == 200 and r.json()["taps"] == 1
    # Settled now: the 10 minutes start at the answer, not at the payment.
    assert r.json()["editable"] and r.json()["settled_at"]


async def test_since_keeps_only_recent_bills(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await manual(client, h, [("lays_10", 1)], paid=1000)
    soon = datetime(2100, 1, 1, tzinfo=UTC).isoformat()  # the seed dates its bills from its own demo day
    r = await client.get("/v1/sales", headers=h, params={"shop_id": str(SHARMA), "since": soon})
    assert r.status_code == 200 and r.json()["items"] == []
    past = (datetime.now(UTC) - timedelta(minutes=5)).isoformat()
    r = await client.get("/v1/sales", headers=h, params={"shop_id": str(SHARMA), "since": past})
    assert len(r.json()["items"]) >= 1


async def test_a_real_payment_labelled_simulated_still_needs_the_alerts_consent(client, login, seeded):
    h = await login(SHARMA_OWNER)
    waiting = (await pay(client, h, 1000)).json()  # a real (phonepe) payment, nothing heard
    async with sessionmaker()() as s:
        await s.exec(update(Consent).where(Consent.shop_id == SHARMA, Consent.kind == "notification_access")  # type: ignore[call-overload]
                     .values(revoked_at=datetime.now(UTC)))
        await s.commit()
    r = await manual(client, h, [("lays_10", 1)], paid=1000, source="simulated_upi", payment_id=waiting["payment_id"])
    assert r.status_code == 403 and r.json()["code"] == "consent_missing"


async def test_fixing_a_flagged_bill_after_the_shelf_was_counted_is_refused(client, login, seeded):
    h = await login(SHARMA_OWNER)
    flagged = (await manual(client, h, [("horlicks_500", 1)], paid=99900)).json()
    assert flagged["status"] == "flagged"
    lot = await horlicks_lot()
    async with sessionmaker()() as s:
        row = await s.get(Lot, lot)
        s.add(StockCount(distributor_id=row.distributor_id, shop_id=SHARMA, lot_id=lot, counted_qty=row.qty,
                         system_qty=row.qty, observed_at=datetime.now(UTC), status="applied",
                         counted_by_user_id=await owner_id()))
        await s.commit()
    r = await edit(client, h, flagged, [("horlicks_500", 1)])
    assert r.status_code == 409 and r.json()["code"] == "stock_counted"


async def test_a_khata_bill_says_so(client, login, seeded):
    h = await login(SHARMA_OWNER)
    r = await manual(client, h, [("lays_10", 1)], source="cash", owner_confirmed=True, confirmed_total_paise=1000,
                     khata_label="Lakshmi")
    assert r.json()["on_khata"] is True
    plain = await manual(client, h, [("lays_10", 1)], source="cash", owner_confirmed=True)
    assert plain.json()["on_khata"] is False


async def _withdraw_alerts() -> None:
    async with sessionmaker()() as s:
        await s.exec(update(Consent).where(Consent.shop_id == SHARMA, Consent.kind == "notification_access")  # type: ignore[call-overload]
                     .values(revoked_at=datetime.now(UTC)))
        await s.commit()


async def test_demo_mode_does_not_excuse_a_real_apps_notification_without_alert_consent(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await _withdraw_alerts()
    # Labelled simulated, but it names a real UPI app: a real notification, so the alerts consent is needed.
    r = await manual(client, h, [("lays_10", 1)], paid=1000, source="simulated_upi",
                     notification_hash="real-gpay-hash-0001", upi_app="gpay")
    assert r.status_code == 403 and r.json()["code"] == "consent_missing"
    # Task 24b: any payment reference needs the alerts consent, even one labelled Simulated.
    r = await manual(client, h, [("lays_10", 1)], paid=1000, source="simulated_upi",
                     notification_hash="typed-demo-hash-0001", upi_app="simulated")
    assert r.status_code == 403 and r.json()["code"] == "consent_missing"
    # Genuinely synthetic demo input (tiles, no reference, no real app) still works.
    r = await manual(client, h, [("lays_10", 1)], paid=1000, source="simulated_upi", upi_app="simulated")
    assert r.status_code == 201 and r.json()["payment_source"] == "simulated_upi"


async def test_a_replay_of_a_bill_on_a_real_payment_is_refused_after_withdrawal(client, login, seeded):
    h = await login(SHARMA_OWNER)
    waiting = (await pay(client, h, 1000)).json()  # phonepe, nothing heard
    key = {"Idempotency-Key": str(uuid.uuid4())}
    body = {"shop_id": str(SHARMA), "items": [{"item_id": "lays_10", "qty": 1}], "paid_paise": 1000,
            "payment_source": "simulated_upi", "payment_id": waiting["payment_id"]}
    assert (await client.post("/v1/sales", headers={**h, **key}, json=body)).status_code == 201
    await _withdraw_alerts()
    r = await client.post("/v1/sales", headers={**h, **key}, json=body)
    assert r.status_code == 403 and r.json()["code"] == "consent_missing"


async def test_a_simulated_replay_naming_a_real_payment_by_hash_waits_for_the_consent_guard(client, login, seeded):
    """Task 24 (#66): a Simulated-labelled bill tied to a real alert only by its `notification_hash`, replayed with the
    same key after the alerts consent was withdrawn, is refused: the early idempotency lookup no longer returns the
    stored bill before the consent guard runs under the route lock."""
    from app.models.tables import PaymentEvent

    h = await login(SHARMA_OWNER)
    waiting = (await pay(client, h, 1000)).json()  # a real phonepe alert, nothing heard
    async with sessionmaker()() as s:
        digest = (await s.get(PaymentEvent, uuid.UUID(waiting["payment_id"]))).notification_hash
    key = {"Idempotency-Key": str(uuid.uuid4())}
    body = {"shop_id": str(SHARMA), "items": [{"item_id": "lays_10", "qty": 1}], "paid_paise": 1000,
            "payment_source": "simulated_upi", "upi_app": "simulated", "notification_hash": digest}
    assert (await client.post("/v1/sales", headers={**h, **key}, json=body)).status_code == 201
    await _withdraw_alerts()
    again = await client.post("/v1/sales", headers={**h, **key}, json=body)
    assert again.status_code == 403 and again.json()["code"] == "consent_missing"


async def test_only_typed_demo_words_skip_the_microphone_consent(client, login, seeded):
    """Task 24 (#66): a Simulated demo bill skips the mic consent only when its words are marked typed."""
    h = await login(SHARMA_OWNER)
    async with sessionmaker()() as s:
        await s.exec(update(Consent).where(Consent.shop_id == SHARMA, Consent.kind == "microphone")  # type: ignore[call-overload]
                     .values(revoked_at=datetime.now(UTC)))
        await s.commit()
    body = {"shop_id": str(SHARMA), "text": "ek lays", "paid_paise": 1000, "payment_source": "simulated_upi",
            "upi_app": "simulated", "notification_hash": "typed-words-hash-0024"}
    spoken = await client.post("/v1/sales", headers=h, json=body)
    assert spoken.status_code == 403 and spoken.json()["code"] == "consent_missing"
    # Task 24b: the client's `typed` flag is never proof, even for words that match a demo line.
    typed = await client.post("/v1/sales", headers=h, json={**body, "typed": True})
    assert typed.status_code == 403 and typed.json()["code"] == "consent_missing"
    fixture = {**body, "text": "do maggi aur ek lays", "typed": True, "notification_hash": "typed-words-hash-0025"}
    assert (await client.post("/v1/sales", headers=h, json=fixture)).status_code == 403


async def test_a_server_demo_line_skips_the_mic_consent_only_as_a_simulated_bill_with_no_payment(client, login,
                                                                                               seeded, monkeypatch):
    """Task 24b: the exemption takes a server demo line by its number, in demo mode only, never with a payment."""
    from app.config import get_settings

    h = await login(SHARMA_OWNER)
    lines = (await client.get("/v1/counter/demo-lines", headers=h)).json()
    assert lines[2]["text"] == "do maggi aur ek lays"
    assert lines[2]["paid_paise"] == 3800 and lines[4]["paid_paise"] is None  # task 24c: the panel pre-fills the amount
    async with sessionmaker()() as s:
        await s.exec(update(Consent).where(Consent.shop_id == SHARMA, Consent.kind == "microphone")  # type: ignore[call-overload]
                     .values(revoked_at=datetime.now(UTC)))
        await s.commit()
    body = {"shop_id": str(SHARMA), "demo_line": 2, "paid_paise": 3800, "payment_source": "simulated_upi",
            "upi_app": "simulated"}
    # Task 24c: a demo line is read by the rules only (fixed words, the same bill every time), even with the LLM on.
    from app import capture_flow as cf
    asked: list[bool] = []
    real_parse = cf.capture.parse_answered
    monkeypatch.setattr(cf.llm, "available", lambda: True)
    monkeypatch.setattr(cf.capture, "parse_answered", lambda text, use_llm, *a, **k: (asked.append(use_llm), real_parse(text, False, *a, **k))[1])
    ok = await client.post("/v1/sales", headers=h, json=body)
    assert ok.status_code == 201, ok.text
    assert asked == [False] and ok.json()["total_paise"] == 3800
    for extra in ({"notification_hash": "demo-line-hash-00001"}, {"payment_id": str(uuid.uuid4())},
                  {"payment_source": "upi", "upi_app": "phonepe"}, {"text": "ek lays"}, {"demo_line": 99}):
        r = await client.post("/v1/sales", headers=h, json={**body, **extra})
        assert r.status_code == 422, (extra, r.text)
    monkeypatch.setattr(get_settings(), "demo_mode", False)
    r = await client.post("/v1/sales", headers=h, json=body)
    assert r.status_code == 422 and r.json()["code"] == "demo_only"
    assert (await client.get("/v1/counter/demo-lines", headers=h)).status_code == 404
    # Task 24c: outside demo mode no Simulated payment closes a basket or makes a bill.
    async with sessionmaker()() as s:
        await s.exec(update(Consent).where(Consent.shop_id == SHARMA)  # type: ignore[call-overload]
                     .values(revoked_at=None))
        await s.commit()
    alert = {"shop_id": str(SHARMA), "amount_paise": 3800, "upi_app": "simulated",
             "posted_at": datetime.now(UTC).isoformat()}
    r = await client.post("/v1/payments/notification", headers=h, json=alert)
    assert r.status_code == 422 and r.json()["code"] == "demo_only", r.text
    r = await client.post("/v1/sales", headers=h, json={"shop_id": str(SHARMA), "text": "ek lays", "paid_paise": 1000,
                                                       "payment_source": "simulated_upi"})
    assert r.status_code == 422 and r.json()["code"] == "demo_only", r.text


async def test_a_spoken_replay_after_the_mic_consent_is_withdrawn_during_parsing_is_refused(client, login, seeded,
                                                                                         monkeypatch):
    """Task 24b: the consent is checked before the words are parsed; a replay of a stored spoken bill waits for the
    guard under the route lock, so a withdrawal during the parse is seen and the stored bill is not returned."""
    from app import capture_flow as cf

    h = await login(SHARMA_OWNER)
    key = {"Idempotency-Key": str(uuid.uuid4())}
    body = {"shop_id": str(SHARMA), "text": "ek lays", "payment_source": "cash", "owner_confirmed": True}
    assert (await client.post("/v1/sales", headers={**h, **key}, json=body)).status_code == 201
    real = cf.parse_text

    async def withdraw_then_parse(text, cat, use_llm=True):
        async with sessionmaker()() as s:
            await s.exec(update(Consent).where(Consent.shop_id == SHARMA, Consent.kind == "microphone")  # type: ignore[call-overload]
                         .values(revoked_at=datetime.now(UTC)))
            await s.commit()
        return await real(text, cat)

    monkeypatch.setattr(cf, "parse_text", withdraw_then_parse)
    again = await client.post("/v1/sales", headers={**h, **key}, json=body)
    assert again.status_code == 403 and again.json()["code"] == "consent_missing"


async def test_a_payment_never_bills_heard_words_after_the_mic_consent_is_withdrawn(client, login, seeded):
    """Task 24b: the words in the pool are the mic's; with its consent withdrawn the payment waits for Manual."""
    h = await login(SHARMA_OWNER)
    await heard(client, h, "ek lays")
    async with sessionmaker()() as s:
        await s.exec(update(Consent).where(Consent.shop_id == SHARMA, Consent.kind == "microphone")  # type: ignore[call-overload]
                     .values(revoked_at=datetime.now(UTC)))
        await s.commit()
    r = await pay(client, h, 1000)
    assert r.status_code == 201 or r.status_code == 200, r.text
    assert r.json()["status"] == "waiting" and r.json()["sale"] is None


async def test_a_committed_spoken_cash_bill_retried_after_the_total_changed_returns_the_stored_bill(
        client, login, seeded, monkeypatch):
    """Task 24b: the total is checked only for a new write. A committed retry (same key, consent on) gets its stored
    bill back, never 409 `total_changed` and never a second bill, even when the parse changed since."""
    from app import capture_flow as cf

    h = await login(SHARMA_OWNER)
    key = {"Idempotency-Key": str(uuid.uuid4())}
    body = {"shop_id": str(SHARMA), "text": "tata namak ek packet", "payment_source": "cash", "owner_confirmed": True,
            "confirmed_total_paise": 2800}
    first = await client.post("/v1/sales", headers={**h, **key}, json=body)
    assert first.status_code == 201, first.text
    real = cf.parse_text

    async def now_two(text, cat, use_llm=True):  # the same words now parse to a bigger bill
        parsed = await real(text, cat)
        parsed.lines = [type(ln)(ln.qty * 2, ln.candidates, ln.heard) for ln in parsed.lines]
        return parsed

    monkeypatch.setattr(cf, "parse_text", now_two)
    again = await client.post("/v1/sales", headers={**h, **key}, json=body)
    assert again.status_code == 201, again.text
    assert again.json()["id"] == first.json()["id"]
    async with sessionmaker()() as s:
        assert len((await s.exec(select(Sale).where(Sale.shop_id == SHARMA, Sale.payment_source == "cash",
                                                    Sale.id == uuid.UUID(first.json()["id"])))).all()) == 1
        bills = (await s.exec(select(Sale).where(Sale.idempotency_key == uuid.UUID(key["Idempotency-Key"])))).all()
        assert len(bills) == 1


async def test_a_stored_simulated_payment_settles_nothing_once_demo_mode_is_off(client, login, seeded, monkeypatch):
    """Task 24c (parent's review P0): a Simulated alert or bill stored while demo mode was on never settles a real
    basket after demo mode is off: not by heard words, not attached to /sales, not by an edit. Stock stays put."""
    from sqlalchemy import func

    from app.config import get_settings
    from tests.test_counter import heard, pay

    async def shelf() -> int:  # every pack on Sharma's shelf
        async with sessionmaker()() as s:
            return (await s.exec(select(func.sum(Lot.qty)).where(Lot.shop_id == SHARMA))).one()

    h = await login(SHARMA_OWNER)
    waiting = await pay(client, h, 2400, upi_app="simulated")  # nothing heard yet: the alert waits
    assert waiting.status_code == 200 and waiting.json()["status"] == "waiting", waiting.text
    flagged = await client.post("/v1/sales", headers=h, json={"shop_id": str(SHARMA), "demo_line": 2,
                                                             "paid_paise": 9900, "payment_source": "simulated_upi"})
    assert flagged.status_code == 201 and flagged.json()["status"] == "flagged", flagged.text
    monkeypatch.setattr(get_settings(), "demo_mode", False)
    before = await shelf()
    await heard(client, h, "ek maggi aur ek lays")  # fits ₹24 exactly against the ₹24 Simulated alert
    async with sessionmaker()() as s:
        from app.models.tables import PaymentEvent
        stored = await s.get(PaymentEvent, uuid.UUID(waiting.json()["payment_id"]))
        assert stored.sale_id is None
    assert await shelf() == before

    r = await manual(client, h, [("maggi_14", 1), ("lays_10", 1)], paid=2400, payment_id=waiting.json()["payment_id"])
    assert r.status_code == 422 and r.json()["code"] == "demo_only", r.text
    r = await edit(client, h, flagged.json(), [("maggi_14", 2), ("lays_10", 1)])
    assert r.status_code == 422 and r.json()["code"] == "demo_only", r.text
    assert await shelf() == before
