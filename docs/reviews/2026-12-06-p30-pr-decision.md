# p30 PR decision

Reviewers:
- **Codex** on the diff (`2026-12-06-p30-pr-codex.md`, 8 points). A first run was cut off when the session dropped; the second finished.
- **Gemini** (agy) was not run again: headless mode denies its tool permission (see the plan decision and HUMAN_NEEDED).
- A fresh **general-purpose subagent** critiqued the screenshots as a design-literate judge (8 points, below), standing in
  for prompt 30's "rank what looks generic" step.

## Codex: taken
1. **The 500-row cap could drop the coming week's moves.** `list_moves` now orders by van day, newest first (no date
   first), then id, so the cap drops old history, never the weekly window. Not done: a server-side weekly aggregate;
   the demo route has under 50 moves, and the order change removes the failure mode.
2. **Exceptions vanished when a plan had no stops left.** The Exceptions panel now shows above both the stop list and
   the "version has no stops" state; its line names the van day the moves went to.
3. **Consent race.** The consent and stop-failure reads take TanStack's abort signal, so a live `consent.changed`
   cancels a read that started before it instead of letting it land stale.
4. **Delivery overstated what the demo proves.** A stop whose move rests on a Simulated yes carries the Simulated tag
   (from `MoveOut.simulated`). The footer no longer promises live confirmations (p26): it says the page shows the
   plan sent to the delivery app and that a failed stop appears as soon as the driver reports it, which the e2e proves.
5. **States.** "No van plan yet" shows only after the plan read resolves; a missing route has its own empty state on
   Delivery and Consent; a failed drafts, moves or failures read shows an error with retry instead of looking like
   "none". The failures read takes up to 500 audit rows before filtering by route.
6. **Labels.** The overview's "numbers come from the synthetic seed" line shows only for a synthetic distributor.
   `lead_days` is now "Planner's lead time", since the van day comes from the route's visit days.
7. **Keyboard and targets.** The chosen filter's focus ring uses `on-primary` (it was invisible on ink). The consent
   table's scroller is a named, focusable region. Draft links keep the 48 px target at every width; the stop number
   column sizes itself.
8. **Share image:** a blank `NEXT_PUBLIC_SITE_URL` now counts as unset.

## Codex: rejected
- **8, explicit absolute image URLs instead of the file convention.** On a preview deployment Next uses the preview
  host for file-based images; a preview link is itself behind Vercel's protection, so its unfurl failing is expected.
  Production uses the production domain. Keeping the file convention keeps one source (`design/brand/web/og.png`).
- **8, alt text and `+91` from messages.** The alt text is share metadata in a `.alt.txt` file beside the image, not
  UI; `+91` is a dialling code, not language. Both stay.

## Design critique: taken
- The overview's refusal is now a dashed carbon slip (the claim it becomes), not a tinted banner with an icon tile.
- The route map fits its pins with room for the pin height and refits on resize until the user moves it (pins were
  clipped at the top, the bottom half empty).
- Delivery: the stop's status sits beside the shop name, not 700 px away; "1 move goes" grammar fixed.
- One content width for Delivery and Settings; no dead gap above "More" in the sidebar.

## Design critique: not taken in p30, and why
- **Fewer Simulated tags per row** (documents, book, day book): AGENTS.md §5 asks every simulated answer to say so where
  it is shown; trimming them is a rule question for Daivik, not polish.
- **Overview with two totals instead of five tiles; book title "Route 4 book"; carton panels with fixed widths; day
  book cards folded; twin column widths and cell styles:** each is a page redesign owned by p28/p29's pages and the
  coming p31 integration pass. Listed for p31/p32.
- **Ruled lines behind sidebar labels:** the board draws the sidebar on the same ruled paper; kept.
