# Plan decision: task 20b (consent and alert fixes from PR #63)

Plan: `2026-12-06-p20b-plan.md`. Reviews: `2026-12-06-p20b-plan-codex.md` (Codex) and `2026-12-06-p20b-plan-gemini.md` (Gemini through `agy`; the first run was refused a tool permission in headless mode, so the second run was given the plan and the code on stdin and answered from that). Under autopilot (ADR-022) this review approves the plan.

## Both raised; taken
- **Bind a held alert to the session it arrived in.** The first plan built a fresh ticket on each retry, so a held alert could be cleared under the next session. Now `awaitAlertTicket` keeps the first snapshot; a retry under any other session (even the same shop) is a no and drops the alert unread, with no problem line. Test: `aHeldAlertIsDroppedIfTheSessionChangesWhileItWaits`.
- **Keep the ticket with the waiting question.** The owner's Yes now reads the ticket from the `UnverifiedPayment` itself (not a bounded map that could evict it).

## Codex only
- **Taken: a late alert goes to the owner first.** The server matches a payment by when it arrives, so an alert held for up to 30 s could meet the next customer's words. An alert cleared late (`CheckedAlert.late`) becomes the one-tap "₹X received?" question even from Google Pay. Test: `aLateAlertWaitsForTheOwnersYesEvenFromAVerifiedApp`.
- **Taken: hard limits on holding.** The deadline is checked again after the server's answer, before anything is read; at most 8 alerts are held at once (past that, dropped unread with the problem line); the listener cancels its held checks when Android unbinds it.
- **Taken: keep rejecting a balance next to the cut.** Plain truncation would read "Payment received, ₹1,240 available balance" as ₹1,240. An amount right before the balance word is now cut with it. New fixture `paytm-amount-right-before-available-balance` (null). "₹75 received, details available" is ₹75; "Payment received: 240 INR. Available balance: ₹1,240" is still ₹240.
- **Rejected: `refresh()` can return `Ok` for a superseded read.** `ApiConsentRepository.refresh` returns `Ok` only when the GET itself succeeded, so the server did answer. A superseded read returns the state with local changes applied: a local withdrawal is masked off (so the answer is no), and a local grant was itself confirmed by the server. Neither is a cached yes.
- **Rejected for this task: re-check consent before every recognizer restart and before the Sarvam to device fallback.** The rule in the task is that the mic never opens until the server has confirmed consent for this listening session. Start and every Resume now confirm. Restarts inside a session (the device recognizer re-arming after each phrase, or the fallback) are the same session, already covered by the 30 s timer and the stop-on-withdrawal watch. A server read before each phrase would add a round trip to every customer. Recorded in ADR-027 as a consequence.
- **Rejected, recorded: a session switch inside request construction or outbox enqueue.** `still(ticket)` is checked right before and right after each call. A switch inside that microsecond window would send under the new session's credentials for the same shop, and the server checks that shop's consent on `/payments/notification`. Closing it fully needs session-bound HTTP clients: a larger change than this fix task. The `/sales` replay consent check is a backend item, already noted in the p20 PR decision.

## Gemini only
- **Taken: Resume never runs after the owner's Stop.** Resume only works from Paused, and Stop sets the gate to Off; it also checks `stoppedByOwner` now.
- **Taken: a withdrawal seen on the phone stops held-payment retries.** (Only a known "off" stops them; the server checks the consent on every post anyway.)
- **Taken: `\b` before "available"**, so "unavailable" does not cut.
- **Already in the plan:** `consentTimer` uses the gate's phase; `MicGate.open()` cancels any earlier job first.
- **Not taken: `micVerified()` (the 30 s timer on an open mic) also on `confirmNow`.** It is about a mic that is already open, which the task leaves as is (the grace window lets one dropped read not cut the counter off mid-sale). Out of scope; noted for task 24.
- **Not taken: de-duplicating held checks per notification key.** Two holds for one key only cost a second consent read; the hash de-duplicates the payment.

## Tests that fail before the fix (run on main's code, 6 Dec)
`./gradlew :feature:counter:testDebugUnitTest --tests '*CounterRepositoryTest' --tests '*UpiParserTest'` with the new tests that compile against main's API:
```
CounterRepositoryTest > anAlertIsNeverReadOnACachedGrantWhenTheServerCantBeReached FAILED
CounterRepositoryTest > aHeldPaymentIsNeverRetriedUnderAnotherSession FAILED
CounterRepositoryTest > theOwnersYesPostsOnlyUnderTheAlertsOwnTicket FAILED
UpiParserTest > everyFixtureReadsAsExpected FAILED
UpiParserTest > aBalanceWordEndsTheCreditClauseInsteadOfDroppingIt FAILED
31 tests completed, 5 failed
```
`MicGateTest` against a `MicGate` that copies main's service logic (Resume runs the engine directly):
```
MicGateTest > pauseThenResumeNeverOpensTheMicBeforeTheServerAnswers FAILED
MicGateTest > everyResumeAsksTheServerAgain FAILED
4 tests completed, 2 failed
```
The hold tests (`aHeldAlert…`, `consentOffDropsTheAlertAtOnceWithoutWaiting`, `theOwnersYesIsNotPostedWhenConsentCantBeConfirmed`) use the new `awaitAlertTicket` and `AlertUnchecked`, which main does not have.

After the fix: `feature:counter` 72 tests, 0 failures.
