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

## Parent pre-merge review (Codex), round 2
1. **Blocking: a wrong consent could be recorded (fixed).**
   - The outgoing animated page's buttons acted on whichever page was current.
   - Now every answer (`consentYes`, `consentNo`, `consentNext`) carries the page it was shown on. The view model acts only if that page is the one on screen: same kind, place in the queue, assisted flag and shop (`Step.Consent.shopId`). The shop must still be the selected one.
   - The page animating away also gets a touch-swallowing overlay.
   - Tests: `a tap on a consent page that is animating away does not answer the page now showing`, `an answer for another shop's page is ignored`.
2. **Blocking: a withdrawal could re-enable consent (fixed).**
   - `ApiConsentRepository` keeps a version that every phone-side change bumps (grant saved, withdrawal started or answered, sign-out). A read that started before a change is dropped.
   - A withdrawal whose answer is lost or fails stays off on the phone. A fresh server read then settles it (still on only if the server says so).
   - Tests (`core/data` `ConsentRepositoryTest`, Ktor MockEngine): a lost answer keeps it off; unreachable server keeps it off; an older read finishing after the withdrawal is dropped.
3. **Sample bill import (fixed).**
   - New `POST /v1/shops/{id}/imports/sample-bill`: demo mode only (404 otherwise), same roles as the Tally import, audited as `import.sample_bill`.
   - Once per shop, checked under the route lock: a repeat (another tap, a new key, another person) changes nothing and answers `already_loaded: true`. The app says "Already loaded for this shop".
   - Tests: `test_sample_bill_loads_once_per_shop`, `test_sample_bill_is_demo_only`.
4. **Setup retry race (fixed).** `complete_shop_setup` checks the idempotency record again after locking the shop, so a concurrent retry with the same key gets the first answer rather than 403. Test: `test_concurrent_setup_retries_both_get_the_first_answer`.
5. **Helper-recorded consent plus the immediate budget (not changed).** As decided in ADR-024; listed under "Known limitations" in the PR body.

Gates after round 2:
- backend: ruff ✓; pytest 281 passed (throwaway local Postgres); contract up to date;
- android: `spotlessCheck lint testDebugUnitTest assembleDebug` ✓ from clean, 73 unit tests, lint 0 errors;
- web: lint, typecheck and test (33) ✓.
No screen changed visibly, apart from the "Already loaded" note, so no new screenshots.

## Parent re-check (Codex), round 3
1. **Blocking: withdrawal still racy (fixed).**
   - `ApiConsentRepository` keeps each unconfirmed withdrawal (the grant and one idempotency key). Every read is masked with them until the revoke succeeds; a read no longer clears the marker.
   - On success the kind is removed explicitly. A read that started before the answer is dropped (version check).
   - Test: `aReadDuringTheWithdrawalCannotSwitchItBackOn` interleaves a GET (still live on the server) with an in-flight revoke.
2. **Blocking: revoke and reload both failing (fixed).**
   - There is no automatic reload now. The kind stays off and is shown as "Turning off. Not confirmed yet." with a Waiting stamp and Try again (Settings and the owner review; strings in en and hi).
   - Try again retries the same grant with the same `Idempotency-Key`.
   - Tests:
     - `aFailedWithdrawalStaysOffAndRetriesWithTheSameKey` (MockEngine; it checks the key);
     - `a withdrawal the server did not confirm stays off and can be tried again` (settings view model);
     - `aWithdrawalPendingShowsTryAgain` (Compose).
3. **Sample bill in any demo-mode distributor (recorded, not changed).** It is allowed whenever `DEMO_MODE` is on, with no synthetic-distributor guard. All prototype data is synthetic. Listed under "Known limitations".
4. **S24 fixes:**
   - (a) Sign-in shows an error only after a submit, and hides it again while the person edits. A full-length number that can't be an Indian mobile shows at once. Test: `signInShowsNoErrorBeforeTheOwnerSubmits`.
   - (b) Debug and demo builds show a one-line reason before Android's "nearby devices" (`ACCESS_LOCAL_NETWORK`) prompt, with Continue and Not now; strings in core:ui (en and hi).

Gates after round 3:
- backend: ruff ✓; pytest 281 passed;
- android: `spotlessCheck lint testDebugUnitTest assembleDebug` from clean ✓, 76 unit tests, lint 0 errors.
