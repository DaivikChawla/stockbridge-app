# Task 32c PR (#81): review decision

**Reviewer.** Codex (`2026-12-12-p32c-pr-codex.md`), blockers only, per Daivik's rule for the submission.

## Fixed
- **Lint (CI):** the tab record used Navigation's restricted `currentBackStack`. That pruning is gone; the record is capped instead.
- **P1:** the "wait until the page on top is settled" guard on taps could stick, if a predictive back cancelled before its first frame left a page STARTED. The guard is removed in both apps. Back still acts only on the page on top, and a leaving page takes no taps, so a quick double back still can't leave a blank page.
- **P2:** tab content consumed the side navigation-bar inset (landscape, three-button navigation). It now consumes only the bottom inset, which the tab bar pads for, and pads for a side one.

## Added (Amogh, via Daivik): see-through controls on the ledger page
- Outlined buttons (`StockbridgeButton`, every `ButtonKind.Outlined`, "Share as image" included) are filled with the theme's `card`: white in light, the raised sheet in dark. They are faded when disabled.
- Also filled with `card`:
  - outlined text fields (`paperFieldColors`);
  - the parts of a segmented choice that aren't chosen (Bills range, Counter mode, Stock filter);
  - the outlined − and + steppers;
  - the route's number tile.
- Text buttons stay transparent (they read as links). Selected and unselected chip colours are unchanged. The top bar already uses the page background. Chits, the helper's shop rows, the language tiles and the route rows were already filled.

## Follow-ups, after selection
- A quick double tap can open the same page twice.
- Onboarding and sign-in keep their old slide.
- The press scale.
