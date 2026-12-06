# c4 plan decision

Reviewers: Codex (`docs/reviews/2026-12-06-c4-plan-codex.md`). Gemini (`agy -p`) returned an empty answer again (the
headless permission problem noted in c3), so Codex is the only outside review of the plan. The plan is small and
Codex's answer was specific, so no extra reviewer subagent was started for it; the PR gets one.

## Taken
- **Codex 1 (rebuilds can lose or reopen failed legs).** Right: the plan's carry-over looked only at the last version
  and at whole stops. A move left on its old day after a No, after another move's rebuild dropped it, would come
  back as a pending stop. Changed to **per leg**: `rebuild_route_plans` reads every non-pending stop of every earlier
  version of that day and remembers the state per (move, action). In the new version, legs with a remembered state
  form their own stop with that state (`retry` and its reason); the rest of that shop's legs form a pending stop. So a
  new move at a failed shop does not reopen the failed leg either. REST and `route.updated` both carry the stop's
  state. Tests: both answer orders across two moves, a No after another move's rebuild.
- **Codex 2 (one accepted row could move the date).** `ask_reschedule` always writes two rows, so this cannot happen
  today, but the guard is cheap: the date moves only when the pair is exactly the giver's and the receiver's
  question, both accepted, and the move is still on the day the question was about.
- **Codex 3 (the giver's lot id reaches the receiver).** Taken for `move.*` events: the receiver no longer gets
  `lot_id`. Events written before c4 have no `by_shop`; they give a shop no document ids (fail closed). Tested.
- **Codex 4 (the second leg's failure leaves /delivery stale).** Taken: a waiting move gets a `move.updated`
  (same version, reason `awaiting_owners`) so the dashboard refetches the plan and the failures. `StopFailOut`
  `pending_move_ids` and `awaiting_owners` now include those waiting moves (the field description says so).
  The audit row lists them as `waiting`, which the page reads.

## Not taken (listed in the PR)
- **Codex 1, part: "keep declined moves with both legs out of dispatch".** ADR-030 says a No keeps the move on its
  old day and the office decides. Changing that is a product decision, not a follow-up.
- **Codex 3, part: the take offer itself (`request.*`, `RequestOut.lot_id`) and the clearance bill naming the
  buyer to the giver.** The giver's own clearance bill naming its buyer is a normal bill; the take offer's `lot_id`
  is read by the shop app's request model, so it needs the A track. Listed for a later cleanup.
- **Codex 5 (an emptied old plan hides the next van on /delivery).** Before c3 every failure rebuilt the old day the
  same way, so this is not new. A day picker is a separate change. The c3 Playwright assertion is updated.
