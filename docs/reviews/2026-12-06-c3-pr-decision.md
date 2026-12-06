# c3 PR decision (2026-12-06)

Reviews:
- `2026-12-06-c3-pr-codex.md` (Codex).
- Gemini (`agy`) produced no output because headless mode auto-denied a tool permission (`2026-12-06-c3-pr-gemini.md`). Per the runner rules, a fresh reviewer subagent reviewed the same diff read-only; its report is summarised below.

## Fixed

| Point | Who | Fix |
|---|---|---|
| The shop's live stream still carried `reschedule` requests, and the app adds them to its inbox as take offers at ₹0 | both (Codex P0-2, reviewer P1-1) | The `SHOP_APP_REQUEST_KINDS` gate (`events.py`) is shared by the shop projection of `request.*`, the push dispatcher and the default inbox. The office still gets everything. Test: `test_projection.py`. |
| "Why?" about a reschedule crashed without a model (missing `explain.why.reschedule.reschedule`), and "When?" promised the new day | Codex P1-8 | `explain.why.reschedule` (en, hi) is now answered for every intent. Test: `test_messaging.py`. |
| The other leg's failure after a No asked the owners again | Codex P1-4 | `fail_stop` skips a move already asked about for this van day, whatever the answer. Test: `test_the_other_leg_failing_after_a_no_does_not_ask_again`. |
| /delivery read "Waiting for owners" for a change decided after the move left both plans | reviewer P1-2 | `/plan` also finds changes through requests asked about this day (`from_on` or `van_on`). The page never guesses a state: with no answers loaded it says "Both owners were asked about the {date} van". Test: `test_a_decided_change_shows_on_the_new_days_plan`. |
| The learnt answer time counted reschedule answers | reviewer P2-5 | `answer_minutes` excludes them. |
| A Simulated second yes crashed the commit (`simulated` passed twice to the trace) | found by the live Playwright run | Fixed, with `test_simulated_yeses_commit_and_say_so`. |

## Not fixed here (follow-ups for the parent)
- **Codex P0-1: a receiver gets the giver's shop id in `move.*` events.** This predates c3: `move.committed` and `move.updated` already went to both shops, and `test_projection.py::test_shop_rules_need_a_matching_shop_id` asserts it. c3 adds more `move.updated` emissions of the same shape. A per-recipient allow-list for `move.*` (and the receiver's view of a clearance PDF) is a cross-cutting privacy change that needs the Android shop app checked too. **Recommend a cleanup task.**
- **Codex P1-3, reviewer P2-3: old-day legs stay on the plan.** A paired drop stays on the failed day's plan, annotated by `StopOut.change`. So does a cancelled move's other stop. Task 26's confirm must refuse moves that are cancelled, staged or on another day (ADR-030).
- **Codex P1-5: no receiver capacity recheck at the new day.** The staging check is the same minimum-days check as before c3.
- **Codex P1-6: no office action after a No, and recovery only when no cycle is open.** The recovery part predates c3; the office action is listed in ADR-030.
- **Codex P1-7, reviewer P2-4: live refresh gaps.** A stop whose moves were all already asked emits no event. No new event type is added because the Android enum is strict.
- **Reviewer P2-5: `GET /agent-cycles/{id}` still lists reschedule requests.** This is truthful for API clients; the web filters them.
- **Reviewer P2-6: reminder lines go to the move's original cycle**, while ask and settle lines go to the open or latest cycle.
