# p39 plan decision

Reviewers: Codex (`2026-12-14-p39-plan-codex.md`). Gemini (`agy`) gave no answer: headless mode refused a tool
permission, as in p36. The coordinator asked for one lean Codex pass, so no second reviewer was added.

Codex confirmed the diagnosis (it reproduced 11 units committed against a yes of 9) and the fix.

| Codex point | Decision |
|---|---|
| 1. Live consent: a yes carried by lot alone across a mode, price or van-day change, and `discrepancy` moves not debited | Not this bug. The live path does not double-count (no answer row on a carried give; the plan is capped at `agreed_left`), and a Postgres regression test now pins it. The mode/van-day and discrepancy cases are follow-ups, listed in the PR and PROGRESS. |
| 2. A `times` unit would break `/v1/evals` (closed Literal) | Taken: no new unit. The page shows the net saved and the fee as two rupee rows. No API change. |
| 3. The prototype (`app/legacy.py`) reuses one agent across "Run agent" clicks, so the cap could leak into the next cycle | Taken: `RouteAgent.cycle_start`; a yes counts within its own cycle only. The backtest builds a fresh agent per route day, so its numbers are unchanged (checked: a 34-shop, 120-day calibrated run gives identical rows before and after). Test added. |
| 4. Tighter regression tests | Partly: the scripted test asserts the round-3 give is a fresh ask and 1 unit moved; the cap test asserts every agreed lot reaches the planner capped at the yes left (both fail on the old code). The Postgres test asserts a carried give exists and approved <= said per lot. |
| 5. Evidence alignment: per-seed baselines, README tables, e2e pins, wording | Taken: baseline rows identical in all three runs; README tables and `web/e2e/p29.spec.ts` updated; the label says the opening stock is left out and the savings are after clearance discounts. Deck and video untouched (W). |
