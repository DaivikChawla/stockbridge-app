# p39 plan: a holder's yes counted once, re-run the calibrated backtest, show it on /evals

Branch `p39-agent-yes-evals`. Three linked fixes.

## 1. The in-memory agent counts a holder's yes twice (Codex review 4 of #92)

**Where.** `backend/agent/agent.py`, `RouteAgent._consent_left` and `_plan_round`.

**The bug.** `_consent_left(lot)` sums `accepted_qty` of every earlier-round give request for the lot. When a
re-plan finds enough consent left, `_plan_round` creates a give request that is *auto-accepted* from memory
(`status="accepted"`, `accepted_qty=total`) without asking. That carried request is then summed again in the
next round. Example (demo twin, reproduced): round 1 holder says yes to 9, 1 moves; round 2 carries 4 (auto);
at round 3 `_consent_left` = 9 + 4 - 1 = 12, but the holder only agreed to 9 and 1 moved, so 8 is left. A
round-3 plan of up to 12 units is committed without a fresh yes.

A second, smaller hole: the in-memory planner is not capped by the consent left (the service is, in
`plan_input`), so a re-plan can ask the holder again for more; a second explicit yes is then also summed with
the first.

**Fix (mirror the live service, which the backtest is meant to re-implement):**
- `Request` gets `carried: bool = False`; the auto-accepted give sets it. `_consent_left` sums only explicit
  answers (`not carried`), minus everything committed from the lot this cycle.
- `_plan_round`: a lot whose holder already said yes this cycle goes to the planner with
  `unsold = min(unsold, consent_left)`, and is skipped when nothing is left (exactly `plan_input` in
  `app/agent/service.py`). So a lot with a yes is never re-asked in the same cycle; any re-plan is carried.

**Tests first** (`backend/tests/test_agent.py`, pure, no DB):
- `test_carried_yes_is_not_counted_twice`: a scripted planner (monkeypatched `agent.agent.plan`) runs three
  rounds on one lot raised to 20 units: round 1 holder yes 9, receiver takes 1; round 2 plans 4 (carried),
  receiver says no; round 3 plans 10. Before the fix the round-3 give is auto-accepted and 10 more move (11
  in total against a yes of 9); after it, the round-3 give is pending (a fresh ask) and committed units from
  the lot never exceed the holder's explicit yes.
- `test_replan_caps_a_lot_at_the_holders_yes`: with the real planner, the `lots` passed on round 2 cap each
  agreed lot's `unsold` at the consent left, and drop lots with none left.
- Invariant check over the demo cycle with mixed answers: per lot, committed <= explicit yes.

**Live path check** (`app/agent/service.py`). `plan_input` builds `agreed` from `Answer` rows only; the carried
give in `run_round` is written with `status="accepted"` but no `Answer` row, so it is never summed; and the
lot's `unsold` is capped at `agreed_left`, so the same cycle never asks the holder again. `close_round_if_final`
only decides replan vs finish from statuses and does not count consent. Answering a carried request is refused
(`api/agent.py` checks `status != "pending"`). So the live path does not have the bug. I will add a Postgres
regression test in `tests/test_agent_cycle.py` (holder yes, receiver partial, re-plan carries, receiver no,
re-plan: total approved from the lot <= the holder's yes, and the carried give has no Answer). It runs when
`TEST_DATABASE_URL` is set (CI runs it); locally I will try an embedded throwaway Postgres (pgserver). If the
test shows a real bug, fix it there too.

## 2. Re-run the backtests

Exactly as `backend/evals/README.md` documents:
```
uv run python -m evals.backtest --world calibrated --shops 200 --days 365 --seeds 6 --jobs 8
uv run python -m evals.backtest --world conservative --shops 200 --days 365 --seeds 3 --jobs 8
uv run python -m evals.backtest            # legacy 40 x 90 x 5: also uses the agent, so it moves too
uv run python -m evals.report --only backtest
```
"With and without opening stock" are both in the calibrated run's summary (`*_ex_opening`). The calibration
log is no-agent only, so it does not change and is not re-run. The legacy baseline (pinned by a test) does not
change; only its Stockbridge side can.

Output: `results/backtest_calibrated.json`, `backtest_conservative.json`, `backtest.json`, `REPORT.md`,
`evals.json`. Old vs new table in the PR for: -96% (ex-opening cut), ₹24.9 lakh -> ₹0.95 lakh, -17% stock-outs,
6.18x fee, ₹22 lakh saved, plus -93.9%, ₹28.8 lakh, 8.01x, requests and moves per shop-week. Deck and video are
not touched.

## 3. /evals shows the calibrated distributor result

The page reads `GET /evals`, which serves `backend/evals/results/evals.json` as `evals.report` wrote it
(`dashboard_json`). Today its only backtest section is the 40-shop route.

- `report.dashboard_json`: add a section `backtest_distributor` built from `backtest_calibrated.json`,
  placed before the speech and capture sections, label "synthetic distributor: 200 shops on 6 routes, a year,
  6 seeds", source `synthetic`. Metrics (per distributor per year, mean of the seeds):
  expired no agent (₹), expired with Stockbridge (₹), change in expired stock (%), the same without the
  made-up opening stock (the every-year figure), net saved (₹), net saved per fee (x), change in stock-out
  days (%), owner requests per shop per week, moves per shop per week. `rebuild_json` loads it too.
- Drop the 40-shop section from evals.json (it stays in REPORT.md and backtest.json). Two backtests on one
  page would confuse a judge, and the memory note asks for an uncluttered page.
- `evals-page.tsx`: the headline bars use the distributor keys (`dist_expired_value_baseline`, ...), the
  headline title says "a distributor's year" in plain words, and the note under it says it is a simulation.
  No new component; the same Panel, Tag ("Synthetic, N = 6"), ledger bars and tokens.
- New units: `x` (times the fee). Add `unit_times` formatting in `lib/insights.ts` if needed, with en and hi
  strings in `messages/en.json` and `hi.json`.
- Tests: `insights.test.ts` reads the committed evals.json; update its expected values to the new keys.
  `test_evals.py`: the report test passes a calibrated result and checks the new section is labelled
  synthetic.
- Playwright screenshots of /evals at 1440 and 390, light and dark, into `docs/screens/p39/`, if a local API
  can run (it needs a DB for auth; if not, run the web against a stub or say so).

## Gates
- `cd backend && uv run ruff check . && uv run pytest -q`
- `cd web && pnpm lint && pnpm typecheck && pnpm test && pnpm build`
- Codex review of the diff, decision file, PROGRESS entry, PR (no merge, no deploy).

## Risks
- The capped planner may move a little less (moves the holder never agreed to were counted before). That is
  the point: the old numbers slightly overstated moves.
- The run is about 75 minutes on 8 processes plus the conservative world; it starts once the fix is final.
