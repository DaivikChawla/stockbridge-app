# Task 26 PR review: what I took and why (2026-12-07)

Reviews: `2026-12-07-p26-pr-codex.md` (Codex, read the repo), `2026-12-07-p26-pr-gemini.md` (Gemini, diff on stdin). One round. Every P0 that held up is fixed; the rest are below.

## Fixed

| From | Finding | What changed |
|---|---|---|
| Codex P0 | The owner's tap could approve a recount they never saw | The shop app sends the code its screen showed with the tap; a different current count is 409 `count_changed`, and the screen reloads with "The driver counted again". Test: `test_counting_again_replaces_the_count_and_its_code`. |
| Codex P0 | A late pick-up confirm while the move's drop failed and its new day is with the owners | `confirm` refuses with 409 `move_rescheduling` when a move has `pending_run_on` or left the day. Nothing moves until c3 settles. Test: `test_a_pick_up_count_waits_while_its_drop_is_being_rescheduled`. |
| Codex P0 | The wrong-code limit was checked before the route lock and keyed by stop id | Checked and recorded inside the route-locked write, keyed by the door (route, shop, action), so re-plans and recounts keep the count. |
| Gemini P0 | A count saved in the outbox showed the code field, and leaving the screen allowed a second count | New `Queued` phase: "Count saved on this phone", no code field, no second count, no Problem button, while the stop has a pending outbox row (`RouteUi.queuedStops`). Test: `HandOverTest`. |
| Gemini P0 | A re-plan that lowers a number left a typed count above it (422), and a changed leg kept the batch tick | Counts are clamped to the current number; the batch tick is cleared when the stop's moves change (`onLeg`). Test: `HandOverTest`. |
| Gemini P1 / Codex P1 | Push cleanup could delete a fresh registration; a token refresh could register a signed-out login | Cleanup runs in order (not cancelled by the next login) before the new registration; `register` checks the login is still current under the lock. |
| Gemini P1 | After an action the old phase showed for a moment with its button on | The repository refreshes the day before returning the answer. |
| Gemini P1 | The shop's old answer stamp stayed above a new count | It is cleared when the list brings a count not seen before. |
| Gemini P1 | Mutating Compose state during composition (stop screen leg) | Moved into a `LaunchedEffect`. |
| Gemini P2 | Day end counted a paper twice when it is on two stops | Counted once per paper, like the day summary. |
| Gemini P2 | A count notification did not reload an open count screen | A count link always opens the screen fresh. |
| Task check | "Count mismatch appears on the dashboard" | `MoveOut` gains `picked_qty` and `delivered_qty` (additive); the delivery view says "Took 11 of 13 × Good Day ₹20 pack: flagged for the office" on a short drop. |

## Round 2 (the parent's Codex check, `2026-12-07-2026-12-07-p26-parent-codex.md`)

| Finding | What changed |
|---|---|
| P0 1: a tap could approve a count the owner never saw (two counts can share 4 digits) | New `handover` table (migration 0009). Every answer carries `submission_id`; under the route lock it must be open, at the stop's shop, action and van day, and its rows must be exactly the stop's current submitted rows. Stale is 409 `count_changed` and both apps reload; missing is 422. Tests: `test_counting_again_replaces_the_count_and_its_code` (the old id is refused even when the codes match), `test_count_waits_for_the_owner_then_stock_moves_at_both_ends` (no id is 422). |
| P0 2: the code had no expiry or lifetime cap, lived in process memory, and was resolved by move and action | The code is made from the submission id and lives 30 minutes (409 `code_expired`). Tries are counted on the `handover` rows: five per door (shop, action) per van day, over every recount; a wrong try is committed before the 422. The answer closes the `handover` with the confirmation. The in-memory limiter is gone. Tests: `test_five_wrong_codes_lock_the_door_for_the_day` (the count is in the DB; a recount buys no tries), `test_the_code_expires_and_is_used_once`, `test_a_count_answers_only_at_its_own_door`. |
| P0 3: an admin could write or replace the driver's count | `POST /stops/{id}/count` needs the driver role and the plan's `driver_user_id`; the admin gets 403. Test: `test_driver_and_strangers_are_held_to_their_part`. |
| P0 4: the giver's stock is debited at pick-up, before the receiver confirms | Not changed, by the parent's ruling: the giver's owner confirms the pick-up count with their own tap, so the goods left that shop with its owner's approval, and the units in the van are tracked on the move (`picked_up`, `picked_qty`) until the receiver's owner confirms the drop. Open for task 24: show in-van units on the dashboard. |

## Not taken (with reasons)

- **Gemini P0, refuse and confirm race.** Both run inside `route_write`, which locks the route row, and both re-read the leg's `submitted` deliveries `FOR UPDATE`. An answered count has no submitted rows, so the second answer is 409 `not_waiting`. No change.
- **Gemini P1, receiver lot insert race.** Drops to one shop are on one route and serialised by the same route lock. No change.
- **Codex P1, an old outbox count replacing a newer one.** On one phone this is now blocked by the `Queued` phase (no second count while one waits). Two phones counting the same stop is outside the demo; open for task 24 with an expected-revision field.
- **Codex P1, a mixed drop (one line picked, the other's pick-up failed).** The server needs every line; the app holds a drop only when all its pick-ups failed. No seeded route has a mixed drop. Open: split ready and held lines in both. Listed in the PR.
- **Codex P1, push and socket scope wider than the plan's driver.** Pre-existing (task 25 and #71 scope routes by assignment, not by plan). Open item for the parent.
- **Codex P2, `in_van` units not shown on the dashboard.** The audit row records them; showing them is a dashboard task. Open.

## Gates after the fixes

See the PR body: backend ruff and pytest, Android spotless, lint, unit tests and assemble, web lint, typecheck, test and build, and the CI `Text()` grep.

## Round 2 re-check (Codex, `2026-12-07-p26-pr-codex-r2.md`)

Codex confirms P0 1 and P0 3 fixed. It calls P0 2 fixed except one point: the code is derived from the JWT secret. Its new P1s are not fixed in this bounded round. They are listed for task 24 in the PR:
- a retried wrong code with the same idempotency key spends another try;
- a live re-plan that merges two waiting counts at one door leaves no `submission_id` on the merged stop, and the driver recounts;
- rotating the secret changes an issued code.

The migration note (a DB stamped 0009 skips the new DDL) does not apply: 0009 is not applied anywhere shared. A local DB is downgraded and upgraded again.
