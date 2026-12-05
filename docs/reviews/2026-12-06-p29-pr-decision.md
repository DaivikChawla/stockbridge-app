# p29 PR decision

Reviewers:
- **Codex** (`2026-12-06-p29-pr-codex.md`): 12 points.
- **Gemini** (agy): no output again. Headless mode auto-denied a tool permission (`2026-12-06-p29-pr-gemini.md`).
- **Fallback: a fresh general-purpose subagent** reviewed the same diff (9 points, summarised below).

## Both raised, fixed
- **Desktop document picker opened an invisible modal sheet.** The sheet now opens only below `lg` (a `matchMedia` hook). The slip carries `key={id}`, so an error or busy state never leaks to another draft. The e2e now clicks a second row at 1440 and asserts that no dialog opens.
- **What-if credited moves it shouldn't.**
  - Units already approved now count only when the van can still pick them up (the shop is open) and they arrive with the policy's selling days left (`dte - lead_days >= min_sell_days`).
  - A receiver that would not sell everything now has its own figure reduced as well as `moved`.
  - The page shows already-approved units as `moved - sum(receivers)`.
  - Tests cover each case.
- **Hand-typed scope in the evals headline (40 shops, 90 days).** It now quotes the backtest section's own label from `evals.json`. An unknown N is omitted, never shown as 0. A metric whose source differs from its section's shows its own tag.
- **The documents list mixed routes and showed raw ids.** It now shows the selected route's shops only, like every other page. There is a no-route state. "Every draft is checked" appears only after the list loads.

## One raised, fixed
- Codex 4: the e2e gate is now `E2E_THROWAWAY_DB === "1"`, not any value. The API is still started only through the wrapper that refuses any non-local `DATABASE_URL`.
- Codex 5, in part: the Tally download returns 409 `reversal_needed` once the move behind an exported draft is cancelled.
- Codex 6: CSV injection. Text cells that start with `= + - @` are prefixed with `'`. Test: `tests/test_tally.py`.
- Codex 7: the what-if solve runs in `asyncio.to_thread`, so CP-SAT never blocks the event loop.
- Codex 8: the what-if refreshes on sale, stock, consent and move events. Changing route resets the scenario, since the page is keyed by route.
- Codex 12, in part: the day label wraps on phones (no fixed minimum width below `sm`).
- Subagent 6, in part: eval numbers are formatted in the UI locale.
- Subagent 9: list dates use the IST day, as the PDF and the CSV do.

## Rejected, with reasons
- **Codex 2 (provenance by current role, carried yeses):**
  - The only non-owner who can answer is the demo admin, whose role does not change.
  - A move whose holder yes was Simulated *is* Simulated, even when the receiver answered for real. That is the intended label.
  - The flag is read in the request's own session, and a demo reset deletes documents and audit rows together.
  - ADR-025 names the column migration as the path if this ever changes.
- **Codex 3, second half (rewrite the FEFO forecast):** the what-if uses the same twin arithmetic the agent plans with, on purpose, and is labelled Indicative. A new forecast model is out of scope.
- **Codex 5, the rest (freeze export fields at approval):** that needs a column. Follow-up.
- **Codex 9 (pagination beyond 500 drafts):** the demo route holds about 10. Follow-up if real volumes arrive.
- **Codex 11 (weekly route impact):** the route book already shows this cycle's figures. A sourced weekly comparison is a follow-up, together with the deferred delivery view and settings.
- **Codex 12, the rest (sheet close button size and label):** it is the shared shadcn sheet from p27. Left for p30 polish.
- **Subagent 6, the rest (translate eval labels):** the labels are the eval's own definitions and are shown verbatim so they never drift from `evals.json`. Hindi is optional (ADR-020).

## Parent review round (6 Dec)
A fresh review of PR #64 by the autopilot parent found one blocking issue and four small ones. All were taken.

- **Blocking: Simulated approvals counted as savings with no label (AGENTS.md §5).** `what_if` credited `min(reserved, unsold)` from existing approvals, and nothing said those approvals were Simulated. In the demo run, the whole "Kept from expiry ₹4,746" rested on Simulated yeses.
  - **Engine:** `LotOutcome` gains `approved` (the credit for already-approved units) and `simulated_approved`. Simulated units are counted first, so where a lot holds both real and Simulated reservations the label never undercounts.
  - **Endpoint:** it sums `approved_qty` of the `approved` moves on each lot whose `move.approved` audit row is Simulated (`simulated_moves`, ADR-025). Only `approved` moves hold a reservation; no code moves one to `picked_up` yet.
  - **API (additive):** `WhatIfLot.approved_qty` and `simulated_approved_qty`.
  - **Web:** the ledger line reads "N approved to move on a Simulated yes", with a Simulated tag. The "Kept from expiry" total carries a tag and one line giving the rupee amount that rests on Simulated yeses.
  - **Tests:** pure (`approved + receivers == moved`, `simulated <= approved`, the mixed case, a late van), DB (all Simulated vs all owners), vitest and e2e.
- **Exported, then cancelled.**
  - `DocumentOut.reversal_needed` is additive: exported, and the move is cancelled.
  - A new `reversal` stage: a red Reversal stamp, a note to post a reversal in Tally, and no Download.
  - `fetchFile` now keeps the API's error code, so a stale list that hits the 409 shows the same note, not "try again".
  - `move.updated` and `move.committed` now refresh the documents, because cancelling a move after export changes no document row.
- **What-if with no route:** an empty state, as on Documents, instead of an endless skeleton.
- **ADR-025** cites `2026-12-06-p29-pr-decision.md`.
- **The red hand on the slip** keeps the component's 24 px minimum (the override is removed).
- **Left as is, on purpose:** the private-repo link in `web/src/lib/insights.ts` (`REPO_URL`). Prompt 33 decides publishing. This is noted in the PR body.
- **Screenshot note:** for `documents-reversal-1440-light.png`, I cancelled the move with a direct update on the local throwaway DB, since no endpoint cancels an approved move by hand. That is why its paired credit note still reads "Waiting"; a real cancel voids drafts through `cancel_move`.
