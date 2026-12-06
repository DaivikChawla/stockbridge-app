# PR decision: task 21 (Manual mode, one-tap, cash, bills)

Reviews of `git diff main...HEAD`: `2026-12-06-p21-pr-codex.md` (Codex, backend and Android diff) and `2026-12-06-p21-pr-gemini.md` (Gemini, diff on stdin with no tools; it saw only the Android part). One review round, as planned.

## Fixed
1. **A late alert closed as cash stayed live and was offered to the next customer (both).** Any saved or queued Manual bill now consumes the payment it carried: the late alert's hand-off is cleared, and a waiting payment leaves the counter (also when the bill is queued offline). Test `aLateAlertClosedAsCashIsConsumedNotOfferedToTheNextCustomer`.
2. **`/sales` trusted the `simulated_upi` label (Codex P0).** The exemption now holds only in demo mode, and a referenced payment that is a real UPI payment needs the alerts consent whatever the label says. Test `test_a_real_payment_labelled_simulated_still_needs_the_alerts_consent`.
3. **A replay waiting on the route lock could return a stored response after a withdrawal (Codex P0).** `route_write` gains a `guard` run under the lock before the stored-response check; `/sales` checks its consents there. The early check before `begin_idempotent` stays.
4. **Manual words could be parsed under a new session (Codex P0, part).** `ManualMic` hands the words over with the ticket of the mic's yes, and only if that ticket is still current; the view model checks it again before parsing. `holdStart` read Auto's listening flag from the wrong state (it lives in the combined UI state): fixed, and it also refuses without mic consent.
5. **Stock-count guard missed the retake side (Codex P1).** Any applied count, since the bill was made, on this shop's lots of the bill's items before or after the change refuses the edit (409 `stock_counted`), including fixing a flagged bill. Test `test_fixing_a_flagged_bill_after_the_shelf_was_counted_is_refused`.
6. **An old draft could overwrite a newer bill after `version_conflict` (Codex P1).** A changed, closed or non-editable answer now leaves the editor; the owner sees the bill as it is before trying again. A cash edit's Save is disabled without a total (Gemini).
7. **Idempotency keys outlived their request (both).** A Manual bill's time is fixed at the first Save and the key is made from the exact request; an edit's key includes its items and total. Test `aRetryOfTheSameManualBillSendsTheSameKeyAndBody`.
8. **Manual hid an alert that needs the owner's yes (Codex P1).** The confirm card shows in Manual's header too.
9. **Bills couldn't answer a yes/no question (both).** Detail shows the bill that adds up with Yes / Not this bill, the same 5 s undo and the bill's version; answer errors map to words through `editProblem`.
10. **Gemini, Android:** `Ready` ("Speak now") only on `onReadyForSpeech`; the Say tile asks Android's mic permission on first hold and has a TalkBack double-tap (start, then stop); predictive back leaves the bill editor, not the bill; Bills reloads when the shop id arrives or changes; a queued Auto cash close shows its amount; `confirmCash` with no total says so.
11. **Bills error hid the outbox rows; khata bills read as cash (Codex P2).** Local rows stay with a retry line; `SaleOut.on_khata` (additive) and "On khata" in the detail.

Also found on the emulator before the review: `confirmCash` read prices from the local state (no catalogue), so Cash did nothing. Fixed.

## Not fixed, with reasons
- **Codex P0-3: a repost of a held alert could win the dedupe with a quick yes and be posted; the Manual request is not bound to the ticket's endpoint and credentials.** Both sit in the 20b listener and session code, and the parent listed exactly these (server-issued login id, requests with the captured session's credentials) for task 24. Known issue for task 24.
- **Codex P1-6: `sale.updated` events give admins one bill's item quantities.** The same projection already carries `item_qty` on every `sale.saved` (ADMIN_SALE in `projection.py`, prompt 13); an edit adds nothing new. Changing it is a dashboard contract change for the W track; noted for task 24.
- **Gemini P2: the edit button doesn't hide the moment the window closes on screen.** The server refuses under the lock and the app then leaves the editor with "The 10 minutes are over"; a ticking timer is polish.
- **Gemini P2: loading state for empty tiles; other-role labels in history.** Only owners and counter helpers can edit, so two labels cover it; tiles fill within a second online.

## Gates after the fixes
- Backend: `uv run ruff check .` clean; `uv run pytest -q` 314 passed (throwaway Postgres on the T7).
- Contract: `scripts/gen-api-clients.sh --check` up to date.
- Android: `./gradlew spotlessCheck lint testDebugUnitTest assembleDebug` BUILD SUCCESSFUL, 185 unit tests, 0 failures; CI string grep clean.
- Web: lint, typecheck, vitest 43, build (regenerated schema only).

## Parent round (Codex before merge, `2026-12-06-2026-12-06-p21-parent-codex.md`)
One bounded round on items 1 to 3, as the parent asked. Commit 08f21d4.
1. **`/sales` consent.** The demo exemption now covers only genuinely synthetic input (`simulated_upi`, demo mode, no real UPI app named, no stored payment referenced), and a Simulated bill never records a real app. The route-lock `guard` resolves a referenced payment (by id or hash) and requires the alerts consent if it is a real app, before a stored response is returned and before any write. Tests: `test_demo_mode_does_not_excuse_a_real_apps_notification_without_alert_consent`, `test_a_replay_of_a_bill_on_a_real_payment_is_refused_after_withdrawal`.
2. **Repost race.** `CounterRepository.admitAlert` reserves the notification identity (Android key) before the consent check; a repost while the first is checked or held is never checked or read on its own; the first callback decides and a held alert stays late; the claim is kept when an alert was dropped unread or late. The listener goes through it. Tests: `aRepostWhileTheFirstIsHeldNeverRunsItsOwnCheckAndStaysLate`, `anOrdinaryAlertReleasesItsClaimForLaterUpdates`.
3. **Late alert bound to one draft.** `claimHandoff(draftId)` binds the alert to the first draft that takes it; any other draft gets nothing; a new customer, clearing the bill or backing out drops it and shows "A late UPI payment was left without its items" (`CounterProblem.LateDropped`). `paymentForManual` no longer offers a late alert. Tests: `aLateAlertIsBoundToOneDraftAndANewCustomerDropsIt`, `anAbandonedDraftDropsItsLateAlertAndTheOwnerIsTold`.

Gates: backend ruff clean, 316 passed (throwaway T7 Postgres); contract check up to date; Android `spotlessCheck lint testDebugUnitTest assembleDebug` green, 189 unit tests; CI string grep clean.

**Short re-check (`2026-12-06-p21-parent-recheck-codex.md`): not fully closed. Left for task 24, per the parent (no further round):**
- `/sales`: `begin_idempotent` still looks up a stored response before the route lock. A replay that refers to a real payment only by `notification_hash` under a Simulated label skips the early check (the new test uses `payment_id`). Fix: no early replay lookup when a payment is referenced, so the guarded lookup in `route_write` is the only one. Also, the synthetic exemption can't tell typed demo words from spoken `text`; give typed demo input its own explicit path.
- Reposts: the claim is taken inside a job on `Dispatchers.Default`, so a later callback's job can claim before the first one runs. The claim of a held or dropped alert also expires after 2 minutes. Fix: claim synchronously in the callback, in arrival order, and keep the outcome for the life of the notification.
- Late alert: after the owner's Yes, the consent re-check can suspend. If the draft is cleared or left meanwhile, the unbound hand-off is then claimed by whichever draft is current. Fix: bind the pending hand-off to the draft before the re-check, cancel that binding on abandonment, and check it again before attaching.
- Also from the parent: Manual sends with the current session instead of the ticket's endpoint and credentials (`ManualViewModel` parse, `CounterRepository.saveManual`). Same class as the 20b leftovers.
