# p08 plan: second-opinion decision

Plan: `2026-11-27-p08-plan.md`. Approval waived by Parv.

**Reviewers:** Codex ✗ (empty answer; out of usage, as in p06, p07 and p16). agy ✗ (empty answer, as in p06 and p07). The empty review files were removed. The plan was checked by hand against `playbook/prompts/08_shop_screens.md`, AGENTS.md §5 and §6 and PRD journeys a to j instead, and the result gets a design critique by a fresh reviewer (`2026-11-27-p08-design-decision.md`).

## Checked by hand (accepted into the build)
1. **All 12 prompt screens plus states.** Every screen has a board; loading, empty and error each appear at least once as frames, with copy for every screen in `strings.js`.
2. **PRD MUST items in the shop app** that the prompt list does not name: Cash sale confirm (journey d), helper stock check (journey h step 5), outbox "waiting to send" on bills and approvals (journey i), demo drawer with the Simulated payment and the shop picker. All added.
3. **Receiver privacy:** the receiving shop's frame shows only its own rate and budget, never the giving shop.
4. **One filled button:** the one-tap question uses two equal tonal answers; the clearance card uses outlined buttons so the inbox keeps one filled button.
5. **Copy single-sourced** in `strings.js` so the per-screen string tables (`STRINGS.md`) and the Android resources (prompt 18) cannot drift.
6. **Dates:** the Horlicks expiry follows the PRD and demo script (17 Jan), not the BRAND example (12 Dec).

## Not done
- Google Stitch exploration (no access); Claude Design (not available). Noted in `design/screens/shop/DESIGN.md`.
