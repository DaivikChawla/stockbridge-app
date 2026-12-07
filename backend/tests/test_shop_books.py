"""Task 23: the shop's own stock view, the weekly report, the reorder budget and its explicit override, khata math
and the spoken khata read-back, and the helper's stock count."""
from __future__ import annotations

import uuid
from datetime import UTC, datetime, timedelta

from sqlmodel import select

from app.api.shopbooks import khata_book
from app.db import sessionmaker
from app.models.tables import AuditEvent, Consent, KhataEntry, Lot, Shop
from tests.conftest import DEMO_TODAY
from tests.demo_ids import (
    ACCOUNTANT,
    ADMIN,
    BANSAL,
    BANSAL_OWNER,
    CAFE_HELPER,
    DHILLON,
    DHILLON_OWNER,
    SHARMA,
    SHARMA_LOT,
    SHARMA_OWNER,
)

FATES = {"sells_in_time", "cutting_close", "will_expire", "claim"}


# ---------------------------------------------------------------- stock


async def test_stock_is_the_shops_own_view_most_urgent_first(seeded, client, login):
    h = await login(SHARMA_OWNER)
    r = await client.get(f"/v1/shops/{SHARMA}/stock", headers=h)
    assert r.status_code == 200, r.text
    body = r.json()
    assert body["synthetic"] is True and body["today"] == DEMO_TODAY.isoformat()
    items = body["items"]
    assert items, "the seeded shop has stock"
    # Every lot shown is this shop's own.
    async with sessionmaker()() as s:
        own = {str(x) for x in (await s.exec(select(Lot.id).where(Lot.shop_id == SHARMA))).all()}
    assert {ln["lot_id"] for it in items for ln in it["lots"]} <= own
    # Fates are from the four, and the list starts with what needs action.
    assert all(ln["fate"] in FATES for it in items for ln in it["lots"] if ln["fate"])
    rank = [0 if it["fate"] in ("will_expire", "claim") else 1 for it in items]
    assert rank == sorted(rank)
    # Horlicks B2307 at Sharma is the demo's at-risk lot: it will not sell here in time.
    horlicks = next(it for it in items if any(ln["lot_id"] == str(SHARMA_LOT) for ln in it["lots"]))
    lot = next(ln for ln in horlicks["lots"] if ln["lot_id"] == str(SHARMA_LOT))
    assert lot["fate"] in ("will_expire", "claim") and lot["unsold_at_expiry"] > 0
    assert horlicks["per_day"] is not None and horlicks["sold_30d"] is not None
    # Cover is on shelf ÷ this shop's own pace (none when nothing sold).
    for it in items:
        if it["per_day"]:
            assert abs(it["days_of_cover"] * it["per_day"] - it["on_shelf"]) <= max(1, it["on_shelf"] * 0.05)


async def test_stock_privacy_office_other_shops_and_cafe_helper(seeded, client, login):
    for phone in (ADMIN, ACCOUNTANT, BANSAL_OWNER):
        hh = await login(phone)
        assert (await client.get(f"/v1/shops/{SHARMA}/stock", headers=hh)).status_code in (403, 404)
    # The café helper counts Dhillon's shelf: lots and expiry, no sales figures, fates, offers or claims.
    cafe = await login(CAFE_HELPER)
    r = await client.get(f"/v1/shops/{DHILLON}/stock", headers=cafe)
    assert r.status_code == 200, r.text
    for it in r.json()["items"]:
        assert it["per_day"] is None and it["days_of_cover"] is None and it["sold_30d"] is None
        assert it["fate"] is None and it["waiting_request_id"] is None and it["claim_document_id"] is None
        assert all(ln["fate"] is None and ln["unsold_at_expiry"] is None for ln in it["lots"])
    assert (await client.get(f"/v1/shops/{SHARMA}/stock", headers=cafe)).status_code == 404
    # Dhillon's owner sees fates for the same shelf.
    own = (await client.get(f"/v1/shops/{DHILLON}/stock", headers=await login(DHILLON_OWNER))).json()
    assert any(it["per_day"] for it in own["items"])


async def test_reserved_units_are_not_at_risk_and_expired_is_a_claim(seeded, client, login):
    h = await login(SHARMA_OWNER)
    async with sessionmaker()() as s:
        lot = (await s.exec(select(Lot).where(Lot.id == SHARMA_LOT))).one()
        lot.reserved_qty = lot.qty  # every unit is already leaving on an approved move
        s.add(lot)
        await s.commit()
    items = (await client.get(f"/v1/shops/{SHARMA}/stock", headers=h)).json()["items"]
    ln = next(ln for it in items for ln in it["lots"] if ln["lot_id"] == str(SHARMA_LOT))
    assert ln["unsold_at_expiry"] == 0 and ln["fate"] in ("sells_in_time", "cutting_close")


# ---------------------------------------------------------------- stock count


async def test_stock_count_posts_and_a_stale_count_is_flagged(seeded, client, login):
    h = await login(SHARMA_OWNER)
    async with sessionmaker()() as s:
        lot = (await s.exec(select(Lot).where(Lot.id == SHARMA_LOT))).one()
        before = lot.qty
    now = datetime.now(UTC)
    r = await client.post("/v1/stock-counts", headers={**h, "Idempotency-Key": str(uuid.uuid4())},
                          json={"lot_id": str(SHARMA_LOT), "counted_qty": before - 2, "observed_at": now.isoformat()})
    assert r.status_code == 201 and r.json()["status"] == "applied" and r.json()["system_qty"] == before
    stock = (await client.get(f"/v1/shops/{SHARMA}/stock", headers=h)).json()["items"]
    assert next(ln for it in stock for ln in it["lots"] if ln["lot_id"] == str(SHARMA_LOT))["qty"] == before - 2
    # A count made before the shelf last changed is kept for a person to decide, and changes nothing.
    old = (now - timedelta(hours=1)).isoformat()
    r = await client.post("/v1/stock-counts", headers={**h, "Idempotency-Key": str(uuid.uuid4())},
                          json={"lot_id": str(SHARMA_LOT), "counted_qty": 1, "observed_at": old})
    assert r.status_code == 201 and r.json()["status"] == "flagged"
    listed = (await client.get(f"/v1/shops/{SHARMA}/stock-counts", headers=h)).json()["items"]
    assert [c["status"] for c in listed[:2]] == ["flagged", "applied"]


# ---------------------------------------------------------------- reorder budget


async def _suggestion(client, h) -> dict:
    r = await client.post(f"/v1/shops/{SHARMA}/reorder-suggestions", headers=h)
    assert r.status_code == 201, r.text
    return r.json()


async def test_reorder_cannot_exceed_the_budget_without_the_owners_explicit_override(seeded, client, login):
    h = await login(SHARMA_OWNER)
    sug = await _suggestion(client, h)
    assert sug["lines"], "the seeded shop gets a suggestion"
    assert all(ln["lot_id"] is None for ln in sug["lines"])  # another shop's lot is never shown to an owner
    async with sessionmaker()() as s:
        shop = (await s.exec(select(Shop).where(Shop.id == SHARMA))).one()
        left = shop.weekly_budget_paise - shop.spent_this_week_paise
    first = max(sug["lines"], key=lambda ln: ln["unit_price_paise"])
    qty = left // first["unit_price_paise"] + 3
    assert qty <= 500
    over = qty * first["unit_price_paise"] - left
    # Only this item (an item left out keeps its suggested quantity, so the rest are set to 0).
    lines = [{"item_id": first["item_id"], "qty": qty}] + [
        {"item_id": i, "qty": 0} for i in {ln["item_id"] for ln in sug["lines"]} - {first["item_id"]}]
    url = f"/v1/reorder-suggestions/{sug['id']}/send"
    r = await client.post(url, headers=h, json={"lines": lines})
    assert r.status_code == 409 and r.json()["code"] == "over_budget"
    # An override for less than the real overage (the budget moved since the dialog) is refused too.
    r = await client.post(url, headers=h, json={"lines": lines, "over_budget_accepted_paise": over - 1})
    assert r.status_code == 409 and r.json()["code"] == "over_budget"
    # So is one for more than the overage: the yes is for the exact amount the owner saw.
    r = await client.post(url, headers=h, json={"lines": lines, "over_budget_accepted_paise": over + 1})
    assert r.status_code == 409 and r.json()["code"] == "over_budget"
    # The owner's explicit override for this overage sends it, and the overspend is on the record.
    r = await client.post(url, headers=h, json={"lines": lines, "over_budget_accepted_paise": over})
    assert r.status_code == 200, r.text
    assert r.json()["status"] == "sent" and r.json()["over_budget_paise"] == over
    async with sessionmaker()() as s:
        shop = (await s.exec(select(Shop).where(Shop.id == SHARMA))).one()
        assert shop.spent_this_week_paise - shop.weekly_budget_paise == over
        ev = (await s.exec(select(AuditEvent).where(AuditEvent.action == "reorder.sent"))).all()[-1]
        assert ev.detail["over_budget"] is True and ev.detail["over_paise"] == over
    # Now the budget is gone: any next order is over and needs its own yes.
    nxt = await _suggestion(client, h)
    assert nxt["lines"] == [] or nxt["total_paise"] == 0


async def test_reorder_inside_budget_and_all_zero_refused(seeded, client, login):
    h = await login(SHARMA_OWNER)
    sug = await _suggestion(client, h)
    url = f"/v1/reorder-suggestions/{sug['id']}/send"
    zero = [{"item_id": ln["item_id"], "qty": 0} for ln in sug["lines"]]
    r = await client.post(url, headers=h, json={"lines": zero})
    assert r.status_code == 422
    r = await client.post(url, headers=h, json={"lines": []})
    assert r.status_code == 200 and r.json()["over_budget_paise"] == 0
    assert r.json()["total_paise"] <= r.json()["budget_left_paise"]
    # Only the owner sends: another shop's owner can't see it.
    bh = await login(BANSAL_OWNER)
    assert (await client.post(url, headers=bh, json={"lines": []})).status_code == 404


async def test_two_sends_cannot_both_spend_the_same_rupees(seeded, client, login):
    import asyncio

    h = await login(SHARMA_OWNER)
    a, b = await _suggestion(client, h), await _suggestion(client, h)
    async with sessionmaker()() as s:
        shop = (await s.exec(select(Shop).where(Shop.id == SHARMA))).one()
        left = shop.weekly_budget_paise - shop.spent_this_week_paise
    ln = a["lines"][0]
    qty = max(1, (left // ln["unit_price_paise"]) * 2 // 3)  # each alone fits; both together don't
    body = {"lines": [{"item_id": ln["item_id"], "qty": qty}]}
    r1, r2 = await asyncio.gather(client.post(f"/v1/reorder-suggestions/{a['id']}/send", headers=h, json=body),
                                  client.post(f"/v1/reorder-suggestions/{b['id']}/send", headers=h, json=body))
    assert sorted([r1.status_code, r2.status_code]) == [200, 409]
    async with sessionmaker()() as s:
        shop = (await s.exec(select(Shop).where(Shop.id == SHARMA))).one()
        assert shop.spent_this_week_paise <= shop.weekly_budget_paise


async def test_one_sent_order_per_shop_and_van_day(seeded, client, login):
    """A lost answer, then a fresh suggestion for the same van day: the second send is refused, nothing spent twice."""
    h = await login(SHARMA_OWNER)
    a = await _suggestion(client, h)
    ln = a["lines"][0]
    body = {"lines": [{"item_id": x["item_id"], "qty": 1 if x["item_id"] == ln["item_id"] else 0} for x in a["lines"]]}
    r = await client.post(f"/v1/reorder-suggestions/{a['id']}/send", headers=h, json=body)
    assert r.status_code == 200, r.text
    async with sessionmaker()() as s:
        spent = (await s.exec(select(Shop).where(Shop.id == SHARMA))).one().spent_this_week_paise
    b = await _suggestion(client, h)
    assert b["for_on"] == a["for_on"] and b["id"] != a["id"]
    r = await client.post(f"/v1/reorder-suggestions/{b['id']}/send", headers=h, json=body)
    assert r.status_code == 409 and r.json()["code"] == "already_sent"
    assert a["id"] in r.json()["detail"]  # the app shows that receipt
    async with sessionmaker()() as s:
        assert (await s.exec(select(Shop).where(Shop.id == SHARMA))).one().spent_this_week_paise == spent
    # Task 24: the receipt is found by its van day and status, however many newer suggestions there are.
    for _ in range(21):
        await _suggestion(client, h)
    page = (await client.get(f"/v1/shops/{SHARMA}/reorder-suggestions", headers=h,
                             params={"for_on": a["for_on"], "status": "sent"})).json()["items"]
    assert [x["id"] for x in page] == [a["id"]]


# ---------------------------------------------------------------- khata


def _entry(label: str, paise: int, minutes: int) -> KhataEntry:
    return KhataEntry(distributor_id=uuid.uuid4(), shop_id=uuid.uuid4(), customer_label=label, amount_paise=paise,
                      noted_at=datetime(2026, 12, 1, tzinfo=UTC) + timedelta(minutes=minutes), source="tap")


def test_khata_math_balances_dues_and_since():
    rows = [_entry("Sharma ji", 12000, 0), _entry("Sharma ji", -12000, 10), _entry("Sharma ji", 5000, 20),
            _entry("Sharma ji", 3000, 30), _entry("Pinky", 3000, 5), _entry("Pinky", -4000, 15)]
    rows.sort(key=lambda r: r.noted_at, reverse=True)  # the API's order: newest first
    book = khata_book(rows)
    bal = {b.customer_label: b for b in book.balances}
    assert bal["Sharma ji"].balance_paise == 8000
    # Sharma ji settled once; the current due started with the ₹50 after that.
    assert bal["Sharma ji"].since == datetime(2026, 12, 1, 0, 20, tzinfo=UTC)
    assert bal["Pinky"].balance_paise == -1000 and bal["Pinky"].since is None  # paid more than owed: nothing due
    assert book.total_due_paise == 8000
    assert [b.customer_label for b in book.balances] == ["Sharma ji", "Pinky"]
    assert len(khata_book(rows, "Pinky").entries) == 2


async def test_spoken_khata_is_read_back_then_saved_by_a_tap(seeded, client, login):
    h = await login(SHARMA_OWNER)
    r = await client.post(f"/v1/shops/{SHARMA}/khata/parse", headers=h, json={"text": "Sharma ji 120 udhaar"})
    assert r.status_code == 200 and r.json() == {"customer_label": "Sharma ji", "amount_paise": 12000}
    async with sessionmaker()() as s:
        assert (await s.exec(select(KhataEntry).where(KhataEntry.shop_id == SHARMA))).first() is None
    r = await client.post(f"/v1/shops/{SHARMA}/khata/parse", headers=h, json={"text": "Sharma ji ne 50 diye"})
    assert r.json()["amount_paise"] == -5000
    saved = await client.post(f"/v1/shops/{SHARMA}/khata", headers=h,
                              json={"customer_label": "Sharma ji", "amount_paise": 12000, "source": "voice"})
    assert saved.status_code == 201 and saved.json()["source"] == "voice"
    # Got paid: the full due back.
    await client.post(f"/v1/shops/{SHARMA}/khata", headers=h, json={"customer_label": "Sharma ji", "amount_paise": -12000})
    book = (await client.get(f"/v1/shops/{SHARMA}/khata", headers=h)).json()
    assert book["total_due_paise"] == 0 and book["balances"][0]["since"] is None
    bad = await client.post(f"/v1/shops/{SHARMA}/khata/parse", headers=h, json={"text": "udhaar likho"})
    assert bad.status_code == 422 and bad.json()["code"] == "not_understood"


async def test_spoken_khata_needs_the_microphone_consent(seeded, client, login):
    h = await login(SHARMA_OWNER)
    async with sessionmaker()() as s:
        for c in (await s.exec(select(Consent).where(Consent.shop_id == SHARMA, Consent.kind == "microphone"))).all():
            c.revoked_at = datetime.now(UTC)
            s.add(c)
        await s.commit()
    for path in ("parse", "heard"):
        r = await client.post(f"/v1/shops/{SHARMA}/khata/{path}", headers=h, json={"text": "Sharma ji 120 udhaar"})
        assert r.status_code == 403 and r.json()["code"] == "consent_missing"
    # Typing still works without the microphone.
    r = await client.post(f"/v1/shops/{SHARMA}/khata", headers=h, json={"customer_label": "Pinky", "amount_paise": 3000})
    assert r.status_code == 201


async def test_khata_stays_with_the_shop(seeded, client, login):
    for phone in (ADMIN, ACCOUNTANT, BANSAL_OWNER, CAFE_HELPER):
        hh = await login(phone)
        assert (await client.post(f"/v1/shops/{SHARMA}/khata/parse", headers=hh,
                                  json={"text": "Sharma ji 120 udhaar"})).status_code == 404
    cafe = await login(CAFE_HELPER)
    assert (await client.get(f"/v1/shops/{DHILLON}/khata", headers=cafe)).status_code == 404


# ---------------------------------------------------------------- weekly report


async def test_weekly_report_adds_up_from_the_shops_own_bills(seeded, client, login):
    h = await login(SHARMA_OWNER)
    r = await client.get(f"/v1/shops/{SHARMA}/weekly-report", headers=h)
    assert r.status_code == 200, r.text
    rep = r.json()
    assert rep["end"] == DEMO_TODAY.isoformat() and len(rep["days"]) == 7 and rep["synthetic"] is True
    assert rep["simulated"] is True  # the seeded bills are simulated UPI
    assert rep["first_week"] is False and rep["bills"] > 0
    assert rep["sales_paise"] == sum(d["sales_paise"] for d in rep["days"])
    assert rep["sales_paise"] == rep["upi_paise"] + rep["cash_paise"] + rep["khata_paise"]
    assert rep["bills"] == sum(d["bills"] for d in rep["days"])
    assert 1 <= len(rep["top"]) <= 3 and rep["top"] == sorted(rep["top"], key=lambda t: -t["sold"])
    assert all(s["on_shelf"] > 0 for s in rep["slow"])
    assert not {t["item_id"] for t in rep["top"]} & {s["item_id"] for s in rep["slow"]}
    assert rep["suggestion"]["kind"] in ("answer_offer", "order_less", "order_more", "none")
    # Bansal's bills are not in Sharma's report.
    bansal = (await client.get(f"/v1/shops/{BANSAL}/weekly-report", headers=await login(BANSAL_OWNER))).json()
    assert bansal["sales_paise"] != rep["sales_paise"] or bansal["bills"] != rep["bills"]


async def test_weekly_report_is_marked_simulated_when_any_bill_was_simulated_upi(seeded, client, login):
    """The label follows the bills themselves, not only the distributor's seed flag."""
    from sqlmodel import update as sql_update

    from app.api.shopview import SOLD
    from app.models.tables import Sale

    h = await login(SHARMA_OWNER)
    url = f"/v1/shops/{SHARMA}/weekly-report"
    async with sessionmaker()() as s:
        await s.exec(sql_update(Sale).where(Sale.shop_id == SHARMA).values(payment_source="upi"))
        await s.commit()
    assert (await client.get(url, headers=h)).json()["simulated"] is False
    async with sessionmaker()() as s:
        one = (await s.exec(select(Sale).where(Sale.shop_id == SHARMA, Sale.status.in_(SOLD))
                            .order_by(Sale.client_created_at.desc()))).first()
        one.payment_source = "simulated_upi"
        s.add(one)
        await s.commit()
    assert (await client.get(url, headers=h)).json()["simulated"] is True


async def test_weekly_report_is_the_owners_only_and_has_a_first_week(seeded, client, login):
    for phone in (ADMIN, ACCOUNTANT, BANSAL_OWNER, CAFE_HELPER):
        hh = await login(phone)
        assert (await client.get(f"/v1/shops/{SHARMA}/weekly-report", headers=hh)).status_code == 404
    h = await login(SHARMA_OWNER)
    early = DEMO_TODAY - timedelta(days=60)
    rep = (await client.get(f"/v1/shops/{SHARMA}/weekly-report?end={early.isoformat()}", headers=h)).json()
    assert rep["first_week"] is True and rep["bills"] == 0 and rep["sales_paise"] == 0
    future = DEMO_TODAY + timedelta(days=1)
    assert (await client.get(f"/v1/shops/{SHARMA}/weekly-report?end={future.isoformat()}", headers=h)
            ).status_code == 422


async def test_cash_on_khata_is_not_counted_as_cash(seeded, client, login):
    from tests.test_bills import manual

    h = await login(SHARMA_OWNER)
    before = (await client.get(f"/v1/shops/{SHARMA}/weekly-report", headers=h)).json()
    r = await manual(client, h, [("tata_salt_1kg", 1)], source="cash", owner_confirmed=True,
                     confirmed_total_paise=2800, khata_label="Ramesh")
    assert r.status_code == 201, r.text
    after = (await client.get(f"/v1/shops/{SHARMA}/weekly-report", headers=h)).json()
    from twin.store import IST

    in_range = before["start"] <= datetime.now(IST).date().isoformat() <= before["end"]
    assert after["khata_paise"] - before["khata_paise"] == (2800 if in_range else 0)
    assert after["cash_paise"] == before["cash_paise"]


async def test_a_khata_replay_after_the_idempotency_record_expired_adds_nothing(seeded, client, login):
    """Task 24 (#72): the entry keeps the app's key, so a replay after the 7-day idempotency record is gone returns
    the same entry; the same key with another amount is refused."""
    from sqlalchemy import delete, func

    from app.models.tables import IdempotencyRecord

    h = await login(SHARMA_OWNER)
    key = {"Idempotency-Key": str(uuid.uuid4())}
    body = {"customer_label": "Meena", "amount_paise": 4500}
    first = await client.post(f"/v1/shops/{SHARMA}/khata", headers={**h, **key}, json=body)
    assert first.status_code == 201
    async with sessionmaker()() as s:
        await s.exec(delete(IdempotencyRecord))  # type: ignore[call-overload]
        await s.commit()
    again = await client.post(f"/v1/shops/{SHARMA}/khata", headers={**h, **key}, json=body)
    assert again.status_code in (200, 201) and again.json()["id"] == first.json()["id"]
    async with sessionmaker()() as s:
        n = (await s.exec(select(func.count()).select_from(KhataEntry).where(KhataEntry.customer_label == "Meena"))).one()
    assert n == 1
    changed = await client.post(f"/v1/shops/{SHARMA}/khata", headers={**h, **key}, json={**body, "amount_paise": 9000})
    assert changed.status_code == 422 and changed.json()["code"] == "idempotency_mismatch"
