# PR decision: task 20b (consent and alert fixes)

Reviews of `git diff main...HEAD -- android`: `2026-12-06-p20b-pr-codex.md` (Codex) and `2026-12-06-p20b-pr-gemini.md` (Gemini, diff on stdin, no tools). Re-check of the fixes: `2026-12-06-p20b-pr-recheck-codex.md`.

## Fixed
1. **A server "no" could come back as the phone's old "yes" (Codex P0).** `ApiConsentRepository.refresh` returns the state held on the phone; when a change of another kind (say a `data_use` grant) overtook the read, the old mic or alerts grant came back as the answer. New `ConsentRepository.confirmLive(shop, kind)` returns this GET's own answer for that kind, masked by a pending withdrawal, and null when the read was overtaken; `confirmNow` treats null as no answer. Test: `ConsentRepositoryTest.confirmUsesTheServersOwnAnswerNotTheStateHeldHere`.
2. **A mic yes for one shop could start the engine for another (Codex P0).** `micStartBlocker` now checks that the session and shop are unchanged after the server's yes; the service's stop watch requires the consent it holds to be for the counter's shop. Test: `theMicDoesNotStartIfTheSessionChangedWhileTheServerWasAsked`.
3. **A held alert took the session after the first timeout (Codex P1, Gemini medium).** The first unanswered check now carries the session from before it asked; every retry must match it. Test: `aSessionChangeDuringTheFirstUnansweredCheckDropsTheAlert`. The deadline is checked after each answer, before anything is read.
4. **Offline pairing could suspend between its ticket check and the enqueue (Codex P1, Gemini high).** After the mic check it re-checks the ticket, the same held payment and no queued bill; a known alerts withdrawal stops it before and after.
5. **Balance amounts with words or brackets before the balance word (Codex P2, Gemini high).** The cut now drops the whole fragment holding the balance word, back to the last comma (not one inside "₹1,240") or clause break. New null fixtures: "received, ₹1,240 closing balance", "received, (₹1,240) available balance", "received ₹1,240 is your available balance". "₹75 received, details available" is still ₹75.
6. **MicGate stuck in Checking if the check throws (Gemini).** A check that throws is a no (`Failing`).
7. **The Yes with no server answer said "it wasn't read" (Gemini low).** The question now comes back with "The server didn't answer. Try again.", so the owner can tap Yes again.
8. **Read after the listener was unbound (Gemini low).** `ensureActive()` before reading.
9. **Test gap: the listener's own path (both).** `theListenersPathHoldsTheAlertEvenRightAfterAConfirmedRead` goes through `awaitAlertTicket`, the call the listener makes.

## Not fixed, with reasons
- **A late alert confirmed by the owner can still match the next customer of the same total (Codex P1).** This is about matching, not consent: the server stamps the payment on arrival. Since the owner confirms every late alert with one tap, and the hold is at most 30 s, the case needs two customers with the same total inside that window. The right fix is Manual with the payment prefilled (prompt 21). Recorded for 21 and task 24.
- **`START` while already listening restarts the check (Gemini medium).** It cancels the old job and asks the server again; `watchGates` is guarded against a second timer. Harmless.
- **A service-level test through `onStartCommand` (both).** Needs a Robolectric service harness; the gate's logic is tested in `MicGateTest`, and the service has no other route to the engine (`run()` is only called from the gate's `listen`). Left for task 24.

## Re-check (Codex, `2026-12-06-p20b-pr-recheck-codex.md`)
Codex confirmed 1 and 4 (offline pairing) closed. Its remaining points, all fixed:
- **Mic: the service still picked the current shop after the yes (P0).** `micStart` now returns the session and shop the yes was for; the service starts the engine for that shop only, re-checks the session after reading the engine choice, and again before falling back from Sarvam to the device recognizer.
- **An old prompt could come back for the next owner (P1).** The question returns only if the alert's own session is still current.
- **The deadline could overrun by one request (P1).** Each question is bounded by the time left before the deadline.
- **"Payment received, ₹1,240, available balance" (P2).** The amount must now sit in the same comma fragment as the credit word. New null fixture `paytm-balance-after-a-comma`.

## Gates after the fixes
- CI string grep: clean.
- `./gradlew spotlessCheck lint testDebugUnitTest assembleDebug`: BUILD SUCCESSFUL, 156 unit tests, 0 failures (138 on main).
- A KSP incremental-cache error appeared once after the preview render ("Number of loaded files in snapshots differs"); `./gradlew --stop` and removing `build/kspCaches` cleared it. Not a code issue.

## Parent round (Codex before merge, `2026-12-06-p20b-parent-codex.md`, head c05cf3c)
One bounded round, as the parent asked; scope kept to its three items.
1. **Sarvam could start under another session (P0).** `SpeechEngines.sarvam(ticket)` binds the engine to the ticket of the mic's yes. The engine refuses a session that is not that ticket before it opens the socket, checks the same login again after `ready` and before it says Ready, and once more inside the audio job right before the recorder starts. Tests: `SarvamBindingTest` (another login: no socket, no audio; `stillBound` false after a new sign-in).
2. **The alert ticket did not tell two logins of the same owner apart (P0).** `AlertTicket` now carries `login`, a SHA-256 digest of the login's token (the token itself is never kept). `still()` compares the whole ticket. The listener reads the extras only through `CounterRepository.readUnder(ticket) { … }`: the session is checked and the read runs with no suspension in between; a cancellation check sits inside the callback. Test: `aNewSignInBySameOwnerIsNotTheTicketTheServerSaidYesTo` (the read lambda never runs under the new login).
3. **"Payment received ₹240, credited ₹300" gave ₹240 (P1).** Every credit fragment left after the balance cut must agree on one amount, else null. Fixture `paytm-two-credit-amounts-across-fragments`. "₹75 received, details available" is still ₹75.

Short re-check of that commit (`2026-12-06-p20b-parent-recheck-codex.md`): item 3 closed. Its listener point (a cancellation could land during the session lookup) was a regression in that commit and is fixed (the check moved inside the callback). The rest goes to task 24, per the parent's instruction:
- two sign-ins of the same owner in the same second can get identical JWTs, so a token digest is not a unique login id; use a server-issued session id, and send the consent GET with the captured session's credentials;
- the Sarvam socket URL comes from `ApiEndpoint`, not the bound session's `baseUrl`;
- the last check before `AudioRecord.startRecording()` is in the audio job, not inside `MicAudioSource` itself.

Gates after this round: CI grep clean; `./gradlew spotlessCheck lint testDebugUnitTest assembleDebug` BUILD SUCCESSFUL, 159 unit tests, 0 failures.
