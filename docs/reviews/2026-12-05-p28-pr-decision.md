# p28 PR review: decision (5 Dec 2026)

Reviewers: Codex (`2026-12-05-p28-pr-codex.md`) and Gemini via agy (`2026-12-05-p28-pr-gemini.md`), on
`git diff main...HEAD` without screenshots, generated files and fixtures. Both ran; neither was out of quota.
After the review, the autopilot parent compared the screens with the design v2 dashboard board; those items are at the end.

## Taken (fixed in 88a63f4 and 9fe44d9)

**Consent: a simulated answer never reads as the owner's** (Codex P1.1, P1.4; Gemini 1)
- The owner's message and audio after a demo answer use new templates `request.answered_simulated` and
  `request.declined_simulated` ("Simulated: the distributor's demo answered … You did not answer.").
- A simulated no or smaller yes shapes only this cycle's re-plan. The re-plan reads the cycle's requests. Nothing goes
  into shop memory for later runs, and the trace says "Not remembered for later runs".
- A give carried into round 2 inherits Simulated from the yes it reused: in the trace line, in `RequestOut.simulated`
  and on the SAID YES stamp.
- The done line no longer says "All owners answered" when answers were simulated; it carries `data.simulated`. The
  book's stage says "Plan complete. Some answers were Simulated." (or "Some owners did not answer in time.").
- Test: `test_simulated_no_is_not_remembered_and_never_reads_as_the_owners`, plus stronger done-line assertions.

**Correctness**
- The move audit counts only live take answers (accepted or partial), so a superseded offer is never credited
  (Codex 3, Gemini 2).
- Simulate endpoint: a row removed by a reset returns 404; an expired offer returns 409 before any write (Codex 5).
- One idempotency key per attempted answer, reused on retry (Codex 6).
- The stage and Run agent read the cycle detail; the answer invalidates cycles, cycle, moves and twin
  (Codex 10, Gemini 7).
- Rounds count distinct owners asked ("Asked 7 owners", not 9 questions) (Gemini 5, Codex 8).
- The holder's stamp is their latest real question, so a withdrawn round-1 give gives way (Gemini 6).
- A finished cycle's zero-fold lot reads "unplaced", not "planning" (Codex 8, Gemini 6).
- Accountant view (no trace): a carried give is detected by having no answer of its own (Gemini 3).
- The lot drawer shows only the latest cycle's moves (Codex 9).
- Retry refetches every failing query, and a names failure shows the error state instead of a skeleton (Codex 10,
  Gemini 8).
- Phone approvals show the WhatsApp Simulated tag and reminders (Codex 11, Gemini 4).
- A day book deep link to a family with no lines keeps its radio, so the group stays reachable by Tab (Codex 12).
- StrikeRewrite animates when a cut lands while the carton is open (Gemini 9).
- The simulate panel shows only for the synthetic demo distributor's admin, matching the endpoint (Codex 7).

## Not taken, and why
- **Persist answer source at write time** (Codex 2). This needs a migration, and runners must not migrate the shared
  Supabase. In the demo, roles do not change. The answer row already names the admin, and the audit row
  `demo.answer_simulated` is written at answer time, so provenance is recoverable. Follow-up for a later prompt.
- **Server-side message keys for trace lines** (Codex 13). Every existing trace line is server-built English (an
  earlier ADR pattern); changing that is a cross-cutting refactor, not p28.
- **Carton perspective and flute spacing as tokens** (Codex 13). These are geometry inside one component, not
  colour, type, shape, spacing or motion tokens; they stay local constants.

## Design board comparison (parent, before the PR)
1. **Ruled paper with the red margin line:** done. `paper-ruled` and `paper-margin` utilities in `globals.css`, from
   the `rule` and `munim` tokens ("one margin rule per page", tokens.json). The rule runs the full page height.
2. **Pack thumbnails:** done for lot rows and the lot header. They use `design/v2/assets/packs/` (approved for the app
   by Daivik on 4 Dec, per SOURCES.md), downscaled to 160 px in `web/public/packs/`. Items without a picture show none.
3. **Four sidebar items:** done. Route book, At-risk lots, Approvals and Day book. Overview and Route twin sit under a
   quiet "More" group at the bottom, and are still in the phone menu and the command palette. The accountant lands on
   the overview, so it stays reachable.
4. **Unfold again, Replay v1 to vN, van and driver line:** Unfold again and Replay are done (both hidden with reduced
   motion). The subtitle names today's driver from the route plan ("Imran Pasha driving"). The van's plate and the
   "carton of 24" pack size are not in the API or the seed, so they are not shown (never invent numbers).
5. **Sidebar background full height:** done. The sidebar is transparent over the ruled page, and the margin rule is
   drawn by the page.

Board differences kept on purpose:
- Board titles such as "Lots on the van" and "Owners asked twice" read "Lots in this run" and "Not asked again"; they
  match what the data says.
- The board's "Claims" and "Week" pages are not part of prompt 28 (claims are prompt 29).

## Parent's fresh review of #59 (fixed in the follow-up commit)
1. **Simulation labelling:** the route book's "Approved to move" sub-line and "Not asked again" now have Simulated
   variants and a Simulated tag whenever any answer in the run came from the demo panel
   (`book.approvedSubSimulated`, `book.carriedSubSimulated`, English and Hindi).
2. **Contrast on kraft:** the carton's fold stamps use the md stamp (20 px, weight 800). That is large text, so 3:1
   applies. Measured on kraft #E6D3B3:
   - success 3.63:1, error 4.03:1;
   - on-surface 10.8:1, on-surface-variant 4.68:1.

   The carton is wrapped in `.light`, so the values are the same in the dark theme.
3. **Non-blocking items:**
   - `v{round}` is now the messages key `book.version`;
   - issue #60 tracks the Simulated marker on documents drafted from simulated approvals (prompt 29).
