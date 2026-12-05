# p30 plan decision

Reviewers:
- **Codex** answered (`2026-12-06-p30-plan-codex.md`, 6 points, "request changes").
- **Gemini** (agy) produced nothing again: headless mode auto-denied a tool permission (`2026-12-06-p30-plan-gemini.md`).
- So a fresh **general-purpose subagent** reviewed it as the fallback (8 points; its answer is summarised below, since it
  replied in the session rather than to a file).

Order note: two commits landed before the reviews came back: the docs leftovers (41fbf93, text only) and the additive
`MoveOut.simulated` (9fc565f). Both reviews read them; the second changed after review (below).

## Taken
1. **The weekly figure is renamed and its window stated** (Codex 1, fallback 1, the parent's "never invent numbers").
   It measures what receiving shops pay on moves owners agreed to, not "expiry avoided": a clearance move is priced at
   the clearance share, so "at our price" was wrong too. New label "Agreed to move, next 7 days", with the van dates
   in words and the line "What receiving shops pay; clearance at the clearance price". The rupees that rest on
   Simulated yeses are shown as their own subtotal with the Simulated tag, and the "both owners said yes" sub-line
   gets a Simulated variant. The overview keeps the Synthetic tag. It stays on the overview only (Codex 3, fallback 3:
   a 7-day figure can span van days and would not match one plan's stops). The e2e check compares it with a sum over
   `/moves`, not the book's per-cycle total (fallback 1). The 500-row cap on `/moves` is noted, not changed: the demo
   route has under 50 moves.
2. **One Simulated flag on every endpoint** (Codex 2). `get_cycle` and `list_moves` now share `moves_out()`; the
   mixed-answer test checks both endpoints agree.
3. **Delivery says what the data can support** (Codex 3, fallback 3, advisor). Nothing on main sets a stop to done
   (that is p26 on the Android track), so there is no "{done} of {n}" line. The page shows "Next van: Tue 8 Dec ·
   plan v4", the driver as "assigned" (and no name for the accountant, who cannot read users), stops in order with
   Pick up / Drop, items, a status word per stop (Waiting, Retry, Skipped, With the owner, Done), exceptions in ink
   with an icon (shop closed, owner away, other), and "Related drafts" by move. One line says stops are confirmed from
   the delivery app. States: loading, error, no plan (404), and a plan with no stops. No confirm endpoint is added.
4. **Settings policy is read-only in p30** (Codex 4, advisor 3). PATCH replaces the whole policy, the shared demo
   database is live, and nothing re-runs the agent on save. Showing the six values with their meaning is honest and
   safe; editing waits for a tested full-object save. `clearance_discount` is shown as "60% of our price".
5. **Role-aware Settings** (Codex 5, advisor 2). The accountant sees Policy and Simulated; consent and people need
   admin endpoints, so those views are hidden for them, not shown as errors. Consent refreshes on `consent.changed`;
   a failed read shows an error, never "Not given". The gear menu's Settings link shows only when signed in.
6. **Sign-in stays in ink** (Codex 6, fallback 6): the red hand is the agent's voice only.
7. **Live refresh** (Codex 3, fallback 5): `route.updated`, `delivery.updated`, `stop.confirmed` and `move.updated`
   also refresh the route plan and documents.
8. **Share image** (fallback 7): `metadataBase` uses `NEXT_PUBLIC_SITE_URL`, else `VERCEL_PROJECT_PRODUCTION_URL`
   (preview URLs can refuse scrapers), else Next's default.
9. **Contrast** (fallback 6, advisor 7): munim red is 4.2:1 on paper and 3.2:1 on kraft; haldi 2.2:1. Any small
   munim or haldi text on paper or kraft becomes ink (or ≥19 px bold for munim). Checked by computing, not by eye.
10. **Scope** (Codex 6, fallback 8): Lighthouse is cut first if time runs short; before/after captures and the
    1440/1280/390 light and dark shots stay.

## Rejected or changed
- **Fallback 4, "Settings keeps Policy only; Simulated in a sheet":** I keep one segmented switch with Policy as the
  default view and the others behind it, so only one job shows at a time. Prompt 29 named all four, and a judge
  looking for consent records should find them in Settings.
- **Fallback 2, "the search button is already not a pill":** it read my uncommitted edit; on main it is
  `rounded-full`. Its point about parent `flex-wrap` rows is checked during the 390 px pass.
- **Fallback 4, "Reset to defaults":** not needed while the policy is read-only.
