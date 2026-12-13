# p35 Judge round 2 fixes: review decisions (13 Dec)

Source: Amogh's Antigravity commit 493ab18 (branch p33f-judge-round2-fixes, based on old main 16edb3d), cherry-picked
onto main f9cfc52 as bda5bc0 with Amogh as author. Review items: `docs/reviews/2026-12-13-judge-round2.md` and the
design audit `docs/reviews/2026-12-13-design-audit.md`. Codex review of the final diff:
`docs/reviews/2026-12-13-p35-pr-codex.md`.

## Taken out of the import
- **Every change to `docs/submission/deck/deck.html`.** The deck on main was rewritten today on Daivik's direction and
  is final. No other `docs/submission` file was touched by the import.

## Fixed in the import (rule breaks and bugs)
| Import change | Problem | What we did |
|---|---|---|
| "JanAI Café helper" renamed "Shop helper" (web Settings role, Android sign-in body, en and hi) | JanAI Café assisted path is an AGENTS.md §5 booklet rule judges check; D6 only asked to reword the bill-photo line | Role and sign-in line restored; the bill-photo line says "In assisted setup …" |
| Per-row `Simulated` chip on /approvals | ADR-042: no per-row chips | Channel text "App (demo)" in the table and the phone list |
| Em dash in empty Stock-by-shop cells; raw `rgba()` shadow | Banned em dash; tokens only | Empty dashed cell with screen-reader text; `border-r border-outline-variant` |
| Manual tiles `.height(112.dp)` | Breaks 200% fonts; magic number | Back to `heightIn(min = tokens)` |
| Unit price hidden at quantity 1 (Counter) | Removes information; not a listed item | Reverted |
| Ledger paper skipped the status bar in `drawBehind` | Wrong coordinates: erased the top rule and margin under the app bar on Home, Offers, Offer | Dropped (rule and margin alphas kept) |
| Route book "cost" = whole at-risk value of movable lots | Not the moved units: after "Only N" or "No" it is a third, wrong number (D4) | Cost per lot (`value_at_risk / unsold`) times approved or planned units; tested on the fixtures. Matches What-if (₹4,655 transfer · ₹4,746 cost on the demo) |
| Waiting value counted every non-live move | Included `discrepancy` | `status === "proposed"` only |
| "One shop says No" answered `pending[0]` | Often a give; a giver's No only withdraws a lot, no re-plan | First pending **take** |
| "N answered today" (Home, Offers) | Counts every answered offer, not today's (never invent numbers) | "N offers answered" / "None waiting. N answered, see Recent offers." |
| Stock banner "N items won't sell in time" counted all waiting offers | Takes and van-day questions are not at-risk items | Gives only |
| `TOP_BAR_INSET = 16.dp`, `COVER_BAR_WIDTH = 96.dp` | Magic numbers | Spacing tokens |
| Answer sheet closed after the last row of a round | Next round's questions arrive seconds later (re-plan); Codex P1 | Closes when the last answer is in **and** the cycle is not re-planning; one lock for the whole sheet; cannot be closed while answers go in; "Re-planning…" between rounds. Driven locally: No + Say yes to all 8, round 2 asked 2, Say yes to all 2, sheet closed, "Plan complete". |
| Delivery notification prompt waited for a plan | A driver who signs in before dispatch could miss the first push (Codex P1) | Asked once Today has loaded, with or without a plan |

## Codex review (final diff): taken
P1 1 (sheet lock and close), 5 (notification timing), 6 (mobile Stock-by-shop shows the item name); P2: mobile
approvals provenance, both totals while some lots wait, claim link opens that draft (`?doc=`), "More" collapses on
every page with 48 px targets, give-only banner count, preset button wraps at 390 px, shortcut labels from messages,
top bar inset from tokens, e2e specs follow the new labels.

## Codex review: not taken, and why
- **P1 2, Home answered count after a fresh sign-in.** The inbox feed holds pending offers; a fresh sign-in shows the
  old "None waiting" copy (no regression). A real count needs the history call on Home; left for after 15 Dec.
- **P1 3, fractional-rupee unit cost.** The twin stores cost in whole rupees (`twin/store.py`), What-if in paise. The
  demo lots' costs are whole rupees, so the two pages agree; exact paise on the cycle is a backend change for later.
- **P1 4, route plan gating.** The plan is fetched only once the cycle has an approved move (no 404s before a run,
  D3). On a re-run with no approval yet the book says "See the van route" without the stop count. A nullable plan
  endpoint is the proper fix (backend, later).
- **P2, map error state after failed tiles**, **"Needs action" switching to all when nothing is flagged** (the
  toggle hides; the full matrix shows, which is right), **Simulated tag on the demo sign-in buttons** (they say
  "demo" and the OTP step already shows "Simulated OTP"). Minor; not before the freeze.

## Kept as imported (checked)
S1 theme fix (see below), card fills (`bg-card`), opaque sidebar, More collapsed by default, Answer for owners
disabled with no questions, progress label, Fewer/More labels (D8), Continue as Nanda (D8), code sent to {phone},
Split 1/2 and Replay and "Won't sell in time" (D7), Results link, claim link, Route book title, van schedule #N
(D5 relabel), typed draft links and per-line counterparty on /delivery (D5), What-if wording and colours (D6),
Stock-by-shop Needs action filter and phone cards (D9), map label nudging and loading state (D9), Offers naming
(S3), Give N (S2), list-level Simulated on Recent offers (S4), demo number button, phone format, OTP focus (S5),
split labels, pick-up title, Send-count hint, non-breaking units (R1, R3), Kalam limited to one line (design audit),
token changes (inkSoft dark, onSurfaceVariant dark, font width 125 to 112).

**Font width 125 to 112** changes every headline on web and Android. `design/v2` says "wide and heavy" and pins no
number, so it stays; flagged in the PR for Daivik. Tokens were changed in `design/tokens.json` and `gen-tokens.mjs`;
`node scripts/gen-tokens.mjs --check` says every generated file is up to date.

## S1 (dark text on Stock, Counter, Bills)
Root cause: the shop tabs draw straight on `ledgerPaper()` in a bare Box/Column, with no Surface or Scaffold above,
so a Text with no colour took Compose's default content colour, black. The import provides
`LocalContentColor = onBackground` in `StockbridgeTheme` (generated from `gen-tokens.mjs`). Onboarding already did
the same locally. Checked every non-ground fill: Manual tiles (`primaryContainer` text = `onPrimaryContainer` =
`onBackground` in both themes), Khata and Say tiles set their own colours, PaperChit sets `ink`; Stock and Bills rows
now set `contentColor = ink`. New Robolectric test `core/ui/.../LedgerContentColorTest.kt` asserts the colour on a
bare ledger in dark and light. Still to check on the S24 (HUMAN).
