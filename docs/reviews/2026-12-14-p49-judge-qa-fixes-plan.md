# p49 Judge QA fixes: plan

Branch `p49-judge-qa-fixes` from main 48d4f04. Small, safe, tested. The counter and checksum code (`capture/`, checksum) is not touched.

## 1. "Start the demo again" on the Route book
- `web/src/lib/queries.ts`: `useResetDemo()` mutation, `POST /v1/demo/reset` through the generated client with an Idempotency-Key; on success invalidate every query (`qc.invalidateQueries()`), the `demo.reset` live event does the same for other screens.
- `web/src/features/agent/reset-demo.tsx`: outline button "Start the demo again" with the dashed Simulated tag (as `SimulateSheet`), opening a shadcn `Dialog` (already in `components/ui/dialog.tsx`): title, body "Puts the demo route back to its start for everyone using the demo.", Cancel and "Start again". Busy state on the confirm button; error inline (`role="alert"`) inside the dialog; closes on success.
- Shown only when `a.demo` (demo admin on the synthetic distributor) in the Start here row, every state.
- Strings in `en.json` `book.*` and `hi.json` `book.*` (the namespace exists in hi).

## 2. A finished run does not invite a re-run
- `StartHere` done state with approved moves: sentence stays "Approved. The van route and the drafts are ready."; actions are See the van route (primary), See the drafts, Results, and then:
  - demo: "Start the demo again" (item 1); the Run agent button is not shown.
  - not demo: `RunAgent` relabelled "Start a new run" (outline), so it reads as a new run, not a retry.
- No backend memory change (dashboard answers stay unremembered across runs, by design).

## 3. Re-plan asks a receiver that already said yes only for "N more"
Finding: the accepted take is already carried. An approved move becomes a virtual incoming lot at the receiver (`load_route_twin`), so round 2's plan for New Hira is already *additional* units (the "5" is 5 more on top of the agreed 3; the planner sees the 3 on their way). What is wrong is the wording: the question and the log read like a fresh "take 5".
- `backend/agent/rules.py` `ask_text(..., already: int = 0)`: for a take with `already > 0` the text says "{qty} more × {label} (already agreed: {already}), ..." and params carry `already_agreed`; `already_agreed` joins `TAKE_PARAMS` (the receiver's own number, no privacy change).
- `backend/app/agent/service.py` `run_round`: before asking takes, sum this cycle's live moves (`approved`/`picked_up`/`delivered`) per (to_shop, item). For a take whose shop already has some: pass `already`, and write a `memory` trace line "{shop} already agreed to take {already} × {label}; asking about {qty} more." (with `shop_id`, `item_id`; no `lot_id`, so the "not asked again" counter for holders is unchanged).
- Web Approvals (`lib/agent.ts` `approvalRows` + `approvals-page.tsx`): row carries `alreadyAgreed`; take text "Take {qty} more × {item}" and a sub-line "{n} already agreed, not asked again".
- Tests: `test_agent_rules.py` (text and params for `already`), Postgres `test_demo_story.py` One-shop-says-No path: Manjunatha says 0, round 2 asks New Hira "more", the trace has "already agreed to take 3", params `already_agreed == 3`; `lib/agent.test.ts` for `alreadyAgreed`.
- Size estimate: about 60 lines backend + 30 web. No planner model change.

## 4. "You sell about 0 a week"
- `rules.py`: `rate_words(weekly)`: "about N a week" when it rounds to 1 or more; "about 1 every N weeks" below that; "no sales here lately" at 0. Both take texts use it.
- `weekly_sales` param: omitted when it rounds to 0, so the Android offer hides its "You sell about %d a week" line instead of showing 0 (Android code not touched). Web uses only the trace text.
- Tests in `test_agent_rules.py`.

## 5. Plurals in the Agent log
`service.py` already has `plural(n, word)`. Use it for: "N moves planned" (374), "N lots in N shops" (493), "N moves approved" (528), "N days left" (501); the prototype `agent/agent.py` lines 76 and 107 too. Test: a pure test of `plural` and a trace assertion in the existing DB story test.

## 6. Results page matches the deck
- `backend/evals/report.py` `dashboard_json`: capture section adds `capture_saved_no_tap_combined` = `auto_saved_correct` (216 of 224) read from `capture_combined.json`, and lists the rules + LLM parser metrics first (the deck quotes those: 216, 0, 46). Rebuild `evals.json` with `python -m evals.report --json-only` (runs nothing, keeps date and commit).
- Web Headline: add the deck's rounded line computed from the same metrics: "₹24.9 lakh to ₹0.94 lakh a year, −96%" (lakh with 1 decimal from 10 lakh up, else 2; percent rounded). Stock-outs −17.1% stays in the list.
- Headings neutral so they always match the label: "Agent backtest on a simulated distributor" and headline "Stock that expired, without and with the agent"; the label (200 shops, 365 days) is the subtitle.
- Tests: `test_evals.py` asserts the new key and its value equals the result file; `insights.test.ts` for the lakh formatter.

## 7. Cheap ones
- Search: `shell.search` "Search shops, routes, pages", `palette.placeholder` "Type a shop, a route or a page" (en + hi).
- `web/src/app/not-found.tsx`: paper look, tokens only, "This page is not in the book." and a link to the Route book (`/agent`).
- Agent log filter row at 390 px: check in the browser; `Segmented` already scrolls sideways, so the fix is whatever parent stops it shrinking (likely `min-w-0`/`max-w-full`).
- `docs/DEMO_SCRIPT.md` 2:48: "In a separate simulation of a 200-shop distributor over a year, it cut expired stock by 96% (synthetic backtest)."

## Gates
Backend ruff + pytest against a throwaway local Postgres (pgserver). Web lint, typecheck, test, build. Playwright screenshots of the Route book (done state with reset, dialog), Approvals, Results, 404, Agent log at 1440 and 390, light and dark, against a local API on the throwaway Postgres. openapi.json unchanged (no API shape change: message_params is a free dict).

## Deploys after merge
Backend redeploy (agent wording, evals.json served by `/v1/evals`), Vercel deploy (web).
