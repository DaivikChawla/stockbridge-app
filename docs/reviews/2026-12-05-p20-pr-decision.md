# p20 PR review decision

**Reviewers:**
- Codex (`docs/reviews/2026-12-05-p20-pr-codex.md`).
- A fresh general-purpose reviewer subagent (its report is summarised here). agy headless has no tool permission on this machine, so it was not used.

The diff was reviewed without screenshots and pack images.

## Fixed
1. **Offline pairing could bill the wrong customer (both).**
   - Only words the server never got are paired, and only those heard from 120 s before the payment to 30 s after it (measured from the payment, not the retry).
   - Pairing is serialised (a mutex). "Will send when online" shows only once the outbox row is saved.
   - Tests: `wordsTheServerAlreadyHasAreNotPairedAgainOffline`, `offlineWordsOlderThanThePoolAreNotPutOnTheBill`.
2. **A cash close that timed out could be billed twice (both).** A network failure now queues the same `POST /counter/{shop}/close` with the same body and idempotency key, so a close that landed replays to the stored answer. Raw-word cash bills go to `/sales` only for words the server never got. Test: `aCashCloseThatTimedOutIsReplayedOnTheSameCallWithTheSameKey`.
3. **A held payment was never sent again (reviewer).** It is retried every 5 s, with the same key, while it is inside the server's 30 s window. Waiting expires to "Nothing heard" with Manual and Next customer. A refused post forgets the digest, so a re-post can try again. Test: `aHeldPaymentIsSentWhenTheNetworkReturns`.
4. **Sarvam close codes fell back to the device mic (both).**
   - 4401, 4403 and 4404 now stop listening, during the handshake or mid-stream.
   - The mic runs only as long as the socket.
   - A server `consent_missing` refreshes the consents, so the service's gate stops at once.
   - Socket finals count as sent only when `items.parsed` arrives.
5. **Stop from the drawer could be undone by the screen; start could throw (both).** The owner's Stop is shared (`CounterRepository.stoppedByOwner`), set by the service on Stop from either place and cleared only by Start. `CounterService.start` catches Android's refusal; the screen then shows "Open the counter to start listening".
6. **The recognizer's own permission error could loop (reviewer).** It has its own stop reason, which never auto-restarts.
7. **A missing on-device language pack (reviewer).** The phone's speech service takes over, and the screen says "Using the phone's speech service". Android is asked to download the pack (Android 13+). If neither exists, the screen says so and suggests Sarvam.
8. **The undo window across threads (reviewer).** `choose`, `reopen` and `sendChosenNow` share a lock. Reopen is refused once the answer is on its way. An in-flight answer is never cancelled and resent.
9. **Retention (Codex).**
   - Words are pruned from memory after 120 s.
   - An outbox row's body is blanked in the same statement that marks it sent, rejected or failed (`OutboxDao.finish`). Test: `aRowThatFailedForGoodKeepsNoBody`.
10. **Any sale event could replace the queued bill (Codex).** The queued bill keeps its `client_created_at`, and only the sale with the same instant replaces it. Test: `onlyTheQueuedBillsOwnSaleReplacesWillSend`.
11. **The listener and the session (Codex).**
    - An alert is posted only for the shop its consent check was for.
    - The cold-start consent read is bounded to 5 s.
    - The listener's bound state is kept in `CounterRepository.listenerConnected`.
12. **Smaller fixes (reviewer).**
    - Only the outcome is a TalkBack live region, not the partial transcript.
    - A second unverified payment waits for the answer to the first.
    - Basket letters, the "or" list and left-out words come from resources.

## Not changed, and why
- **Ask for an explicit choice before the phone's speech service (Codex).** The consent text (mic-v1) says voices become text and the audio is never stored. It doesn't promise on-device processing, and Sarvam is already a cloud path. The screen always names the engine in use. Kept as is.
- **`payment_used` replay with no new event leaves "Will send when online" (Codex).** It is rare (a payment already on a bill). The owner can always tap Next customer, and the bill is in Bills. Follow-up with prompt 21.
- **Manual handoff with the waiting `payment_id` (Codex).** Manual is prompt 21's screen. The waiting payment stays in `CounterRepository.state.payment` for it to read.
- **`/sales` accepts heard text without re-checking capture consent (Codex).** That is backend Manual-mode behaviour (the owner can type or say items by hand). Out of scope for an Android PR; noted for the backend.
- **Show "alerts not connected" on screen.** The bound state is now tracked, but showing it risks false alarms while Android binds at start. It is an S24 follow-up, once we see how One UI behaves.

## Gates after the fixes
- `./gradlew spotlessCheck lint testDebugUnitTest assembleDebug`: BUILD SUCCESSFUL, 125 unit tests, 0 failures.
- Emulator re-check after the fixes: a payment first through the listener (adb notification in the captured Google Pay shape), then the words, saved the bill with the PAID stamp (`docs/screens/android/shop/43-counter-payment-first-saved-light.png`).

## Parent pre-merge review (Codex), round 2 (head f5b9321)
- **CI "No string literals in Text()".**
  - The grep flagged `Frame.Text("""{"type":"flush"}""")`, a WebSocket frame, not UI.
  - The CI pattern is now `(^|[^.[:alnum:]_])Text\(\s*"`: a bare `Text("…")` still fails, a qualified `.Text(` call doesn't.
  - Run locally before pushing; clean.
- **P0-1 Consent trusted after the stream stops (fixed).**
  - `CounterRepository.verify` asks the server whenever its last check is over 30 s old.
  - If the server can't be reached, a grant verified within 120 s (the matching window) still counts; after that it fails closed. A read that says off clears it at once.
  - When it runs:
    - every alert, before its text is read (`alertTicket`);
    - every offline pairing and offline cash bill (the mic consent);
    - every 30 s while the service listens. That stops the service with "Can't check the owner's consent…", which never restarts by itself.
  - Tests: `alertsFailClosedWhenConsentCantBeVerifiedPastTheGraceWindow`, `aWithdrawalSeenOnTheServerStopsAlertsAtOnce`.
- **P0-2 Session resolved again after the consent check (fixed).**
  - `alertTicket()` takes one snapshot (user, shop, server) and verifies consent for that shop. The listener parses and posts under it.
  - `post` drops the alert if the session or the shop changed.
  - Test: `anAlertCheckedForOneSessionIsDroppedIfTheSessionChanged`.
- **P0-3 `stoppedByOwner` never reached the screen (fixed; a real bug).**
  - The view model's combine had lost it. It is now in `CounterUi`.
  - Auto-start is the pure `shouldAutoStart`.
  - The service's start handler ignores START while the owner's Stop holds (Start in the screen clears it first).
  - Test: `CounterViewModelTest.theOwnersStopReachesTheScreenAndHoldsUntilStart`. It hangs without the fix.
- **P1-1 Speech already committed could be paired (fixed).**
  - Each final result has a `Delivery`: InFlight, Sent, NotDelivered, Uncertain or Paired.
  - Only NotDelivered words (the request never reached the server) are paired.
  - A timeout is Uncertain: never paired, and sent again with the same key and utterance id (the server ignores a repeat) until the server answers.
  - Paired words are marked, so they can't be billed again.
  - Test: `wordsThatTimedOutAreNeverPairedAndAreSentAgainWithTheSameKey`.
- **P1-2 Two cash taps (fixed).**
  - The close is claimed under the pairing lock; a second tap while one is on its way does nothing.
  - The idempotency key is derived from the basket (line ids and total), so any repeat returns the first bill.
  - Offline cash bills take one key per set of words and mark them Paired.
  - Test: `twoCashTapsCloseTheBasketOnce`.
- **P1-3 An update that adds a UPI reference changed the digest (fixed).** The digest is built from the notification's identity (Android key, app, amount) and the first `when`, and kept for the alert window; the reference is no longer part of it. Test: `anUpdateThatAddsAReferenceKeepsTheFirstIdentity`.
- **P1-4 "Payment received: 240 INR. Available balance: ₹1,240" read ₹1,240 (fixed).**
  - The amount comes from the clause that says received or credited; balance clauses are ignored.
  - Two amounts in the credit clause means null (never closes a bill).
  - `INR` after the number is read.
  - Fixtures added (synthetic): balance after the credit, balance first, two amounts in one clause.
- **P1-5 Typed demo words joined the live pool (fixed).**
  - Demo tools' typed words and amount make one Simulated bill (`POST /sales`, `payment_source: simulated_upi`). The words never go to `/heard`, so they can't close against a real UPI payment.
  - "Simulate payment" (amount only) stays: it is labelled Simulated on the server (`upi_app: simulated`).
  - Test: `typedDemoWordsMakeOneSimulatedBillAndNeverJoinTheLivePool`.
- **Not a fix:** the S24 acceptance check (a real spoken sale plus a real UPI payment in under 3 s) stays a HUMAN item in the PR.
- **Tab bar:** the app keeps its 5 tabs; the parent will ask Daivik on #56.
- **Gates after round 2:**
  - the CI grep is clean;
  - `./gradlew spotlessCheck lint testDebugUnitTest assembleDebug`: BUILD SUCCESSFUL, 133 unit tests, 0 failures;
  - no emulator re-run this round (no screen changed beyond the demo tools' one button).

## Parent re-check (Codex), round 3 (head d5f08d2)
P0-3, P1-3 and P1-5 were confirmed fixed. Each item below has a test that fails on the old code.
1. **P0-1, check before the mic opens.**
   - On START, the service first runs `CounterRepository.micStartBlocker`, which checks Android's permission and then the microphone consent read fresh from the server (a cached grant is not enough). It starts the mic only if both pass. A check that fails or can't complete stops it.
   - Alerts were already verified before their text is read (round 2).
   - The 30 s re-check and the 2-minute fail-closed while running stay.
   - Test: `theMicStartsOnlyAfterAFreshServerCheck`.
2. **P0-2, the snapshot is re-checked after every suspend point.**
   - `alertTicket` returns the ticket only if the session (user, shop, server) is unchanged after the consent call.
   - `post` re-checks before and after the payment call.
   - Test: `aTicketIsNotReturnedIfTheSessionChangedDuringTheCheck`.
3. **P1-2, the basket is claimed atomically.**
   - Inside the lock, before the call, `BasketClaimed` removes the lines from the open counter. A later tap sees no open lines and does nothing, even if the counter can't be read again.
   - Test: `aSecondCashTapNeverClosesTheSameBasketEvenIfTheCounterCantBeReread`.
4. **P1-4, nothing after a balance clause counts.**
   - Clauses from the first balance word on (balance, bal, avl, available, and Hindi) are ignored, across line breaks.
   - The amount must be in the credit clause itself; otherwise null (the owner enters it by hand).
   - Fixture added: "Payment received.\nAvailable balance:\n₹1,240" gives null. "Balance … | ₹75 received" is now null too (fixture updated).
5. **New: simulated-sale answers are scoped.**
   - Each Simulated sale has a request id.
   - Its answer is shown only if it is the latest request and the live counter is idle or finished. It never touches a live payment or its words; the bill stays in Bills.
   - Tests: `aLateSimulatedSaleNeverClearsALivePaymentOrItsWords`, `aSimulatedSaleIsShownOnlyForItsOwnRequestOnAnIdleCounter`.

**Known limitations (recorded, no code; also in the PR body):**
- (a) `SafeApiCall` maps an IOException that arrives after the server committed to Offline. Idempotency keys (heard by utterance id, payments by notification hash, sales and closes by key) stop a double commit on the server.
- (b) Two different payments of the same amount from the same app inside the alert window, under the same Android key, can merge into one. The owner confirms in Bills.

**Gates:**
- CI grep clean.
- `./gradlew spotlessCheck lint testDebugUnitTest assembleDebug`: BUILD SUCCESSFUL, 138 unit tests, 0 failures.
