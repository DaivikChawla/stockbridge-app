# Task 32b plan: review decision

Plan: `docs/reviews/2026-12-11-p32b-plan.md`.

## Who reviewed it
- **Codex:** not run. Its usage limit had run out (reset 12 Dec, 02:48).
- **Gemini (`agy -p`):** exited with no output. Headless mode could not ask for a permission it wanted.
- **Fallback:** a fresh general-purpose reviewer subagent, which read the plan and the code. The coordinator approved this fallback for both the plan and the diff.

The reviewer's verdict was to revise A2, A3 and A4 before building. Each point below was checked against the code before it was taken.

## Taken
1. **Offline, the next customer's payment was lost** (`PaymentHeld` stayed under a queued bill, so `pairOffline` refused it and the next words erased it). This was a real bug the plan had missed. `PaymentHeld` now starts the next customer after a finished bill, as `PaymentPosted` does. Test: `offlineTheNextPaymentStartsTheNextCustomer`.
2. **A4 "overtaken" rule.** "Another payment came" alone was wrong in two ways:
   - The server pools words by time, so a slow Yes can match the next customer's words with no second payment at all.
   - Marking every open alert as late sent a newer PhonePe alert to Manual for no reason.

   An alert is now late when a payment came after it, or when words arrived more than 30 s after it. The check runs again after the server's consent answer, and a returned question keeps its late mark. Tests cover both alerts being fast, and words after the window.
3. **A4: a handed-over alert was dropped.** It survived a finished bill only by accident. `finished()` now ignores both `toConfirm` and `handoff`. An automatic payment or the next words carry both along. Only Manual, or the owner's own Next on a draft that took the alert, ends it.
4. **A3: Manual claimed alerts it couldn't use.** A late alert or waiting payment is now taken only while the bill is being built, and never under Saving or Done. Back to items, and Next, offer it again.
5. **A2: three more ways the mic could open by itself.**
   - A no that lands after the switch to Manual is written as Off (`listenEnded`). The repository also forgets a stop on every mode change, in both directions.
   - `Confirmed.No` for a login that has since ended is a sign-out, not "no consent".
   - Paused: a gate that closes ends the counter as Off, so consent off and on again can't turn the owner's Pause into listening.
6. **A3: Bills wording and data.**
   - The refused row now says the payment is already on another bill, and asks the owner to check that bill rather than retype it.
   - The kept body drops the words heard, the khata name and the alert's digest.
   - Refused rows show in every range.
7. **A1:** a cancelled close reason with the caller still active gives Fallback. It does not rethrow. That was already the design, and `SocketCloseTest` covers it.
8. **A5:** a `released` flag. A finger already lifted never starts the phone's speech service.
9. **A6:**
   - Partial results that are the phone's own question are hidden as well.
   - An utterance is dropped only if at least 80% of it is the question, so a customer talking over it is kept.
10. **B2 test:** it measures the text layout's line bounds against its box, not the node's centre. A centre test would pass with the bug present.
11. **B3:** the lazy-list anchor follows the first item visible in both frames, by key. Rows added lower down don't move the lines.
12. **Hiding Manual closes its mic.**

## Not taken, with the reason
- **Remove NoPermission and StartNotAllowed from the stops that may restart.** Both happen only after the owner's own Start, in the same login and in Auto, because a mode change or a new login now clears them.
  - NoPermission restarts only once the owner grants Android's permission from the counter's own card.
  - StartNotAllowed is Android refusing a start the owner asked for. Retrying when they come back is the recovery.

  Neither matches the reported bug (no Start tap after Manual or a sign-out).
- **A list of waiting payments (review point 2).** This is older behaviour. A payment the counter heard nothing for leaves the screen when the next customer arrives. The server keeps it as waiting and retries it against new words for its late window. Giving it a list is a redesign of the counter's one-payment state, beyond this task. It is in the PR as a follow-up for the parent to file.
  - What 32b changed here: a hidden Manual no longer keeps such a payment on an empty bill. Shown again, it offers whatever is still open.
- **Driving `shown()` by switching the Counter tab in a Compose test.** The ViewModel test calls `shown()` the way `LifecycleStartEffect` does. The tab switch itself is on Amogh's phone checklist.
- **Re-checking the session before the hold-to-talk fallback.** The fallback starts within the same press, milliseconds later, under the gate Manual's mic already passed.
- **`payment_used` after a 403 replay** (consent withdrawn between a save and its replay). The server answers 403 before the stored reply, so the row shows "the server did not take this bill", not "already on another bill". The wording for that case tells the owner to check the list first.
