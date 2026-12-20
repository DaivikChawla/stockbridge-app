"""Counter flow on Postgres (prompt 14): heard lines, UPI payments, the checksum's three outcomes, the one tap,
Manual mode, fallbacks in the event stream, and the speech socket (with a fake Sarvam)."""
from __future__ import annotations

import asyncio
import json
import uuid
from datetime import UTC, datetime, timedelta

import httpx
import pytest
from sqlalchemy import update
from sqlmodel import select

from app.db import sessionmaker
from app.models.tables import CounterLine, Event, Lot, PaymentEvent, Sale, SaleLine
from tests.demo_ids import BANSAL, BANSAL_OWNER, CAFE_HELPER, DHILLON, DHILLON_OWNER, SHARMA, SHARMA_LOT, SHARMA_OWNER

pytestmark = pytest.mark.db


def now() -> str:
    return datetime.now(UTC).isoformat()


async def heard(client, h, text: str, shop=SHARMA, uid: str | None = None):
    r = await client.post(f"/v1/counter/{shop}/heard", headers=h,
                          json={"text": text, "utterance_id": uid or uuid.uuid4().hex})
    assert r.status_code == 200, r.text
    return r.json()


async def pay(client, h, paise: int, shop=SHARMA, hash_: str | None = None, **extra):
    body = {"shop_id": str(shop), "amount_paise": paise, "upi_app": "phonepe", "posted_at": now(),
            "notification_hash": hash_ or uuid.uuid4().hex, **extra}
    return await client.post("/v1/payments/notification", headers=h, json=body)


async def event_types(after: int = 0) -> list[str]:
    async with sessionmaker()() as s:
        return [e.type for e in (await s.exec(select(Event).where(Event.seq > after).order_by(Event.seq))).all()]


async def head() -> int:
    async with sessionmaker()() as s:
        last = (await s.exec(select(Event.seq).order_by(Event.seq.desc()))).first()
        return last or 0


async def lot_qty(lot_id) -> int:
    async with sessionmaker()() as s:
        return (await s.get(Lot, lot_id, populate_existing=True)).qty


async def test_auto_mode_heard_then_paid_saves_the_bill_and_takes_stock(client, login, seeded):
    h = await login(SHARMA_OWNER)
    before, start = await lot_qty(SHARMA_LOT), await head()
    out = await heard(client, h, "bhaiya ek horlicks aur do lays dena")
    assert len(out["counter"]["lines"]) == 2 and out["parser"] == "rules"
    assert set(out["timings_ms"]) >= {"parse_ms", "save_ms", "total_ms"}
    r = await pay(client, h, 25000 + 2 * 1000)
    assert r.status_code == 200, r.text
    body = r.json()
    assert body["status"] == "saved" and body["sale"]["total_paise"] == 27000
    assert {"checksum_ms", "save_ms", "total_ms"} <= set(body["timings_ms"])
    assert await lot_qty(SHARMA_LOT) == before - 1  # FEFO took the Horlicks from Sharma's lot
    types = await event_types(start)
    assert "sale.saved" in types and "stock.changed" in types
    counter = (await client.get(f"/v1/counter/{SHARMA}", headers=h)).json()
    assert counter["lines"] == []  # the payment took both lines


async def test_clear_keeps_saved_bills_and_discards_pending_transcripts(client, login, seeded, monkeypatch):
    from app import capture_flow

    h = await login(SHARMA_OWNER)
    path = f"/v1/counter/{SHARMA}"
    await heard(client, h, "two lays")
    saved = (await pay(client, h, 2000)).json()["sale"]
    await heard(client, h, "one kurkure")
    parse_started, allow_parse = asyncio.Event(), asyncio.Event()
    real_parse = capture_flow.parse_text

    async def pause_parse(text, *args, **kwargs):
        if text == "one lays":
            parse_started.set()
            await allow_parse.wait()
        return await real_parse(text, *args, **kwargs)

    monkeypatch.setattr(capture_flow, "parse_text", pause_parse)
    running = asyncio.create_task(heard(client, h, "one lays"))
    try:
        await asyncio.wait_for(parse_started.wait(), timeout=5)
        cleared = await client.post(f"{path}/edit", headers=h, json={"clear": True, "utterance_ids": ["late"]})
        assert cleared.status_code == 200, cleared.text
        assert cleared.json()["lines"] == []
    finally:
        allow_parse.set()
    assert (await running)["counter"]["lines"] == []
    assert (await heard(client, h, "one kurkure", uid="late"))["counter"]["lines"] == []
    assert (await client.get(f"/v1/sales/{saved['id']}", headers=h)).json()["status"] == "saved"
    assert "counter.changed" in await event_types()

    # The next payment must wait for its own words, even though the cleared basket matched the amount.
    assert (await pay(client, h, 1000)).json()["status"] == "waiting"
    matched = (await heard(client, h, "one dairy milk"))["sale"]
    assert matched["status"] == "saved" and matched["lines"][0]["item_id"] == "dairymilk_10"
    await heard(client, h, "two lays", uid="held")
    flagged = (await pay(client, h, 7000)).json()["sale"]
    assert flagged["status"] == "flagged"
    assert (await client.post(f"{path}/edit", headers=h, json={"clear": True})).status_code == 200
    assert (await pay(client, h, 2000)).json()["status"] == "waiting"
    async with sessionmaker()() as s:
        line = (await s.exec(select(CounterLine).where(CounterLine.utterance_id == "held"))).one()
        assert str(line.sale_id) == flagged["id"]


@pytest.mark.parametrize("cash", [True, False], ids=["cash", "upi"])
async def test_counter_edits_are_used_by_the_saved_bill(client, login, seeded, cash):
    h = await login(SHARMA_OWNER)
    path = f"/v1/counter/{SHARMA}"
    lays, kurkure = (await heard(client, h, "one lays and one kurkure"))["counter"]["lines"]
    response = await client.post(f"{path}/edit", headers=h, json={"quantities": {lays["id"]: 2, kurkure["id"]: 0}})
    assert response.status_code == 200, response.text
    counter = response.json()
    assert [(line["id"], line["qty"]) for line in counter["lines"]] == [(lays["id"], 2)]
    assert counter["cash_total_paise"] == 2000
    if cash:
        button = {"owner_confirmed": True, "line_ids": [lays["id"]], "total_paise": 2000}
        response = await client.post(f"{path}/close", headers=h, json=button)
        assert response.status_code == 201, response.text
        sale = response.json()
    else:
        sale = (await pay(client, h, 2000)).json()["sale"]
    assert sale["status"] == ("cash_confirmed" if cash else "saved")
    assert [(line["item_id"], line["qty"]) for line in sale["lines"]] == [("lays_10", 2)]
    assert (await client.get(path, headers=h)).json()["lines"] == []
    assert (await client.post(f"{path}/edit", headers=h, json={"quantities": {lays["id"]: 0}})).status_code == 409


@pytest.mark.parametrize("amounts", [(3000, 2000), (2000, 3000)], ids=["in-order", "out-of-order"])
async def test_whole_utterances_separate_two_customers_in_one_pause_cluster(client, login, seeded, amounts):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "two lays and one kurkure", uid="customer-1")
    await heard(client, h, "one dairy milk and one lays", uid="customer-2")

    # Force the same pause cluster even if a loaded CI runner took over four seconds between requests.
    async with sessionmaker()() as s:
        rows = (await s.exec(select(CounterLine).where(CounterLine.shop_id == SHARMA))).all()
        at = datetime.now(UTC) - timedelta(seconds=2)
        for line in rows:
            line.heard_at = at + timedelta(seconds=int(line.utterance_id[-1]))
        await s.commit()

    baskets = {3000: {"lays_10": 2, "kurkure_10": 1}, 2000: {"dairymilk_10": 1, "lays_10": 1}}
    for amount in amounts:
        payment = (await pay(client, h, amount)).json()
        assert payment["status"] == "needs_answer"
        question = payment["sale"]["question"]
        assert question["kind"] == "confirm"
        assert {line["item_id"]: line["qty"] for line in question["bill"]} == baskets[amount]


async def test_a_spoken_quantity_the_model_dropped_is_kept(client, login, seeded, monkeypatch):
    """Task 34a, found on the S24: "5 lays ke packet" was saved as 1 because the model's answer came first."""
    from speech import llm

    reply = {"lines": [{"op": "add", "qty": 1, "candidates": ["lays_10"], "heard": "lays"}]}

    def answer(request: httpx.Request) -> httpx.Response:
        return httpx.Response(200, json={"choices": [{"message": {"content": json.dumps(reply)}}]})
    monkeypatch.setattr(llm, "transport", httpx.MockTransport(answer))
    monkeypatch.setattr(llm, "_cfg", lambda: ("test-key", "test-model", "http://nim.test/v1/chat/completions"))
    h = await login(SHARMA_OWNER)
    out = await heard(client, h, "5 lays ke packet")
    assert out["parser"] == "rules" and out["fallback"] is None
    assert [(ln["qty"], ln["candidates"]) for ln in out["counter"]["lines"]] == [(5, ["lays_10"])]
    body = (await pay(client, h, 5 * 1000)).json()
    assert body["status"] == "saved" and body["sale"]["total_paise"] == 5000 and body["sale"]["parser"] == "rules"
    assert [(ln["item_id"], ln["qty"]) for ln in body["sale"]["lines"]] == [("lays_10", 5)]


async def test_two_packs_fit_asks_one_question_then_saves(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "ek good day ek surf de do")
    start = await head()
    body = (await pay(client, h, 3000)).json()
    assert body["status"] == "needs_answer"
    q = body["sale"]["question"]
    assert q["kind"] == "pack" and len(q["options"]) == 2
    assert await event_types(start) == ["sale.needs_answer"]
    sale_id = body["sale"]["id"]
    pick = q["options"][1]["item_id"]
    r = await client.post(f"/v1/sales/{sale_id}/answer", headers=h, json={"line": q["line"], "item_id": pick})
    assert r.status_code == 200, r.text
    assert r.json()["status"] == "saved" and sum(ln["qty"] * ln["unit_price_paise"] for ln in r.json()["lines"]) == 3000
    assert "sale.saved" in await event_types(start)
    again = await client.post(f"/v1/sales/{sale_id}/answer", headers=h, json={"line": 0, "item_id": pick})
    assert again.status_code == 409


async def test_nothing_fits_is_flagged_and_stock_is_untouched(client, login, seeded):
    h = await login(SHARMA_OWNER)
    before = await lot_qty(SHARMA_LOT)
    await heard(client, h, "ek horlicks")
    body = (await pay(client, h, 9900)).json()
    assert body["status"] == "flagged" and body["sale"]["checksum_result"] == "mismatch"
    assert await lot_qty(SHARMA_LOT) == before
    # A flagged bill holds its words (task 36): they are not on the counter for the next customer.
    assert (await client.get(f"/v1/counter/{SHARMA}", headers=h)).json()["lines"] == []
    # The very next payment adds up exactly with them: they move to it, and the owner confirms (never silent).
    second = (await pay(client, h, 25000)).json()
    assert second["status"] == "needs_answer" and second["sale"]["question"]["kind"] == "confirm"
    r = await client.post(f"/v1/sales/{second['sale']['id']}/answer", headers=h, json={"confirm": True})
    assert r.json()["status"] == "saved" and await lot_qty(SHARMA_LOT) == before - 1
    first = (await client.get(f"/v1/sales/{body['sale']['id']}", headers=h)).json()
    assert first["status"] == "flagged" and first["checksum_result"] == "empty" and first["lines"] == []


async def test_tv_noise_line_is_left_out_only_after_the_owner_confirms(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "teen parle g")
    await heard(client, h, "ek dettol")  # the TV
    await heard(client, h, "ek surf")
    body = (await pay(client, h, 5000)).json()
    assert body["status"] == "needs_answer"
    q = body["sale"]["question"]
    assert q["kind"] == "confirm" and q["left_out"][0]["heard"] == "dettol"
    left = (await client.get(f"/v1/counter/{SHARMA}", headers=h)).json()["lines"]
    assert [ln["candidates"] for ln in left] == [["dettol_75"]]  # stays for the next customer
    r = await client.post(f"/v1/sales/{body['sale']['id']}/answer", headers=h, json={"confirm": True})
    assert r.status_code == 200 and r.json()["status"] == "saved"
    assert {ln["item_id"] for ln in r.json()["lines"]} == {"parle_g_10", "surf_20"}


async def test_saying_no_to_the_confirm_flags_and_keeps_the_lines_on_it(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "teen parle g")
    await heard(client, h, "ek dettol")
    await heard(client, h, "ek surf")
    body = (await pay(client, h, 5000)).json()
    r = await client.post(f"/v1/sales/{body['sale']['id']}/answer", headers=h, json={"confirm": False})
    assert r.json()["status"] == "flagged"
    # The bill keeps the two lines it was read from (task 36); only the line it left out is still on the counter.
    left = (await client.get(f"/v1/counter/{SHARMA}", headers=h)).json()["lines"]
    assert [ln["candidates"] for ln in left] == [["dettol_75"]]
    # The next words within 30 s don't bring the rejected question back.
    out = await heard(client, h, "ek kurkure")
    assert out["sale"] is None
    async with sessionmaker()() as s:
        assert (await s.get(Sale, uuid.UUID(body["sale"]["id"]))).status == "flagged"


async def test_payment_before_the_words_waits_then_closes(client, login, seeded):
    h = await login(SHARMA_OWNER)
    start = await head()
    body = (await pay(client, h, 2800)).json()
    assert body["status"] == "waiting" and body["prompt_manual"] is True and body["sale"] is None
    out = await heard(client, h, "ek tata namak")
    assert out["sale"]["status"] == "saved" and out["counter"]["lines"] == []
    types = await event_types(start)
    assert types[0] == "agent.step" and "sale.saved" in types
    async with sessionmaker()() as s:
        ev = (await s.exec(select(Event).where(Event.type == "agent.step", Event.seq > start))).first()
        assert ev.payload["step"] == "fallback" and ev.payload["reason"] == "nothing_heard"


async def test_old_lines_are_not_on_a_new_payment(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "ek tata namak")
    async with sessionmaker()() as s:
        await s.exec(update(CounterLine).values(heard_at=datetime.now(UTC) - timedelta(minutes=5)))
        await s.commit()
    assert (await pay(client, h, 2800)).json()["status"] == "waiting"


async def test_duplicate_notification_gives_the_first_result(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "ek tata namak")
    a = (await pay(client, h, 2800, hash_="dup-notification-0001")).json()
    b = (await pay(client, h, 2800, hash_="dup-notification-0001")).json()
    assert a["payment_id"] == b["payment_id"] and a["sale"]["id"] == b["sale"]["id"]
    async with sessionmaker()() as s:
        assert len((await s.exec(select(Sale).where(Sale.mode == "auto"))).all()) == 1


async def test_raw_notification_text_is_parsed_and_debits_are_ignored(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "ek tata namak")
    base = {"shop_id": str(SHARMA), "posted_at": now(), "package": "com.google.android.apps.nbu.paisa.user"}
    r = await client.post("/v1/payments/notification", headers=h, json={**base, "text": "You paid ₹28 to Rahul"})
    assert r.json()["status"] == "ignored"
    r = await client.post("/v1/payments/notification", headers=h,
                          json={**base, "text": "Rahul K paid you ₹28.00 UPI Ref No 432112345678"})
    assert r.json()["status"] == "saved" and r.json()["upi_app"] == "gpay"
    async with sessionmaker()() as s:
        p = (await s.exec(select(PaymentEvent))).one()
        assert "Rahul" not in p.notification_hash


async def test_the_same_utterance_twice_is_one_line(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "do lays", uid="utt-1")
    out = await heard(client, h, "do lays", uid="utt-1")
    assert len(out["counter"]["lines"]) == 1 and out["counter"]["lines"][0]["qty"] == 2


async def test_cash_in_auto_mode_needs_the_owner(client, login, seeded):
    h = await login(SHARMA_OWNER)
    out = await heard(client, h, "ek tata namak do lays")
    assert out["counter"]["cash_total_paise"] == 4800
    seen = {"line_ids": [ln["id"] for ln in out["counter"]["lines"]], "total_paise": 4800}
    r = await client.post(f"/v1/counter/{SHARMA}/close", headers=h, json={"owner_confirmed": False, **seen})
    assert r.status_code == 422
    r = await client.post(f"/v1/counter/{SHARMA}/close", headers=h,
                          json={"owner_confirmed": True, **seen, "total_paise": 9999})
    assert r.status_code == 409 and r.json()["code"] == "total_changed"
    await heard(client, h, "ek dettol")  # the next customer, after the owner looked: not on this bill
    r = await client.post(f"/v1/counter/{SHARMA}/close", headers=h, json={"owner_confirmed": True, **seen})
    assert r.status_code == 201 and r.json()["status"] == "cash_confirmed" and r.json()["payment_source"] == "cash"
    assert {ln["item_id"] for ln in r.json()["lines"]} == {"tata_salt_1kg", "lays_10"}
    again = await client.post(f"/v1/counter/{SHARMA}/close", headers=h, json={"owner_confirmed": True, **seen})
    assert again.status_code == 409 and again.json()["code"] == "counter_changed"


async def test_manual_mode_tiles_text_and_cash(client, login, seeded):
    h = await login(SHARMA_OWNER)
    r = await client.post("/v1/sales", headers=h, json={
        "shop_id": str(SHARMA), "items": [{"item_id": "maggi_14", "qty": 2}, {"item_id": "lays_10", "qty": 1}],
        "paid_paise": 3800, "payment_source": "upi"})
    assert r.status_code == 201 and r.json()["status"] == "saved" and r.json()["parser"] == "tiles"
    r = await client.post("/v1/sales", headers=h, json={
        "shop_id": str(SHARMA), "items": [{"item_id": "maggi_14", "qty": 2}], "paid_paise": 5000,
        "payment_source": "upi"})
    assert r.json()["status"] == "flagged"
    r = await client.post("/v1/sales", headers=h, json={
        "shop_id": str(SHARMA), "text": "ek tata namak", "payment_source": "cash"})
    assert r.status_code == 422
    r = await client.post("/v1/sales", headers=h, json={
        "shop_id": str(SHARMA), "text": "ek tata namak", "payment_source": "cash", "owner_confirmed": True})
    assert r.json()["status"] == "cash_confirmed" and r.json()["total_paise"] == 2800
    r = await client.post("/v1/sales", headers=h, json={
        "shop_id": str(SHARMA), "items": [{"item_id": "iphone", "qty": 1}], "paid_paise": 100, "payment_source": "upi"})
    assert r.status_code == 422


async def test_manual_bill_with_its_notification_is_not_billed_twice(client, login, seeded):
    h = await login(SHARMA_OWNER)
    r = await client.post("/v1/sales", headers=h, json={
        "shop_id": str(SHARMA), "items": [{"item_id": "tata_salt_1kg", "qty": 1}], "paid_paise": 2800,
        "payment_source": "upi", "notification_hash": "manual-hash-000001", "upi_app": "paytm"})
    assert r.status_code == 201
    again = (await pay(client, h, 2800, hash_="manual-hash-000001")).json()
    assert again["sale"]["id"] == r.json()["id"]


async def test_manual_bill_for_a_waiting_payment_by_id(client, login, seeded):
    h = await login(SHARMA_OWNER)
    waiting = (await pay(client, h, 2800)).json()
    assert waiting["status"] == "waiting"
    base = {"shop_id": str(SHARMA), "items": [{"item_id": "tata_salt_1kg", "qty": 1}], "payment_source": "upi",
            "payment_id": waiting["payment_id"]}
    r = await client.post("/v1/sales", headers=h, json={**base, "paid_paise": 5000})
    assert r.status_code == 422 and r.json()["code"] == "payment_amount_differs"
    r = await client.post("/v1/sales", headers=h, json={**base, "paid_paise": 2800})
    assert r.status_code == 201 and r.json()["status"] == "saved"
    out = await heard(client, h, "ek tata namak")  # late words: the payment has its bill, no second one
    assert out["sale"] is None
    async with sessionmaker()() as s:
        assert len((await s.exec(select(Sale).where(Sale.paid_paise == 2800))).all()) == 1


async def test_consent_and_roles(client, login, seeded):
    # Dhillon has no microphone or notification consent in the seed.
    h = await login(DHILLON_OWNER)
    r = await client.post(f"/v1/counter/{DHILLON}/heard", headers=h, json={"text": "ek lays", "utterance_id": "u1"})
    assert r.status_code == 403 and r.json()["code"] == "consent_missing"
    assert (await pay(client, h, 1000, shop=DHILLON)).json()["code"] == "consent_missing"
    # Another shop's owner can't see Sharma's counter; the café helper never sees bills.
    hb = await login(BANSAL_OWNER)
    assert (await client.get(f"/v1/counter/{SHARMA}", headers=hb)).status_code == 404
    hc = await login(CAFE_HELPER)
    assert (await client.get(f"/v1/counter/{DHILLON}", headers=hc)).status_code == 403
    assert (await client.get(f"/v1/counter/{BANSAL}", headers=hb)).status_code == 200


async def test_llm_down_falls_back_to_rules_and_says_so_in_the_trace(client, login, seeded, monkeypatch):
    from speech import llm

    def boom(request):
        raise httpx.ConnectError("down")
    monkeypatch.setattr(llm, "transport", httpx.MockTransport(boom))
    monkeypatch.setattr(llm, "_cfg", lambda: ("k", "m", "http://nim.test/v1/chat/completions"))
    h = await login(SHARMA_OWNER)
    start = await head()
    out = await heard(client, h, "ek tata namak")
    assert out["parser"] == "rules" and out["fallback"] == "rules"
    async with sessionmaker()() as s:
        ev = (await s.exec(select(Event).where(Event.type == "agent.step", Event.seq > start))).one()
        assert (ev.payload["stage"], ev.payload["from"], ev.payload["to"]) == ("parse", "llm", "rules")
        assert ev.audiences == [f"route:{ev.route_id}"]


async def test_sale_lines_keep_only_matched_words(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "bhaiya mera number 9876543210 hai, ek tata namak")
    await pay(client, h, 2800)
    async with sessionmaker()() as s:
        for ln in (await s.exec(select(SaleLine).where(SaleLine.item_id == "tata_salt_1kg",
                                                       SaleLine.heard.is_not(None)))).all():
            assert "9876" not in ln.heard and "bhaiya" not in ln.heard


# ---------------------------------------------------------------- the speech socket


class FakeSarvam:
    """Speaks the part of Sarvam's protocol the proxy uses. `script`: what to yield per audio frame."""

    instances: list[FakeSarvam] = []

    def __init__(self, key, url, *, language="hi", keyterms=None, fail_on_open=False, fail_after=None, diarize=False):
        self.keyterms, self.language, self.frames, self.pings = keyterms or [], language, 0, 0
        self.diarize = diarize
        self.fail_on_open, self.fail_after = fail_on_open, fail_after
        self.q: asyncio.Queue = asyncio.Queue()
        FakeSarvam.instances.append(self)

    async def __aenter__(self):
        from speech.sarvam import SarvamError
        if self.fail_on_open:
            raise SarvamError("connect_failed")
        return self

    async def __aexit__(self, *a):
        pass

    async def send(self, pcm: bytes):
        self.frames += 1
        if self.fail_after is not None and self.frames > self.fail_after:
            await self.q.put("fail")
            return
        await self.q.put(("partial", "भैया तीन"))
        await self.q.put(("final", "भैया तीन parle g एक surf देना"))

    async def flush(self):
        pass

    async def ping(self):
        self.pings += 1

    def __aiter__(self):
        return self._it()

    async def _it(self):
        from speech.sarvam import SarvamError, Transcript
        while True:
            item = await self.q.get()
            if item == "fail":
                raise SarvamError("internal")
            yield Transcript(item[0] == "final", item[1], *item[2:])


async def _socket(live, phone, shop=SHARMA):
    ws = await live.raw(f"/v1/ws/speech/{shop}", {"type": "auth", "token": await live.token(phone), "locale": "hi"})
    return ws


async def _until(ws, kind, timeout=5):
    while True:
        msg = json.loads(await asyncio.wait_for(ws.recv(), timeout))
        if msg["type"] == kind:
            return msg


async def test_speech_socket_streams_to_sarvam_and_a_payment_saves_the_bill(live, monkeypatch):
    from app.api import speech
    from app.config import get_settings

    monkeypatch.setattr(get_settings(), "sarvam_api_key", "test-key")
    monkeypatch.setattr(speech, "stream_factory", FakeSarvam)
    FakeSarvam.instances.clear()
    ws = await _socket(live, SHARMA_OWNER)
    assert (await _until(ws, "ready"))["stt"] == "sarvam"
    assert "Parle-G" in FakeSarvam.instances[0].keyterms and len(FakeSarvam.instances[0].keyterms) <= 50
    await ws.send(b"\x00\x01" * 1600)  # 100 ms of PCM
    assert (await _until(ws, "transcript.partial"))["text"]
    final = await _until(ws, "transcript.final")
    parsed = await _until(ws, "items.parsed")
    assert final["utterance_id"].startswith("sv-")
    assert len(parsed["counter"]["lines"]) == 2 and "stt_final_ms" in parsed["timings_ms"]
    await ws.close()
    r = await live.http.post("/v1/payments/notification", headers=await live.h(SHARMA_OWNER), json={
        "shop_id": str(SHARMA), "amount_paise": 5000, "upi_app": "phonepe", "posted_at": now(),
        "notification_hash": uuid.uuid4().hex})
    assert r.json()["status"] == "saved"


async def test_a_quiet_counter_keeps_the_sarvam_session_open(live, monkeypatch):
    # The phone sends audio only while someone speaks; Sarvam ends a session after 60 s with no audio or ping.
    from app.api import speech
    from app.config import get_settings

    monkeypatch.setattr(get_settings(), "sarvam_api_key", "test-key")
    monkeypatch.setattr(speech, "stream_factory", FakeSarvam)
    monkeypatch.setattr(speech, "KEEPALIVE_S", 0.2)
    FakeSarvam.instances.clear()
    ws = await _socket(live, SHARMA_OWNER)
    assert (await _until(ws, "ready"))["stt"] == "sarvam"
    await asyncio.sleep(0.7)
    assert FakeSarvam.instances[0].pings >= 2
    await ws.send(b"\x00\x01" * 1600)  # speech after the lull still reaches Sarvam
    assert (await _until(ws, "transcript.final"))["text"]
    await ws.close()


async def test_sarvam_failure_falls_back_to_device_text_and_traces_it(live, monkeypatch):
    from app.api import speech
    from app.config import get_settings

    monkeypatch.setattr(get_settings(), "sarvam_api_key", "test-key")
    monkeypatch.setattr(speech, "stream_factory", lambda *a, **k: FakeSarvam(*a, **k, fail_after=0))
    start = await head()
    ws = await _socket(live, SHARMA_OWNER)
    assert (await _until(ws, "ready"))["stt"] == "sarvam"
    await ws.send(b"\x00" * 3200)
    fb = await _until(ws, "fallback")
    assert fb["to"] == "device"
    await ws.send(json.dumps({"type": "text", "text": "ek tata namak", "utterance_id": "dev-1"}))
    assert len((await _until(ws, "items.parsed"))["counter"]["lines"]) == 1
    await ws.close()
    await asyncio.sleep(0.2)
    async with sessionmaker()() as s:
        ev = (await s.exec(select(Event).where(Event.type == "agent.step", Event.seq > start))).first()
        assert ev is not None and (ev.payload["stage"], ev.payload["to"]) == ("stt", "device")


async def test_revoking_consent_stops_the_audio(live, monkeypatch):
    from app.api import speech
    from app.config import get_settings
    from app.models.tables import Consent

    monkeypatch.setattr(get_settings(), "sarvam_api_key", "test-key")
    monkeypatch.setattr(speech, "stream_factory", FakeSarvam)
    monkeypatch.setattr(speech, "RECHECK_S", 0.0)
    ws = await _socket(live, SHARMA_OWNER)
    await _until(ws, "ready")
    async with sessionmaker()() as s:
        await s.exec(update(Consent).where(Consent.shop_id == SHARMA, Consent.kind == "microphone")
                     .values(revoked_at=datetime.now(UTC)))
        await s.commit()
    from websockets.exceptions import ConnectionClosed
    with pytest.raises(ConnectionClosed) as e:
        for _ in range(20):
            await ws.send(b"\x00" * 3200)
            await asyncio.wait_for(ws.recv(), 2)
    assert e.value.rcvd.code == 4403


async def test_speech_socket_without_a_key_uses_the_device_path(live):
    ws = await _socket(live, SHARMA_OWNER)
    assert (await _until(ws, "ready"))["stt"] == "device"
    await ws.close()


async def test_speech_socket_refuses_without_consent_or_token(live):
    from websockets.exceptions import ConnectionClosed

    for ws, code in [(await _socket(live, DHILLON_OWNER, DHILLON), 4403),
                     (await live.raw(f"/v1/ws/speech/{SHARMA}", {"type": "auth", "token": "nope"}), 4401)]:
        with pytest.raises(ConnectionClosed) as e:
            await asyncio.wait_for(ws.recv(), 5)
        assert e.value.rcvd.code == code


async def test_a_demo_line_takes_the_words_it_stands_in_for(client, login, seeded):
    """DEMO_SCRIPT 0:20 fallback, then 0:38: the basket billed from the demo panel must not join the next one (task 32)."""
    h = await login(SHARMA_OWNER)
    await heard(client, h, "bhaiya teen parle g ek surf dena")
    r = await client.post("/v1/sales", headers=h, json={"shop_id": str(SHARMA), "demo_line": 0, "paid_paise": 5000,
                                                        "payment_source": "simulated_upi"})
    assert r.status_code == 201 and r.json()["status"] == "saved", r.text
    assert (await client.get(f"/v1/counter/{SHARMA}", headers=h)).json()["lines"] == []
    await heard(client, h, "ek surf ek good day de do")
    out = (await pay(client, h, 3000)).json()
    q = out["sale"]["question"]
    assert out["status"] == "needs_answer" and q["kind"] == "pack" and "surf" in q["heard"].lower(), out
    assert {o["item_id"] for o in q["options"]} == {"surf_10", "surf_20"}


async def test_a_demo_line_that_does_not_add_up_keeps_the_heard_words(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "bhaiya teen parle g ek surf dena")
    r = await client.post("/v1/sales", headers=h, json={"shop_id": str(SHARMA), "demo_line": 0, "paid_paise": 5100,
                                                        "payment_source": "simulated_upi"})
    assert r.status_code == 201 and r.json()["status"] == "flagged", r.text
    assert len((await client.get(f"/v1/counter/{SHARMA}", headers=h)).json()["lines"]) == 2


async def test_a_demo_line_sent_late_from_the_outbox_takes_nobodys_words(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "ek surf ek good day de do")  # the customer at the counter now
    old = (datetime.now(UTC) - timedelta(minutes=5)).isoformat()
    r = await client.post("/v1/sales", headers=h, json={"shop_id": str(SHARMA), "demo_line": 0, "paid_paise": 5000,
                                                        "payment_source": "simulated_upi", "client_created_at": old})
    assert r.status_code == 201 and r.json()["status"] == "saved", r.text
    assert len((await client.get(f"/v1/counter/{SHARMA}", headers=h)).json()["lines"]) == 2


# ---------------------------------------------------------------- task 36: unmatched payments (S24, 13 Dec)


async def age_payment(payment_id: str, seconds: float) -> None:
    """Move a payment back in time (the server stamps payments on arrival)."""
    async with sessionmaker()() as s:
        pay = await s.get(PaymentEvent, uuid.UUID(payment_id))
        pay.created_at -= timedelta(seconds=seconds)
        pay.posted_at -= timedelta(seconds=seconds)
        s.add(pay)
        await s.commit()


async def age_all(seconds: float) -> None:
    """Move every payment and heard line back in time, as if `seconds` had passed."""
    async with sessionmaker()() as s:
        await s.exec(update(PaymentEvent).values(created_at=PaymentEvent.created_at - timedelta(seconds=seconds),
                                                 posted_at=PaymentEvent.posted_at - timedelta(seconds=seconds)))
        await s.exec(update(CounterLine).values(heard_at=CounterLine.heard_at - timedelta(seconds=seconds)))
        await s.commit()


async def sale_of(payment_id: str) -> Sale | None:
    async with sessionmaker()() as s:
        pay = await s.get(PaymentEvent, uuid.UUID(payment_id), populate_existing=True)
        return await s.get(Sale, pay.sale_id, populate_existing=True) if pay.sale_id else None


async def held_by(sale_id) -> list[CounterLine]:
    async with sessionmaker()() as s:
        return list((await s.exec(select(CounterLine).where(CounterLine.sale_id == sale_id))).all())


async def test_live_case_1_words_that_do_not_add_up_flag_the_payment_and_manual_takes_it_over(client, login, seeded):
    """17:40:04 Rs 50 paid; 17:40:06 heard "2 Parle-G, 10 Lays" (Rs 120). It used to keep no bill at all."""
    h = await login(SHARMA_OWNER)
    waiting = (await pay(client, h, 5000)).json()
    assert waiting["status"] == "waiting"
    out = await heard(client, h, "2 parle g, 10 lays")
    sale = out["sale"]
    assert sale is not None and sale["status"] == "flagged" and sale["checksum_result"] == "mismatch"
    assert sale["paid_paise"] == 5000 and {ln["item_id"] for ln in sale["lines"]} >= {"lays_10"}
    assert len(await held_by(uuid.UUID(sale["id"]))) == 2 and out["counter"]["lines"] == []
    # Daivik's fix on the phone: Manual tiles tied to that payment. It takes over the flagged bill (no 409).
    r = await client.post("/v1/sales", headers=h, json={
        "shop_id": str(SHARMA), "items": [{"item_id": "parle_g_10", "qty": 2}, {"item_id": "lays_10", "qty": 3}],
        "paid_paise": 5000, "payment_source": "upi", "payment_id": waiting["payment_id"]})
    assert r.status_code == 201, r.text
    assert r.json()["id"] == sale["id"] and r.json()["status"] == "saved" and r.json()["mode"] == "manual"
    async with sessionmaker()() as s:
        assert len((await s.exec(select(Sale).where(Sale.paid_paise == 5000))).all()) == 1
    # A bill the owner settled is not taken over again.
    again = await client.post("/v1/sales", headers=h, json={
        "shop_id": str(SHARMA), "items": [{"item_id": "lays_10", "qty": 5}], "paid_paise": 5000,
        "payment_source": "upi", "payment_id": waiting["payment_id"]})
    assert again.status_code == 409 and again.json()["code"] == "payment_used"


async def test_live_case_2_words_46_seconds_after_the_payment_still_reach_it(client, login, seeded):
    """17:42:13 Rs 50 paid; 17:42:59 heard "6 Parle-G, 4 Lays" (Rs 100), 46 s later. It used to get nothing."""
    h = await login(SHARMA_OWNER)
    p2 = (await pay(client, h, 5000)).json()
    await age_payment(p2["payment_id"], 46)
    out = await heard(client, h, "6 parle g, 4 lays")
    assert out["sale"]["status"] == "flagged" and out["sale"]["paid_paise"] == 5000
    assert (await sale_of(p2["payment_id"])).id == uuid.UUID(out["sale"]["id"])
    assert len(await held_by(uuid.UUID(out["sale"]["id"]))) == 2
    # 17:44:05 Rs 30: the next payment. The 17:42:59 words are the last customer's: not on this bill.
    await age_all(66)
    p3 = (await pay(client, h, 3000)).json()
    assert p3["status"] == "waiting" and p3["sale"] is None
    assert len(await held_by(uuid.UUID(out["sale"]["id"]))) == 2
    # Nothing was ever heard for it: when the next payment comes, it gets an empty flagged bill, never none.
    await age_all(100)
    await pay(client, h, 2800)
    s3 = await sale_of(p3["payment_id"])
    assert s3 is not None and s3.status == "flagged" and s3.checksum_result == "empty" and s3.paid_paise == 3000


async def test_late_words_that_add_up_after_30_seconds_ask_the_owner(client, login, seeded):
    h = await login(SHARMA_OWNER)
    p = (await pay(client, h, 2800)).json()
    await age_payment(p["payment_id"], 46)
    out = await heard(client, h, "ek tata namak")
    assert out["sale"]["status"] == "needs_answer" and out["sale"]["question"]["kind"] == "confirm"
    r = await client.post(f"/v1/sales/{out['sale']['id']}/answer", headers=h, json={"confirm": True})
    assert r.json()["status"] == "saved"


async def test_an_order_said_in_two_goes_after_paying_is_one_bill(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await pay(client, h, 3800)
    first = await heard(client, h, "do maggi")
    assert first["sale"]["status"] == "flagged"
    second = await heard(client, h, "ek lays")
    assert second["sale"]["id"] == first["sale"]["id"] and second["sale"]["status"] == "saved"
    assert {ln["item_id"]: ln["qty"] for ln in second["sale"]["lines"]} == {"maggi_14": 2, "lays_10": 1}


async def test_words_after_the_next_payment_are_not_the_earlier_ones(client, login, seeded):
    h = await login(SHARMA_OWNER)
    a = (await pay(client, h, 2800)).json()
    await age_payment(a["payment_id"], 40)
    b = (await pay(client, h, 2800)).json()
    out = await heard(client, h, "ek tata namak")
    assert out["sale"]["status"] == "saved"
    assert (await sale_of(b["payment_id"])).id == uuid.UUID(out["sale"]["id"])
    assert await sale_of(a["payment_id"]) is None  # still waiting; it gets its flagged bill at the next payment


async def test_the_next_customer_who_spoke_inside_the_last_window_gets_their_words_back(client, login, seeded):
    """A paid Rs 99 and said nothing; B said "ek tata namak" 40 s later (A's window flags it), then paid Rs 28."""
    h = await login(SHARMA_OWNER)
    a = (await pay(client, h, 9900)).json()
    await age_payment(a["payment_id"], 40)
    out = await heard(client, h, "ek tata namak")
    assert out["sale"]["status"] == "flagged"
    b = (await pay(client, h, 2800)).json()
    assert b["status"] == "needs_answer" and b["sale"]["question"]["kind"] == "confirm"
    first = await sale_of(a["payment_id"])
    assert first.status == "flagged" and first.checksum_result == "empty"


async def test_words_left_out_of_the_last_bill_stay_off_the_next_one(client, login, seeded):
    """Rule 3: a line heard before an earlier payment never joins a later payment's bill."""
    h = await login(SHARMA_OWNER)
    await heard(client, h, "ek horlicks")
    await heard(client, h, "ek dettol")
    first = (await pay(client, h, 4500)).json()
    assert first["status"] == "needs_answer"  # Dettol adds up; Horlicks left out
    await client.post(f"/v1/sales/{first['sale']['id']}/answer", headers=h, json={"confirm": True})
    await heard(client, h, "ek tata namak")
    second = (await pay(client, h, 2800)).json()
    assert second["status"] == "saved"  # no question about the Horlicks from the last customer


async def test_a_flagged_bill_emits_no_sale_saved(client, login, seeded):
    """The dashboard's last-sale line shows only settled bills."""
    h = await login(SHARMA_OWNER)
    start = await head()
    await heard(client, h, "ek horlicks")
    await pay(client, h, 9900)
    types = await event_types(start)
    assert "sale.saved" not in types and "sale.updated" in types


async def test_one_alert_posted_twice_with_a_new_key_is_one_payment(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "ek tata namak")
    at = now()
    a = (await pay(client, h, 2800, hash_="first-key-000001", posted_at=at)).json()
    b = (await pay(client, h, 2800, hash_="second-key-00002", posted_at=at)).json()
    assert a["payment_id"] == b["payment_id"] and b["sale"]["id"] == a["sale"]["id"]
    async with sessionmaker()() as s:
        assert len((await s.exec(select(PaymentEvent))).all()) == 1


async def test_words_parsed_while_the_next_payment_came_in_are_that_payments(client, login, seeded, monkeypatch):
    """A Rs 99 payment waits; B says "ek tata namak" and pays Rs 28 while the words are still being parsed."""
    from app.api import counter as api

    h = await login(SHARMA_OWNER)
    a = (await pay(client, h, 9900)).json()
    await age_payment(a["payment_id"], 40)
    b = (await pay(client, h, 2800)).json()
    assert b["status"] == "waiting"
    async with sessionmaker()() as s:
        b_at = (await s.get(PaymentEvent, uuid.UUID(b["payment_id"]))).created_at
    monkeypatch.setattr(api, "utcnow", lambda: b_at - timedelta(seconds=1))  # heard just before B's payment
    out = await heard(client, h, "ek tata namak")
    assert out["sale"]["status"] == "saved" and out["sale"]["paid_paise"] == 2800
    assert await sale_of(a["payment_id"]) is None


async def test_the_last_payment_gets_its_flagged_bill_when_the_counter_next_hears_someone(client, login, seeded):
    h = await login(SHARMA_OWNER)
    a = (await pay(client, h, 3000)).json()
    await age_payment(a["payment_id"], 100)
    await heard(client, h, "ek lays")  # the next customer, long after
    s = await sale_of(a["payment_id"])
    assert s is not None and s.status == "flagged" and s.checksum_result == "empty"


async def test_saying_no_emits_no_sale_saved(client, login, seeded):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "teen parle g")
    await heard(client, h, "ek dettol")
    await heard(client, h, "ek surf")
    body = (await pay(client, h, 5000)).json()
    start = await head()
    await client.post(f"/v1/sales/{body['sale']['id']}/answer", headers=h, json={"confirm": False})
    assert await event_types(start) == ["sale.updated"]


async def test_manual_takes_over_a_late_question_nobody_answered(client, login, seeded):
    """The phone handed the payment to Manual at 30 s; words at 46 s asked a confirm question meanwhile."""
    h = await login(SHARMA_OWNER)
    p = (await pay(client, h, 2800)).json()
    await age_payment(p["payment_id"], 46)
    asked = (await heard(client, h, "ek tata namak"))["sale"]
    assert asked["status"] == "needs_answer"
    r = await client.post("/v1/sales", headers=h, json={
        "shop_id": str(SHARMA), "items": [{"item_id": "tata_salt_1kg", "qty": 1}], "paid_paise": 2800,
        "payment_source": "upi", "payment_id": p["payment_id"]})
    assert r.status_code == 201 and r.json()["id"] == asked["id"] and r.json()["status"] == "saved"


def _gated_parse(monkeypatch, fail: bool = False):
    """parse_text that holds until the test opens the gate; `entered` is set once the parse runs."""
    from app import capture_flow as cf

    real, gate, entered = cf.parse_text, asyncio.Event(), asyncio.Event()

    async def held(text, cat, use_llm=True):
        entered.set()
        await gate.wait()
        if fail:
            raise RuntimeError("parser crashed")
        return await real(text, cat, use_llm)

    monkeypatch.setattr(cf, "parse_text", held)
    return gate, entered


def _payment_waiting(monkeypatch):
    """Set once a payment is blocked waiting for a parse."""
    from app import capture_flow as cf

    real, waiting = cf.wait_for_parses, asyncio.Event()

    async def spy(shop_id, arrived):
        waiting.set()
        return await real(shop_id, arrived)

    monkeypatch.setattr(cf, "wait_for_parses", spy)
    return waiting


async def test_a_payment_during_a_slow_parse_waits_for_its_words(client, login, seeded, monkeypatch):
    """The model may take up to LLM_TIMEOUT_S. A payment that arrives meanwhile is billed with those words, not on the
    rules' lines alone and not left waiting (Daivik, 14 Dec: accuracy over speed)."""
    from app import capture_flow as cf

    gate, entered = _gated_parse(monkeypatch)
    waiting = _payment_waiting(monkeypatch)
    h = await login(SHARMA_OWNER)
    words = asyncio.create_task(heard(client, h, "ek tata namak"))
    await entered.wait()
    payment = asyncio.create_task(pay(client, h, 2800))
    await waiting.wait()  # the payment is blocked on the parse
    assert not payment.done()
    gate.set()
    body = (await payment).json()
    await words
    assert body["status"] == "saved" and body["sale"]["paid_paise"] == 2800
    assert not cf.parse_running(uuid.UUID(str(SHARMA)))


async def test_a_failed_parse_releases_a_waiting_payment(client, login, seeded, monkeypatch):
    from app import capture_flow as cf

    gate, entered = _gated_parse(monkeypatch, fail=True)
    waiting = _payment_waiting(monkeypatch)
    h = await login(SHARMA_OWNER)

    async def say() -> None:
        with pytest.raises(RuntimeError):
            await client.post(f"/v1/counter/{SHARMA}/heard", headers=h, json={"text": "ek lays", "utterance_id": "x1"})

    words = asyncio.create_task(say())
    await entered.wait()
    payment = asyncio.create_task(pay(client, h, 1000))
    await waiting.wait()
    gate.set()
    await words
    assert (await asyncio.wait_for(payment, 5)).json()["status"] == "waiting"
    assert not cf.parse_running(uuid.UUID(str(SHARMA)))


async def test_a_payment_stops_waiting_at_the_deadline(client, login, seeded, monkeypatch):
    from app import capture_flow as cf
    from app.config import get_settings

    monkeypatch.setattr(get_settings(), "llm_timeout_s", -1.8)  # a 0.2 s wait
    gate, entered = _gated_parse(monkeypatch)
    h = await login(SHARMA_OWNER)
    words = asyncio.create_task(heard(client, h, "ek tata namak"))
    await entered.wait()
    body = (await asyncio.wait_for(pay(client, h, 2800), 5)).json()
    assert body["status"] == "waiting"  # billed without the late words; they close it when they land
    gate.set()
    out = await words
    assert out["sale"]["status"] == "saved" and out["sale"]["paid_paise"] == 2800
    assert cf.PARSE_WAIT_MAX <= 15


async def test_words_that_began_after_the_payment_are_not_waited_for_or_billed(client, login, seeded, monkeypatch):
    """Codex's case: a Rs 20 Surf payment must not take a Rs 10 Lay's the next customer began after it arrived."""
    from app import capture_flow as cf
    from app.api import counter as api

    shop = uuid.UUID(str(SHARMA))
    async with cf.parsing(shop, datetime.now(UTC)):
        assert await cf.wait_for_parses(shop, datetime.now(UTC) - timedelta(seconds=1)) == 0.0
        assert not cf.parse_running(shop, datetime.now(UTC) - timedelta(seconds=1))
    h = await login(SHARMA_OWNER)
    await heard(client, h, "ek surf")
    later = datetime.now(UTC) + timedelta(seconds=3)
    monkeypatch.setattr(api, "utcnow", lambda: later)
    await heard(client, h, "ek lays")  # began after the payment below arrived
    monkeypatch.setattr(api, "utcnow", lambda: datetime.now(UTC))
    body = (await pay(client, h, 2000)).json()
    assert body["status"] == "saved" and [ln["item_id"] for ln in body["sale"]["lines"]] == ["surf_20"]


async def test_two_payments_waiting_on_one_parse_bill_in_arrival_order(client, login, seeded, monkeypatch):
    """A pays Rs 28 for "ek tata namak" (still being parsed); B pays Rs 28 a moment later. A gets the words, B waits."""
    gate, entered = _gated_parse(monkeypatch)
    waiting = _payment_waiting(monkeypatch)
    h = await login(SHARMA_OWNER)
    words = asyncio.create_task(heard(client, h, "ek tata namak"))
    await entered.wait()
    a = asyncio.create_task(pay(client, h, 2800))
    await waiting.wait()
    b = asyncio.create_task(pay(client, h, 2800))
    await asyncio.sleep(0.05)
    gate.set()
    ra, rb = (await a).json(), (await b).json()
    await words
    assert ra["status"] == "saved" and rb["status"] == "waiting"


class TwoVoices(FakeSarvam):
    """p71: one final in which two customers speak back to back, with Sarvam's speaker labels when asked for."""

    async def send(self, pcm: bytes):
        self.frames += 1
        turns = [("0", "ek lays ek kurkure"), ("1", "ek parle g")] if self.diarize else []
        await self.q.put(("final", "ek lays ek kurkure ek parle g", turns))


@pytest.mark.parametrize("diarize", [True, False])
async def test_two_voices_in_one_breath_are_two_customers_with_speaker_labels(live, monkeypatch, diarize):
    from app.api import speech
    from app.config import get_settings

    monkeypatch.setattr(get_settings(), "sarvam_api_key", "test-key")
    monkeypatch.setattr(get_settings(), "sarvam_diarization", diarize)
    monkeypatch.setattr(speech, "stream_factory", TwoVoices)
    TwoVoices.instances.clear()
    ws = await _socket(live, SHARMA_OWNER)
    assert (await _until(ws, "ready"))["stt"] == "sarvam"
    assert TwoVoices.instances[0].diarize is diarize
    await ws.send(b"\x00\x01" * 1600)
    finals = []
    for _ in range(2 if diarize else 1):  # each voice: its final, then its parsed items
        finals.append(await _until(ws, "transcript.final"))
        await _until(ws, "items.parsed")
    if diarize:
        assert [f["utterance_id"][-3:] for f in finals] == ["-s0", "-s1"]
    await ws.close()
    r = await live.http.post("/v1/payments/notification", headers=await live.h(SHARMA_OWNER), json={
        "shop_id": str(SHARMA), "amount_paise": 2000, "upi_app": "phonepe", "posted_at": now(),
        "notification_hash": uuid.uuid4().hex})
    q = r.json()["sale"].get("question") or {}
    if diarize:  # the first voice's Lay's and Kurkure make Rs 20: one reading, for the owner's yes
        assert q.get("kind") == "confirm"
        assert sorted(b["item_id"] for b in q["bill"]) == ["kurkure_10", "lays_10"]
    else:  # Lay's+Kurkure, Lay's+Parle-G and Kurkure+Parle-G all make Rs 20: prices alone can't say
        assert q.get("kind") != "confirm"


@pytest.mark.parametrize("outcome", ["split", "one", "error", "off", "short"])
async def test_batch_split_makes_two_customers_and_never_breaks_the_bill(live, monkeypatch, outcome):
    """p108/p110: SARVAM_BATCH_SPLIT_ENABLED emits the final immediately and runs the Batch API in the background.
    Two speakers: atomically replaces the unbilled base lines with -s0/-s1. One speaker, an error, the switch off or
    a short utterance: the final stays one, as before."""
    from app.api import speech
    from app.config import get_settings

    calls: list[int] = []
    done = asyncio.Event()

    async def splitter(audio, *, api_key, language):
        calls.append(len(audio))
        try:
            if outcome == "error":
                raise RuntimeError("sarvam down")
            return ["ek lays ek kurkure", "ek parle g"] if outcome == "split" else None
        finally:
            done.set()

    monkeypatch.setattr(get_settings(), "sarvam_api_key", "test-key")
    monkeypatch.setattr(get_settings(), "sarvam_diarization", False)
    monkeypatch.setattr(get_settings(), "sarvam_batch_split_enabled", outcome != "off")
    monkeypatch.setattr(speech, "stream_factory", TwoVoices)
    monkeypatch.setattr(speech, "batch_splitter", splitter)
    TwoVoices.instances.clear()
    ws = await _socket(live, SHARMA_OWNER)
    assert (await _until(ws, "ready"))["stt"] == "sarvam"
    seconds = 1 if outcome == "short" else 3
    await ws.send(b"\x00\x01" * 16000 * seconds)  # one frame: one final from the fake
    first_final = await _until(ws, "transcript.final")
    first_parsed = await _until(ws, "items.parsed")
    assert first_final["text"] == "ek lays ek kurkure ek parle g"
    base_uid = first_final["utterance_id"]
    assert {ln["utterance_id"] for ln in first_parsed["counter"]["lines"]} == {base_uid}
    split = outcome == "split"
    if outcome not in ("off", "short"):
        await asyncio.wait_for(done.wait(), timeout=2.0)
    if split:
        replaced = await _until(ws, "items.parsed")
        uids = {ln["utterance_id"] for ln in replaced["counter"]["lines"]}
        assert uids == {f"{base_uid}-s0", f"{base_uid}-s1"}
    await ws.close()
    assert calls == ([] if outcome in ("off", "short") else [16000 * 2 * seconds])
    r = await live.http.post("/v1/payments/notification", headers=await live.h(SHARMA_OWNER), json={
        "shop_id": str(SHARMA), "amount_paise": 2000, "upi_app": "phonepe", "posted_at": now(),
        "notification_hash": uuid.uuid4().hex})
    q = r.json()["sale"].get("question") or {}
    if split:  # the first customer's Lay's and Kurkure make Rs 20: one reading, for the owner's yes
        assert q.get("kind") == "confirm"
        assert sorted(b["item_id"] for b in q["bill"]) == ["kurkure_10", "lays_10"]
    else:
        assert q.get("kind") != "confirm"


async def test_batch_split_does_not_block_one_voice_final(live, monkeypatch):
    """p110: a slow batch splitter must never delay transcript.final or items.parsed for a normal sentence."""
    from app.api import speech
    from app.config import get_settings

    started = asyncio.Event()
    release = asyncio.Event()

    async def slow_splitter(audio, *, api_key, language):
        started.set()
        await release.wait()
        return None

    monkeypatch.setattr(get_settings(), "sarvam_api_key", "test-key")
    monkeypatch.setattr(get_settings(), "sarvam_diarization", False)
    monkeypatch.setattr(get_settings(), "sarvam_batch_split_enabled", True)
    monkeypatch.setattr(speech, "stream_factory", TwoVoices)
    monkeypatch.setattr(speech, "batch_splitter", slow_splitter)
    ws = await _socket(live, SHARMA_OWNER)
    assert (await _until(ws, "ready"))["stt"] == "sarvam"
    await ws.send(b"\x00\x01" * 16000 * 3)
    # Must arrive immediately while slow_splitter is still blocked on `release`.
    final = await asyncio.wait_for(_until(ws, "transcript.final"), timeout=2.0)
    parsed = await asyncio.wait_for(_until(ws, "items.parsed"), timeout=2.0)
    await asyncio.wait_for(started.wait(), timeout=2.0)
    assert not release.is_set()
    assert final["text"] == "ek lays ek kurkure ek parle g"
    assert len(parsed["counter"]["lines"]) == 3
    release.set()
    await ws.close()


async def test_batch_split_does_not_replace_lines_already_on_a_bill(live, monkeypatch):
    """p110: if a payment bills the base utterance before the batch split finishes, leave the bill untouched."""
    from app.api import speech
    from app.config import get_settings
    from app.models.tables import CounterLine

    started = asyncio.Event()
    release = asyncio.Event()
    finished = asyncio.Event()

    async def gated_splitter(audio, *, api_key, language):
        started.set()
        await release.wait()
        try:
            return ["ek lays ek kurkure", "ek parle g"]
        finally:
            finished.set()

    monkeypatch.setattr(get_settings(), "sarvam_api_key", "test-key")
    monkeypatch.setattr(get_settings(), "sarvam_diarization", False)
    monkeypatch.setattr(get_settings(), "sarvam_batch_split_enabled", True)
    monkeypatch.setattr(speech, "stream_factory", TwoVoices)
    monkeypatch.setattr(speech, "batch_splitter", gated_splitter)
    ws = await _socket(live, SHARMA_OWNER)
    assert (await _until(ws, "ready"))["stt"] == "sarvam"
    await ws.send(b"\x00\x01" * 16000 * 3)
    final = await _until(ws, "transcript.final")
    await _until(ws, "items.parsed")
    base_uid = final["utterance_id"]
    await asyncio.wait_for(started.wait(), timeout=2.0)
    # A Rs 30 payment arrives and bills all three Rs 10 items before the splitter finishes.
    pay_res = await live.http.post("/v1/payments/notification", headers=await live.h(SHARMA_OWNER), json={
        "shop_id": str(SHARMA), "amount_paise": 3000, "upi_app": "phonepe", "posted_at": now(),
        "notification_hash": uuid.uuid4().hex})
    assert pay_res.json()["status"] == "saved"
    release.set()
    await asyncio.wait_for(finished.wait(), timeout=2.0)
    await asyncio.sleep(0.15)
    await ws.close()
    async with sessionmaker()() as session:
        rows = list((await session.exec(select(CounterLine).where(CounterLine.shop_id == SHARMA))).all())
    assert {r.utterance_id for r in rows} == {base_uid}
    assert all(r.sale_id is not None for r in rows)


async def test_batch_split_timeout_keeps_single_utterance(live, monkeypatch):
    """p110: a splitter that exceeds SPLIT_TIMEOUT_S is cut off safely and leaves the single utterance intact."""
    from app.api import speech
    from app.config import get_settings
    from app.models.tables import CounterLine

    async def hanging_splitter(audio, *, api_key, language):
        await asyncio.sleep(5.0)
        return ["ek lays ek kurkure", "ek parle g"]

    monkeypatch.setattr(get_settings(), "sarvam_api_key", "test-key")
    monkeypatch.setattr(get_settings(), "sarvam_diarization", False)
    monkeypatch.setattr(get_settings(), "sarvam_batch_split_enabled", True)
    monkeypatch.setattr(speech, "SPLIT_TIMEOUT_S", 0.05)
    monkeypatch.setattr(speech, "stream_factory", TwoVoices)
    monkeypatch.setattr(speech, "batch_splitter", hanging_splitter)
    ws = await _socket(live, SHARMA_OWNER)
    assert (await _until(ws, "ready"))["stt"] == "sarvam"
    await ws.send(b"\x00\x01" * 16000 * 3)
    final = await _until(ws, "transcript.final")
    await _until(ws, "items.parsed")
    base_uid = final["utterance_id"]
    await asyncio.sleep(0.15)
    await ws.close()
    async with sessionmaker()() as session:
        rows = list((await session.exec(select(CounterLine).where(CounterLine.shop_id == SHARMA))).all())
    assert {r.utterance_id for r in rows} == {base_uid}


class RefusesDiarization(FakeSarvam):
    """p71: Sarvam refuses `with_diarization` on the realtime socket: the proxy opens it again without."""

    async def __aenter__(self):
        from speech.sarvam import SarvamError
        if self.diarize:
            raise SarvamError("diarization_refused", "invalid_request")
        return self


async def test_a_refused_speaker_label_request_falls_back_to_plain_sarvam(live, monkeypatch):
    from app.api import speech
    from app.config import get_settings

    monkeypatch.setattr(get_settings(), "sarvam_api_key", "test-key")
    monkeypatch.setattr(get_settings(), "sarvam_diarization", True)
    monkeypatch.setattr(speech, "stream_factory", RefusesDiarization)
    RefusesDiarization.instances.clear()
    ws = await _socket(live, SHARMA_OWNER)
    assert (await _until(ws, "ready"))["stt"] == "sarvam"  # still Sarvam, not the phone's recogniser
    assert [i.diarize for i in RefusesDiarization.instances] == [True, False]
    await ws.close()


async def test_auto_chips_uses_catalogue_when_generic_alias_is_missing(client, login, seeded):
    from app.models.tables import CatalogueItem

    async with sessionmaker()() as session:
        item = (await session.exec(select(CatalogueItem).where(CatalogueItem.id == "lays_10"))).one()
        item.aliases = ["lays"]
        item.local_names = {}
        session.add(item)
        await session.commit()
    headers = await login(SHARMA_OWNER)
    result = await heard(client, headers, "ek chips dedo")
    assert result["parser"] == "rules"
    line, = result["counter"]["lines"]
    assert line["qty"] == 1 and line["candidates"] == ["lays_10"]
    payment = await pay(client, headers, 1000)
    assert payment.status_code == 200, payment.text
    body = payment.json()
    assert body["status"] == "saved"
    assert [(line["item_id"], line["qty"]) for line in body["sale"]["lines"]] == [("lays_10", 1)]


@pytest.mark.parametrize(("transcript", "candidates", "paise", "sold"), [
    ("एक गुड डे और दो मैगी दे दो", {("goodday_10", "goodday_20"): 1, ("maggi_14", "maggi_56"): 2},
     13_200, {"goodday_20": 1, "maggi_56": 2}),
    ("दो पारले जी और एक कुरकुरे", {("parle_g_10", "parle_g_50"): 2, ("kurkure_10",): 1},
     11_000, {"parle_g_50": 2, "kurkure_10": 1}),
    ("दो मैगी और एक लेज़, नहीं लेज़ रहने दो", {("maggi_14", "maggi_56"): 2}, 11_200, {"maggi_56": 2}),
])
async def test_hindi_generic_brand_can_save_larger_packs_after_upi(client, login, seeded, transcript,
                                                                 candidates, paise, sold):
    headers = await login(SHARMA_OWNER)
    result = await heard(client, headers, transcript)
    assert result["parser"] == "rules"
    assert {tuple(line["candidates"]): line["qty"] for line in result["counter"]["lines"]} == candidates
    payment = await pay(client, headers, paise)
    assert payment.status_code == 200, payment.text
    body = payment.json()
    assert body["status"] == "saved"
    assert {line["item_id"]: line["qty"] for line in body["sale"]["lines"]} == sold
