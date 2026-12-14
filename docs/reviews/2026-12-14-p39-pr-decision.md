# p39 PR decision

Codex was out of quota for the diff review (usage limit until 07:29), so a fresh reviewer subagent reviewed
`git diff origin/main...HEAD`. The subagent confirmed the agent logic is right (the planner honours the capped
`unsold`, so `_commit_ready` cannot over-commit) and that every evals.json value matches
`backtest_calibrated.json`. It also confirmed that two new tests fail on the old agent.

| Finding | Decision |
|---|---|
| ₹0.95 lakh still in `deck.html:214`, `video/src/numbers.ts:23`, `video/VOICEOVER.md:93`, `docs/submission/CHECKLIST.md:45` | Not edited: the deck, video and submission text belong to W (task instruction). Listed in the PR as old -> new (₹0.95 lakh -> ₹0.94 lakh). |
| `test_a_new_cycle_asks_the_holder_afresh` checked only the returned (asked) requests | Fixed: it checks every give of the new round, needs at least one, and now fails on the old agent. |
| `test_a_lot_never_moves_more_than_its_holder_agreed` never used a partial yes | Fixed: gives answered with half or all. It is still only an invariant guard (the demo world has no third round), and the PR says so. |
| Minor: the fallback with no calibrated run would put the 40-shop figures under the "distributor's year" headline | Not taken: the committed results always include the calibrated run. |
