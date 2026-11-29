# p27 plan review: decision (2026-11-30)

Plan: `2026-11-30-p27-plan.md`.

## Second opinions
- **Codex: not available.** `codex exec` returns "You've hit your usage limit … try again at Dec 27th". No review produced.
- **Gemini (Antigravity `agy -p`): not available.** It produced no output twice; the second run said a tool needed the "command" permission that headless mode can't prompt for (the same failure noted in p09/p17). Fix: an allow-rule in agy's settings.
- In their place: my own check of the plan against the backend while building (below), and a fresh reviewer subagent on the finished diff (`2026-11-30-p27-pr-decision.md`).

## What the check against the code changed in the plan
| Plan assumption | What the code says | Change |
|---|---|---|
| Rates can be computed in the browser from `/v1/sales` | The distributor can't read bill lines (`reads_bill_lines`, ARCHITECTURE §8.1): `/v1/sales` 404s for the admin | New read-only `GET /v1/routes/{id}/twin` built from `twin.store.load_twin` (ADR-019). Admin: rates and item totals per day; accountant: stock only |
| "Today" is the wall clock | The route's day is pinned in demo mode (`twin_today` 27 Nov) | Endpoint returns `today`; sales after it count as today's bar |
| Running out = cover under 3 days | That flags 9 cells, mostly items selling once a fortnight | Also needs at least one sale expected before the next van (rate × lead days ≥ 1): 3 cells, matching the design's story |
| One cycle can always be started | One open cycle per route (partial unique index); `waiting_answers` blocks a new run | Run agent shows "Waiting for owners' answers" and is disabled |
| OTP can be requested per test | 5 code requests per phone per 10 min | Only the first e2e test uses the form; the rest verify directly |
| Next 16 renders pages on the server | Signed-in pages are client-only (token in the browser); instant-navigation validation drops them | `export const instant = false` on those pages, with the reason |
| MapLibre works as imported | Its worker URL comes from `import.meta.url`, which bundling breaks | Worker copied to `public/vendor` before dev/build; `setWorkerUrl` |
