# Task 32c plan: review decision

**Reviewer.** Codex was out of quota when the plan was written, so a fresh reviewer subagent read the plan, the motion preview and the Navigation 2.10.2 source. The coordinator checked its findings against the Navigation 2.10.2 and Compose source and confirmed them. The diff review is done by Codex (`scripts/ask-codex.sh`).

## Cut on 12 Dec (Daivik: no polish before the prototype submission)
The parts below marked "cut" were built and then removed to keep the diff small. They are follow-ups:
- onboarding and sign-in Glide (their old slide stays);
- the press scale.

Kept, because they were already in and are small: the linear timing for predictive back, the tab bar's selection move, and the per-entry record of how a tab arrived.

## Taken
**High:**
- **Blank page after a quick double back.** Back acts only when the tapped page is still on top (`back(entry)`), and a leaving page takes no taps (`leavingTakesNoTaps`) in the shared helpers of both apps.
- **All six transitions are passed** in both NavHosts, so predictive back never falls back to Navigation's default fade and scale.
- **The spring settles to the pixel** (`IntOffset.VisibilityThreshold`). `GlideTest` checks that a 1440 px slide settles in under 650 ms, clearly under onboarding's 700 ms language change.
- **Predictive back** uses the Glide moves on a linear timing (`predictiveBackMs` in the tokens), so the page never runs ahead of the finger.

**Medium:**
- **Tab changes** are "both pages are top-level", whichever way. Each entry remembers how it arrived (by id), not a one-shot flag.
- **The tab bar's selection still moves:** each page's bar shows the tab it came from first.
- **Insets:** `consumeWindowInsets(navigationBars)` on the tab content.
- **Taps only:** the settle guard applies to taps. Deep links and other code navigate directly.
- **Onboarding (cut):**
  - steps are ranked per key;
  - loading, failure and end pages change instantly, and equal ranks count as forward;
  - reduced motion simply changes;
  - sign-in's number and code pages glide too, which covers the delivery sign-in.

**Low:**
- (cut) The press reuses `paper.press.durationMs` (180 ms) instead of a new 140 ms token.
- (cut) The press scale is read only in the layer: presses are collected in an effect, with no `collectIsPressedAsState`.
- Only a tab's scrolling content fades, not its header. Screens mark it with `tabContent()`.
- A cancelled predictive back uses NavHost's own linear return (recorded in ADR-039).

## Listed, not built
- Onboarding back is a plain back (`BackHandler`), not one that follows the finger.
- Rotation and deep links in the middle of a Glide, and quick tab taps, are covered by the helpers above but need the phone. They are on Amogh's checklist.
