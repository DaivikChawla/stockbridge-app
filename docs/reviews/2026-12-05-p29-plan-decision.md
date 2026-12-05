# p29 plan decision

Reviewers:
- **Codex** answered (`2026-12-05-p29-plan-codex.md`, 12 points).
- **Gemini** (agy) produced nothing: headless mode auto-denied a tool permission (`2026-12-05-p29-plan-gemini.md`).
- The fallback **general-purpose subagent** reviewer stopped on the session's usage limit before answering.

So this plan was approved on Codex's review plus my own check against the code.

## Taken
1. **#60 provenance (Codex 1, 2).** Kept the audit-row source, since it is written at write time in the same transaction as the drafts and is never updated. A demo reset deletes the audit rows and the documents together (`seed/load.py clear_demo`), so a missing row never sits next to a surviving draft. Two fixes from the review:
   - `simulated` is now computed before `draft()`, so the first `document.drafted` event carries it;
   - the accountant's event projection now passes `simulated`; void and export events carry it too.

   The tests cover a mixed answer (the holder Simulated, the receiver real), a void, and export plus download.
2. **What-if baseline (Codex 3, 4).** "With" now runs on the agent's own twin (`load_route_twin`, which includes in-transit stock as virtual lots) and the agent's remembered noes and caps.
   - "Without" drops the virtual lots and counts the full shelf.
   - Each lot's commitment is counted once (reserved units capped by `without`).
   - Moved stock reaches the receiver after the lead days.
   - A closed shop can't give, take or sell.
   - Values use the catalogue's `unit_cost_paise`, not the twin's whole rupees.
   - The twin's FEFO model is the agent's own. The page labels the result **Indicative** rather than claiming a better forecast.
3. **Claims (Codex 5).** The page says "would draft a brand claim", and those units still count as expiring. "Kept from expiry" is the moved units only.
4. **What-if is admin-only (Codex 6).** It returns 422 for a closed shop that isn't on the route. The nav item is hidden from the accountant.
5. **Tally CSV (Codex 9).**
   - It shares `is_gst_doc` with the PDF.
   - The markers are regular columns, `export` = "Simulated Tally export" and `simulated_approval`, not comment lines.
6. **Evals p95 (Codex 10).** Added `capture_llm_latency_p95` through `dashboard_json`. `evals.json` was rebuilt from the saved results with a new `--json-only` flag, which runs nothing. The diff is that single metric (2538.8 ms, already in `capture_llm.json`). The UI binds to metric keys and shows each label, source and N verbatim.
7. **States (Codex 11).**
   - Documents: draft, revised, void, exported; approving, 409, PDF error, download error.
   - What-if: first load, stale scenario (the previous result is kept and marked as updating), no lots, error.
8. **Scope (Codex 12).** The delivery view and settings are deferred and named in the PR as follow-ups.

## Rejected or changed
- **Codex 8, "This route" impact figures:** the section is dropped from the evals page. The route book already shows the cycle's totals, and the evals page stays one job.
- **Codex 7, Playwright DB isolation:** the spec cannot prove which database the API uses. The API is started only through a wrapper that refuses any `DATABASE_URL` other than `localhost:55432`. The spec keeps the `E2E_THROWAWAY_DB=1` gate.
- **Codex 1, a new `document.simulated` column with backfill:** not now. It needs a Supabase migration on a database Parv's track shares, and the audit row already holds the same fact. Recorded in ADR-024.
