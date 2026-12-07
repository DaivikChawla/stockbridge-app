"""Per-audience projection, without a database (ARCHITECTURE §5.3, §8.1). Fail closed everywhere."""
from __future__ import annotations

import uuid
from datetime import UTC, datetime

import pytest

from app.realtime.events import EVENT_TYPES, EventType
from app.realtime.projection import RULES, Audience, Viewer, pick, project
from app.writes import EventDraft, append_events

ROUTE = uuid.uuid4()
SHOP_A, SHOP_B = uuid.uuid4(), uuid.uuid4()
ME = uuid.uuid4()


def rec(type_: str, payload: dict, audiences: list[str] | None = None, actor: uuid.UUID | None = None) -> dict:
    return {"seq": 7, "route_id": ROUTE, "distributor_id": uuid.uuid4(), "type": type_, "entity": "x",
            "entity_id": "1", "version": 2, "payload": payload, "actor_id": actor, "correlation_id": None,
            "occurred_at": datetime(2026, 12, 12, tzinfo=UTC),
            "audiences": tuple(audiences or [f"route:{ROUTE}", f"delivery:{ROUTE}", f"shop:{SHOP_A}", f"shop:{SHOP_B}"])}


ADMIN = Viewer(Audience.admin, f"route:{ROUTE}", ME, ROUTE)
ACCOUNTANT = Viewer(Audience.accountant, f"route:{ROUTE}", ME, ROUTE)
DRIVER = Viewer(Audience.driver, f"delivery:{ROUTE}", ME, ROUTE)
SHOP = Viewer(Audience.shop, f"shop:{SHOP_A}", ME, ROUTE, SHOP_A)


def test_every_type_has_a_rule_and_unknown_types_send_nothing():
    assert {t for t, _ in RULES} == EVENT_TYPES
    assert project(rec("sale.deleted", {"shop_id": str(SHOP_A)}), ADMIN) is None


def test_writing_an_unknown_type_fails():
    class R:
        id, distributor_id, event_seq = ROUTE, uuid.uuid4(), 0

    class S:
        def add(self, _):
            pass

    with pytest.raises(ValueError):
        append_events(S(), None, R(), [EventDraft("twin.changed", "lot", "1", [f"route:{ROUTE}"])])


def test_channel_and_route_must_match():
    r = rec(EventType.stock_changed, {"shop_id": str(SHOP_A)}, [f"route:{ROUTE}"])
    assert project(r, SHOP) is None                                     # not addressed to the shop channel
    other_route = Viewer(Audience.admin, f"route:{ROUTE}", ME, uuid.uuid4())
    assert project(rec(EventType.stock_changed, {"shop_id": str(SHOP_A)}), other_route) is None


def test_shop_rules_need_a_matching_shop_id():
    assert project(rec(EventType.request_created, {"shop_id": str(SHOP_B)}), SHOP) is None
    assert project(rec(EventType.request_created, {}), SHOP) is None     # missing shop_id: nothing
    ok = project(rec(EventType.request_created, {"shop_id": str(SHOP_A), "office": {"rate_b": 3},
                                                 "by_shop": {str(SHOP_A): {"mine": 1}, str(SHOP_B): {"theirs": 2}}}),
                 SHOP)
    assert ok["data"] == {"shop_id": str(SHOP_A), "mine": 1}
    move = {"from_shop_id": str(SHOP_B), "to_shop_id": str(SHOP_A), "qty": 3}
    assert project(rec(EventType.move_committed, move), SHOP)["data"] == {"to_shop_id": str(SHOP_A), "qty": 3,
                                                                       "document_ids": []}  # its own side only


def test_a_move_reaches_each_shop_as_its_own_side_only():
    """Minimal data (AGENTS.md §5, task c4): neither shop learns the other's id or gets the other's drafts."""
    cn, inv = str(uuid.uuid4()), str(uuid.uuid4())
    lot = str(uuid.uuid4())
    move = {"move_id": "m1", "status": "approved", "from_shop_id": str(SHOP_A), "to_shop_id": str(SHOP_B),
            "item_id": "surf_excel_1kg", "lot_id": lot, "qty": 6, "document_ids": [cn, inv], "reason": None,
            "by_shop": {str(SHOP_A): {"document_ids": [cn]}, str(SHOP_B): {"document_ids": [inv]}}}
    receiver = Viewer(Audience.shop, f"shop:{SHOP_B}", ME, ROUTE, SHOP_B)
    for t in (EventType.move_committed, EventType.move_updated):
        giver = project(rec(t, move), SHOP)["data"]
        assert giver["from_shop_id"] == str(SHOP_A) and "to_shop_id" not in giver
        assert giver["document_ids"] == [cn] and "by_shop" not in giver
        taker = project(rec(t, move), receiver)["data"]
        assert taker["to_shop_id"] == str(SHOP_B) and "from_shop_id" not in taker
        assert taker["document_ids"] == [inv] and "by_shop" not in taker
        assert giver["lot_id"] == lot and "lot_id" not in taker  # the lot is the giver's
        assert str(SHOP_A) not in str(taker) and str(SHOP_B) not in str(giver) and cn not in str(taker)
        # An event written before c4 (no by_shop) gives a shop no document ids at all: fail closed.
        old = {k: val for k, val in move.items() if k != "by_shop"}
        assert project(rec(t, old), receiver)["data"]["document_ids"] == []
        # The office keeps the whole move; the accountant its allow-list (both shops, every draft).
        assert project(rec(t, move), ADMIN)["data"] == move
        acc = project(rec(t, move), ACCOUNTANT)["data"]
        assert acc["from_shop_id"] == str(SHOP_A) and acc["to_shop_id"] == str(SHOP_B)
        assert acc["document_ids"] == [cn, inv]
        # A third shop on the route gets nothing, even on its own channel.
        third = uuid.uuid4()
        assert project(rec(t, move, [f"shop:{third}"]), Viewer(Audience.shop, f"shop:{third}", ME, ROUTE, third)) is None


def test_actor_is_hidden_from_shops_and_drivers():
    other = uuid.uuid4()
    r = rec(EventType.stock_changed, {"shop_id": str(SHOP_A)}, actor=other)
    assert project(r, SHOP)["actor_id"] is None
    assert project(r, ADMIN)["actor_id"] == str(other)
    assert project(rec(EventType.stock_changed, {"shop_id": str(SHOP_A)}, actor=ME), SHOP)["actor_id"] == str(ME)


def test_driver_gets_allow_listed_fields_only():
    payload = {"shop_id": str(SHOP_A), "status": "submitted", "counted_qty": 9, "amount_paise": 2000,
               "items": [{"item_id": "horlicks_500", "qty": 9, "mrp_paise": 28500, "value": {"paise": 1}}],
               "office": {"x": 1}}
    d = project(rec(EventType.delivery_updated, payload), DRIVER)["data"]
    assert d == {"shop_id": str(SHOP_A), "status": "submitted", "counted_qty": 9,
                 "items": [{"item_id": "horlicks_500", "qty": 9}]}
    for t in (EventType.sale_saved, EventType.stock_changed, EventType.request_created, EventType.twin_updated,
              EventType.move_committed, EventType.agent_step, EventType.consent_changed):
        assert project(rec(t, {"shop_id": str(SHOP_A)}), DRIVER) is None


def test_sse_resume_prefers_last_event_id():
    from app.realtime.routes import _resume_from

    assert _resume_from(0, "42") == 42 and _resume_from(5, None) == 5 and _resume_from(None, "x") is None


def test_pick_drops_objects_in_scalar_slots():
    assert pick({"qty": {"paise": 5}, "name": "x"}, {"qty": True, "name": True}) == {"qty": None, "name": "x"}
    assert pick({"items": "oops"}, {"items": {"qty": True}}) == {"items": None}


def test_accountant_gets_no_sales_rates_or_requests():
    for t in (EventType.sale_saved, EventType.sale_needs_answer, EventType.request_created, EventType.consent_changed,
              EventType.twin_updated):
        assert project(rec(t, {"shop_id": str(SHOP_A)}), ACCOUNTANT) is None
    m = project(rec(EventType.move_committed, {"qty": 3, "receiver_rate": 0.4, "sales_7d": 2, "by_shop": {},
                                               "velocity": 1.5, "days_of_cover": 4}), ACCOUNTANT)
    assert m["data"] == {"qty": 3}                                  # allow-list: unknown fields never pass
    step = project(rec(EventType.agent_step, {"step": "plan", "msg": "Sharma sells 0.2/day", "data": {"r": 1}}),
                   ACCOUNTANT)
    assert step["data"] == {"step": "plan"}                         # no trace text: it quotes rates


def test_twin_reaches_a_shop_only_as_its_own_slice():
    payload = {"at_risk_paise": 501800, "by_shop": {str(SHOP_A): {"rates": {"surf_20": 1.2}},
                                                     str(SHOP_B): {"rates": {"surf_20": 3.0}}}}
    assert project(rec(EventType.twin_updated, payload), SHOP)["data"] == {"shop_id": str(SHOP_A),
                                                                          "rates": {"surf_20": 1.2}}
    assert project(rec(EventType.twin_updated, {"by_shop": {str(SHOP_B): {}}}), SHOP) is None


def test_shops_get_their_own_reschedule_questions_but_no_unknown_kind():
    """Task 24: the shop app has a Yes/No card for a new-van-day question, so its own shop gets it; another shop and
    a kind the app can't show do not. The office gets every kind."""
    ask = {"shop_id": str(SHOP_A), "kind": "reschedule", "qty": 6}
    for t in (EventType.request_created, EventType.request_answered, EventType.request_updated):
        assert project(rec(t, ask), SHOP) is not None
        assert project(rec(t, {**ask, "shop_id": str(SHOP_B)}), SHOP) is None
        assert project(rec(t, {**ask, "kind": "brand_new_kind"}), SHOP) is None
        assert project(rec(t, ask), ADMIN)["data"] == ask


def test_a_shop_gets_its_pending_stop_and_no_givers_lot_on_a_drop():
    """Task c4: a rebuild can keep a failed leg as its own retry stop; the shop hears about the pending one. A drop's
    lot is the giver's, so the receiving shop's copy has no lot id."""
    lot = str(uuid.uuid4())
    plan = {"plan_id": "p", "version": 3, "date": "2026-12-08", "stops": [
        {"stop_id": "s1", "shop_id": str(SHOP_A), "status": "retry", "fail_reason": "shop_closed", "items": []},
        {"stop_id": "s2", "shop_id": str(SHOP_A), "status": "pending",
         "items": [{"move_id": "m1", "qty": 3, "lot_id": lot, "kind": "drop"}]}]}
    stop = project(rec(EventType.route_updated, plan), SHOP)["data"]["stop"]
    assert stop["stop_id"] == "s2" and stop["items"] == [{"move_id": "m1", "qty": 3, "kind": "drop"}]
    assert project(rec(EventType.route_updated, plan), DRIVER)["data"]["stops"][0]["fail_reason"] == "shop_closed"


def test_documents_between_two_shops_name_each_other():
    """Deliberate (task c4, issue #56 point 1): move events are scoped per shop, but a clearance bill is a GST invoice
    between the two parties, so each party's copy of `document.drafted` names the other one."""
    doc = {"document_id": "d1", "kind": "clearance_bill", "number": "CLR-101", "status": "draft",
           "shop_id": str(SHOP_A), "counterparty_shop_id": str(SHOP_B), "move_id": "m1", "total_paise": 1300}
    giver = project(rec(EventType.document_drafted, doc), SHOP)["data"]
    assert giver["counterparty_shop_id"] == str(SHOP_B)
    # The buyer hears about the bill too, through its own copy addressed to it (service.draft); the full bill with
    # both parties is served to both by /documents.
    receiver = Viewer(Audience.shop, f"shop:{SHOP_B}", ME, ROUTE, SHOP_B)
    theirs = project(rec(EventType.document_drafted, {**doc, "shop_id": str(SHOP_B)}), receiver)["data"]
    assert theirs["number"] == "CLR-101" and theirs["shop_id"] == str(SHOP_B)
    # The giver's own copy is never projected to the buyer, and a third shop gets neither.
    assert project(rec(EventType.document_drafted, doc), receiver) is None
    third = uuid.uuid4()
    assert project(rec(EventType.document_drafted, doc), Viewer(Audience.shop, f"shop:{third}", ME, ROUTE, third)) is None
