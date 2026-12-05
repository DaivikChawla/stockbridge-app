# p19 PR review decision

**Reviewers:**
- Codex (`docs/reviews/2026-12-05-p19-pr-codex.md`).
- A fresh general-purpose reviewer subagent. agy headless has no tool permission on this machine, so it was not used.

The diff was reviewed without the generated files (`openapi.json`, `schema.d.ts`, `ApiModels.kt`).

## Fixed
- **Budget retry after a timeout (both reviewers).** The setup key is now kept after a timeout or no network, so a save that landed is replayed instead of refused (403). A definite refusal, or a new amount, starts with a new key. Test: `a budget save that timed out is retried with the same key`.
- **Settings "Turn on" granted without showing the text (reviewer).** It now opens the kind's full consent page (`ConsentAgain` route, `ConsentAgainScreen`). The grant is saved against that text, and Android's dialog or list opens only after the save.
- **Stale or late answers (Codex):**
  - `consentYes` applies the server's answer only to the page that asked (same kind, still Saving, same shop);
  - Yes and No are ignored unless the page is asking (or failed);
  - Next advances only from a stamped page whose kind is at the head of the queue, so a double tap can't skip the next page;
  - a late shop load after a change of shop is dropped.
  Test: `a second tap on Next does not skip the next unanswered page`.
- **Consent coming back after sign-out (Codex, reviewer):**
  - `ApiConsentRepository` has a generation counter: answers to requests made before `clear()` are dropped;
  - the repository is cleared on any end of the session (sign-out, hand-off, a 401 anywhere);
  - a failed refresh after `consent.changed` clears the state, so unknown means off.
- **Helpers saw only the grants they witnessed (Codex).** Café and counter helpers now gate on `/consent-status` (`refreshStatus`). Event refreshes reuse the same view (`reload`). Test: `a helper reads live-or-not consent…`.
- **A helper could load stock after the owner said not now to data use (reviewer).** The catalogue step now shows the reason and offers only Skip; `loadBill` refuses as well. Test: `no stock is loaded when…`.
- **A stale onboarding language could undo a Settings change (reviewer).** `chosenLanguage` is cleared when onboarding reaches Done. Test added.
- **The local-network prompt repeated on recreation (reviewer).** It is now asked once per process.

## Not changed, and why
- **Server-verified owner confirmation of assisted consent (Codex, also raised on the plan).** Not taken, for the plan's reason: it is a new auth design. What we have instead:
  - only café helpers can record assisted consent;
  - the owner's first sign-in reviews every helper-recorded grant;
  - the helper's budget call is single-use.
  Recorded in ADR-024.
- **Restricting the sample import to synthetic shops on the server (Codex).** The import endpoint is the general Simulated Tally import. Every demo distributor is synthetic, and the sample bill's batch codes are unique (`JC…`). Follow-up if a real distributor is onboarded.
- **Showing Android's own mic permission state in Settings (Codex).** Prompt 20 checks both the consent and the permission at the point of capture, and asks again there. Settings shows the consent, which is what the owner controls here.
- **A live event for `/setup` (reviewer).** The dashboard reads the shop on refresh. Follow-up with prompt 29 or 30.
- **Localising server row errors on the import (Codex).** The rows come from the Simulated import with a fixed sample bill. They show only if the catalogue changes. Follow-up.
- **The 700 ms locale delay (Codex).** It is a named constant, skipped under reduced motion. The language is stored by AppCompat itself, so there is nothing else to persist.

## Gates after the fixes
- `./gradlew :feature:onboarding:testDebugUnitTest` passes: 34 tests (26 onboarding view-model, 3 settings view-model, 5 Robolectric consent gating).
- The full Android gate is re-run before the PR (see the PR body).
