from agent.agent import RouteAgent
from app.seed import demo_data
from planner.planner import plan


def fresh():
    twin = demo_data.build()
    return twin, RouteAgent(twin)


def test_plan_respects_budget_and_capacity():
    twin, _ = fresh()
    moves, refusals = plan(twin)
    spend = {}
    for m in moves:
        spend[m.to_shop] = spend.get(m.to_shop, 0) + m.qty * m.unit_price
        sell_days = m.days_to_expiry - twin.policy.lead_days
        assert m.qty <= twin.extra_capacity(m.to_shop, m.item_id, sell_days)
    for sid, s in spend.items():
        assert s <= twin.shops[sid].budget_left


def test_short_dated_stock_is_refused_not_moved():
    twin, agent = fresh()
    agent.run_cycle()
    claims = [d for d in agent.documents if d["type"] == "brand_claim"]
    assert claims, "bread with 2 days left should become a brand claim"
    assert all(m.item_id != "bread_400" for m in agent.moves)


def test_receivers_never_see_giver_sales():
    twin, agent = fresh()
    reqs = agent.run_cycle()
    for r in reqs:
        if r.kind == "take":
            giver = twin.shops[agent.moves[r.move_index].from_shop].name
            assert giver not in r.message


def test_decline_is_remembered_and_replanned():
    twin, agent = fresh()
    reqs = agent.run_cycle()
    take = next(r for r in reqs if r.kind == "take")
    for r in reqs:
        agent.respond(r.id, 0 if r.id == take.id else r.qty)
    assert (take.shop_id, take.item_id) in agent.declined
    assert agent.round >= 2
    later = [r for r in agent.requests.values() if r.round > 1 and r.kind == "take"]
    assert all((r.shop_id, r.item_id) != (take.shop_id, take.item_id) for r in later)


def test_giver_not_asked_twice_after_partial():
    twin, agent = fresh()
    reqs = agent.run_cycle()
    # find a lot with a take; accept the give fully, take partially
    take = next(r for r in reqs if r.kind == "take" and r.qty > 1)
    for r in reqs:
        agent.respond(r.id, r.qty // 2 if r.id == take.id else r.qty)
    later_gives = [r for r in agent.requests.values() if r.round > 1 and r.kind == "give" and r.lot_id == take.lot_id]
    assert all(r.status == "accepted" for r in later_gives)  # auto-accepted from memory, never pending


def test_committed_moves_produce_documents_and_route():
    twin, agent = fresh()
    agent.run_cycle()
    agent.auto_answer(lambda r: r.qty)
    assert agent.committed
    types = {d["type"] for d in agent.documents}
    assert "credit_note" in types and "invoice" in types
    assert agent.route()[0]["action"] == "pick up"


def test_stock_is_conserved():
    twin, agent = fresh()
    before = sum(l.qty for l in twin.lots)
    agent.run_cycle()
    agent.auto_answer(lambda r: r.qty)
    assert sum(l.qty for l in twin.lots) == before


def _scripted(monkeypatch, rounds):
    """Replace the planner with fixed moves per round, so a test can drive a lot through several re-plans."""
    import agent.agent as agent_mod

    calls: list[dict] = []

    def fake_plan(twin, excluded=None, caps=None, lots=None):
        calls.append({"lots": lots})
        return (rounds.pop(0) if rounds else []), []

    monkeypatch.setattr(agent_mod, "plan", fake_plan)
    return calls


def _move(to_shop, qty, lot="L1"):
    from planner.planner import Move
    return Move(lot, "horlicks_500", "B2307", "sharma", to_shop, qty, "take_back", 240, 60)


def test_carried_yes_is_not_counted_twice(monkeypatch):
    """Codex review 4 of #92: a yes the agent re-used in round 2 (not asked again) must not be added to the round-1
    yes when round 3 checks how much the holder agreed to give."""
    twin, agent = fresh()
    next(lt for lt in twin.lots if lt.id == "L1").qty = 20
    _scripted(monkeypatch, [[_move("bansal", 6), _move("school", 3)], [_move("arora", 4)], [_move("kaur", 10)]])
    reqs = agent._plan_round()
    give1 = next(r for r in reqs if r.kind == "give")
    agent.respond(give1.id, 9)  # the holder agrees to give 9
    agent.respond(next(r.id for r in reqs if r.shop_id == "bansal"), 1)  # takes only 1: re-plan
    agent.respond(next(r.id for r in reqs if r.shop_id == "school"), 0)
    give2 = next(r for r in agent.requests.values() if r.kind == "give" and r.round == 2)
    assert give2.status == "accepted"  # 8 left of the yes, 4 planned: carried, not asked
    agent.respond(next(r.id for r in agent.requests.values() if r.round == 2 and r.kind == "take"), 0)
    assert agent.round == 3
    give3 = next(r for r in agent.requests.values() if r.kind == "give" and r.round == 3)
    assert give3.status == "pending", "10 is more than the 8 the holder still agreed to: ask again"
    moved = sum(c["qty"] for c in agent.committed if c["lot_id"] == "L1")
    assert moved == 1


def test_replan_caps_a_lot_at_the_holders_yes():
    """Like the service's plan_input: once the holder said yes this cycle, the planner gets at most the units of
    that yes still unused for the lot, and a used-up yes takes the lot out of the plan."""
    import agent.agent as agent_mod

    twin, agent = fresh()
    seen: list[list[dict]] = []
    real = agent_mod.plan

    def spy(twin, excluded=None, caps=None, lots=None):
        seen.append(lots)
        return real(twin, excluded=excluded, caps=caps, lots=lots)

    agent_mod.plan = spy
    try:
        reqs = agent.run_cycle()
        gives = {r.lot_id: r for r in reqs if r.kind == "give"}
        first_take = {}
        for r in reqs:
            if r.kind == "take":
                first_take.setdefault(r.lot_id, r.id)
        for r in reqs:
            if r.kind == "give":
                agent.respond(r.id, max(2, r.qty // 2))  # a partial yes: less than the lot holds
            else:
                agent.respond(r.id, 1 if first_take[r.lot_id] == r.id else 0)
    finally:
        agent_mod.plan = real
    assert len(seen) >= 2
    for lot in seen[1]:
        if lot["lot_id"] in gives:
            moved = sum(c["qty"] for c in agent.committed if c["lot_id"] == lot["lot_id"] and c["round"] == 1)
            assert 0 < lot["unsold"] <= gives[lot["lot_id"]].accepted_qty - moved


def test_a_lot_never_moves_more_than_its_holder_agreed():
    import random

    for seed in range(8):
        twin, agent = fresh()
        rng = random.Random(seed)
        agent.run_cycle()
        agent.auto_answer(lambda r: rng.choice([max(1, r.qty // 2), r.qty]) if r.kind == "give"
                          else rng.choice([0, 1, r.qty // 2, r.qty]))
        for lot_id in {c["lot_id"] for c in agent.committed}:
            said = sum(r.accepted_qty for r in agent.requests.values()
                       if r.kind == "give" and r.lot_id == lot_id and not getattr(r, "carried", False))
            assert sum(c["qty"] for c in agent.committed if c["lot_id"] == lot_id) <= said


def test_a_new_cycle_asks_the_holder_afresh():
    """The prototype re-runs the same agent: an earlier cycle's yes neither carries over nor blocks the lot."""
    twin, agent = fresh()
    reqs = agent.run_cycle()
    for r in reqs:
        agent.respond(r.id, 1 if r.kind == "take" else r.qty)
    lots = {r.lot_id for r in reqs if r.kind == "give"}
    agent.run_cycle()
    gives = [r for r in agent.requests.values() if r.round == agent.round and r.kind == "give" and r.lot_id in lots]
    assert gives, "the second cycle should plan some of the first cycle's lots again"
    assert all(r.status == "pending" and not r.carried for r in gives)
