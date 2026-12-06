# c3 plan decision (2026-12-06)

Reviews: `2026-12-06-c3-plan-codex.md` (Codex). Gemini (`agy`) produced no output: headless mode auto-denied a
tool permission (`2026-12-06-c3-plan-gemini.md`), as in p29 and p30. Codex's review was detailed, and a separate
reviewer read the code before the plan was written, so no third reviewer was started for the plan. The PR review gets
a fresh reviewer subagent if `agy` fails again.

## Taken

| Codex point | What changes |
|---|---|
| P0-1: the old-day leg (the paired drop) stays actionable; a late report can stage the move again | Every stop on the failed day whose items include a staged or decided move gets `change` (state, new day, who is waiting). That covers both legs, the failed one and its pair. A report skips a move already staged or already on another day (`m.run_on != plan day`). The old day's plan is **not** rebuilt, so completed stops keep their status. Task 26's confirm must refuse a move whose `run_on` is not the plan day or whose `pending_run_on` is set. This goes in ADR-030 and the PR. |
| P0-2: both yeses must bind to one attempt | Both questions share a `change` id in their params (plus `stop_id`, `from_on`, `van_on`). Settling reads only that pair. A No closes the attempt, and any later attempt is new, with a new id and two new questions. The answer and sweep paths both run under the route lock (`route_write`), so two yeses, or a yes and an expiry, never race. |
| P0-3: the shop app renders `reschedule` as a take offer at ₹0 | **Gate on the server until the app has a Yes/No card** (A track). `GET /shops/{id}/requests` gains an additive `kind` filter. The default stays give and take, as today, so the current app never sees the new kind; `kind=all` or `kind=reschedule` opts in. The push dispatcher skips `request.created` for the new kind. The questions exist, are answerable through `POST /requests/{id}/answer` and `GET /requests/{id}`, and are reachable from the dashboard's Simulated demo answers and the Simulated WhatsApp fallback. A `HUMAN:`/A-track item: the shop app's Yes/No card, then flip the gate. |
| P1-6: a late report could propose a day in the past | The new day is `next_visit(visit_days, max(plan day, route today))`. |
| P1-7: timeout vs refusal; Simulated provenance | `expired` and `declined` are separate states. Each answer in `changes[].answers` carries `simulated`. |
| P1-8: `lot_version` required; the Book's stage counts | `lot_version` is set from the lot. The web filters `reschedule` out of every cycle-request consumer (Book, approvals, simulate sheet). |

## Not taken now (named in the PR and ADR-030)
- **P1-4: stock already on the van** (a drop fails after a confirmed pick-up). No pick-up confirmation exists on main
  until task 26. The `approved` filter is unchanged, and task 26 owns the custody and return case.
- **P1-5: an office action after a No** (ask again, or cancel and release). The task says one decline keeps the old
  date and says so. The dashboard says "the office decides". A follow-up adds the office action.
- **P1-7: a driver event for each transition.** No new event type: the Android `EventType` enum is strict, and an
  unknown value would break the delivery stream. The driver gets `route.updated` when both owners say yes, and the
  stop's `change` on `GET /routes/{id}/plan`. Task 26 refetches the plan after its own report.
- Rebuilding the old day on approval (to drop the moved legs) would reset every other stop's status, a known
  `rebuild_route_plans` limit that task 26 must handle anyway. The `change` annotation is used instead.
