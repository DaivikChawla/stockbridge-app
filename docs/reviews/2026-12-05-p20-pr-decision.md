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
