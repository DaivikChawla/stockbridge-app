"""Failure drills (task 31, docs/FAILURE_DRILLS.md): each recovery is visible on the agent page's Recoveries list.

The other drills' recoveries are proven where they live (see `scripts/run-drills.sh` for the full list); these tests
cover the trace lines task 31 added and the list the dashboard reads.
"""
from __future__ import annotations

import uuid
from datetime import UTC, datetime, timedelta

import httpx
import pytest

from tests.demo_ids import ADMIN, ROUTE_ID, SHARMA, SHARMA_OWNER
from tests.test_bills import manual
from tests.test_counter import heard, pay

pytestmark = pytest.mark.db


async def recoveries(client, login) -> list[dict]:
    r = await client.get(f"/v1/routes/{ROUTE_ID}/recoveries", headers=await login(ADMIN))
    assert r.status_code == 200, r.text
    return r.json()["items"]


async def test_a_sale_sent_late_from_the_outbox_is_a_recovery(seeded, client, login):
    h = await login(SHARMA_OWNER)
    made = (datetime.now(UTC) - timedelta(minutes=12)).isoformat()
    body = {"shop_id": str(SHARMA), "items": [{"item_id": "tata_salt_1kg", "qty": 1}], "payment_source": "upi",
            "paid_paise": 2800, "client_created_at": made}
    key = {**h, "Idempotency-Key": str(uuid.uuid4())}
    r = await client.post("/v1/sales", headers=key, json=body)
    assert r.status_code == 201, r.text
    # The outbox resends the row when the first answer was lost: the same bill, no second sale, no second line.
    again = await client.post("/v1/sales", headers=key, json=body)
    assert again.status_code in (200, 201) and again.json()["id"] == r.json()["id"], again.text
    # A sale made just now is not one.
    assert (await manual(client, h, [("lays_10", 1)], paid=1000)).status_code == 201
    items = await recoveries(client, login)
    assert [(i["stage"], i["fell_back_from"], i["to"], i["reason"]) for i in items] == [
        ("sync", "outbox", "server", "offline")]
    assert items[0]["shop_name"] == "Sri Sai Super Mart" and items[0]["shop_id"] == str(SHARMA)


async def test_a_bill_settled_by_one_tap_is_a_recovery(seeded, client, login):
    h = await login(SHARMA_OWNER)
    await heard(client, h, "ek surf ek good day de do")
    body = (await pay(client, h, 3000)).json()
    assert body["status"] == "needs_answer"
    q = body["sale"]["question"]
    assert await recoveries(client, login) == []  # asking is not yet a recovery
    r = await client.post(f"/v1/sales/{body['sale']['id']}/answer", headers=h,
                          json={"line": q["line"], "item_id": "surf_20"})
    assert r.status_code == 200 and r.json()["status"] == "saved", r.text
    items = await recoveries(client, login)
    assert [(i["stage"], i["to"], i["reason"]) for i in items] == [("checksum", "owner_tap", "pack")]


async def test_llm_down_shows_on_the_list_newest_first(seeded, client, login, monkeypatch):
    from speech import llm

    def boom(request):
        raise httpx.ConnectError("down")
    monkeypatch.setattr(llm, "transport", httpx.MockTransport(boom))
    monkeypatch.setattr(llm, "_cfg", lambda: ("k", "m", "http://nim.test/v1/chat/completions"))
    h = await login(SHARMA_OWNER)
    await heard(client, h, "ek tata namak")
    await heard(client, h, "ek lays")
    items = await recoveries(client, login)
    assert [(i["stage"], i["fell_back_from"], i["to"]) for i in items] == [("parse", "llm", "rules")] * 2
    assert items[0]["seq"] > items[1]["seq"]


async def test_only_the_office_reads_recoveries(seeded, client, login):
    r = await client.get(f"/v1/routes/{ROUTE_ID}/recoveries", headers=await login(SHARMA_OWNER))
    assert r.status_code == 404


async def test_a_whatsapp_escalation_is_not_a_recovery(seeded, client, login):
    """Task 33c (D8): the WhatsApp lines share the "fallback" step but carry no stage. They used to show on the list
    as "Recovered from to ."; only capture recoveries belong there."""
    from app.db import sessionmaker
    from app.models.tables import Route
    from app.writes import EventDraft, append_events

    async with sessionmaker()() as s:
        route = await s.get(Route, ROUTE_ID)
        append_events(s, None, route, [EventDraft(
            "agent.step", "agent_cycle", str(uuid.uuid4()), [f"route:{ROUTE_ID}"],
            {"step": "fallback", "msg": "Sent the question on WhatsApp.", "data": {"simulated_channel": "whatsapp"}})])
        await s.commit()
    assert await recoveries(client, login) == []
