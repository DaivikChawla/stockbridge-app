# Task 32b PR (#80): diff review decision

**Reviewer.** Codex was still out of quota (reset 12 Dec, 02:48) and Gemini had given empty answers on this task, so a fresh general-purpose reviewer subagent read `git diff origin/main...HEAD -- android`. The coordinator authorised that fallback. Nothing was compiled locally; CI is the compiler.

## Taken
1. **Two new tests would fail.**
   - `CounterReducerTest`: the "earlier alert" case used a time before the payment. The test data was wrong, the code was right.
   - `AnswerChipsLayoutTest`: the label's tag sits under a selectable Surface that merges its semantics. The test now looks in the unmerged tree.
2. **The audio job's `close()`** now runs inside `runCatching`. A broken socket can no longer throw out of the job the socket owns, which was the A1 crash path.
3. **A hidden Manual kept its claim on a late alert.** This happened when Auto was chosen in Settings while the Counter tab's Manual sat behind another tab. Manual now lets go of a late alert whenever it is hidden, and takes it back when shown if nobody else did. The `toAuto` guess from the lifecycle is gone.
4. **Old refused rows.** Rows that failed before this change kept no body. They neither count as "could not be saved" nor show the Done row: only a refused bill that kept its items does.
5. **`SpeakOnce`** reads `onSpoken` through `rememberUpdatedState`.

## Also fixed
**CI hang.** The first run compiled everything, and spotless and lint passed, but a unit-test task then hung until GitHub's 30-minute limit cancelled the job, with no test named. Two changes:
- Each unit-test task now has an 8-minute limit and logs each test as it starts, with failures in full (`build-logic/.../UnitTests.kt`).
- `ManualPaymentTest`, the likeliest cause, uses `runBlocking`. Under `runTest` the repository's endless prune loop shared the test's virtual clock.

## Not taken, with the reason
- **The hand-off ranks above the next customer's flagged bill or waiting payment.** This is deliberate. The owner said Yes to that alert, and "Add items" is the one action left for it. A flagged bill is saved on the server, is listed in Bills as "Check the bill" and counts in "need you". It shows on the Counter again once the hand-off is done or dropped.
- **Ledger seams** where a scrolling sheet meets a fixed header (Bills, onboarding buttons). The lines restart at the sheet's edge. This is cosmetic, and lining them up would mean measuring the header's height on every frame. Amogh's checklist asks him to look at it.
- **The back arrow on the shop sign-in for a returning owner.** It goes to the language step, which saves nothing and lets them change the language. Kept.

## The coordinator's review of #80 (12 Dec)
**Blocking, fixed: the hand-off hid every later bill.** In the first version a late alert the owner had said yes to ranked above every outcome. Unless the owner tapped Add items, Auto showed only that card for every later customer, so a flagged bill's one tap and new questions never appeared.
- Hand-offs are now a list with their own card above the bill. `outcome` belongs to the bill again.
- The card lives until Manual saves the payment, the owner taps Drop it (and is told how to add the bill by hand), or another login signs in.
- A second Yes waits its turn on the card. In the first version it bounced back as the same question, again and again.
- In Manual, the alert question is no longer held back while a hand-off waits.

**Fixed:**
- **Hold to talk:** a release before the recognizer started was undone when it started. Now there is one engine per press, and a release that came first stops it from opening.
- **Money, offline:** a held payment that heard nothing for 30 s was never sent or queued. It now becomes a hand-off on the same card, and Manual saves it with its own items once online. It is deliberately not queued as a bare payment. The server pools words by a payment's arrival time, so a late payment could be matched with the next customer's words (task 21's rule for late alerts).
- **Checklist:** a step for withdrawing consent while listening; the restart afterwards is the task 31 rule.

**Listed, not fixed:**
- A sale row that failed before 32b has no Done.
- `paymentForManual()` has no age limit.
- The first CI hang's cause is not proven.
- The echo filter drops a customer who repeats three or more option names.

## Codex review of the full diff (12 Dec, `2026-12-12-p32b-pr-codex.md`)
Daivik's rule for the submission: fix only blockers about money, consent or crashes; everything else is a follow-up.

**Fixed:**
- **P0, money:** "Enter by hand" on the payment on screen could open Manual with an older hand-off instead, so that payment got the next customer's items. Both buttons now name their payment (`pickForManual`), and Manual takes that one. Test: `manualTakesThePaymentWhoseButtonOpenedIt`.
- **P0, consent:** a Start still waiting for the server survived a switch to Manual and back. Any mode change while a Start is checked now cancels that Start (`modeChanges`).
- **P1, money:** "Enter by hand" on a payment held offline could make a second bill for it. That button is hidden for a held payment, which reaches the hand-off card after its last retry.
- **P1, crash:** a failed preferences read in the counter's mode flow is caught, and the counter counts as Manual.

**Follow-ups, after selection:**
- An unverified alert answered more than 30 s later, with nothing else happening, is still posted. Its age should be checked just before the send. (Older behaviour, also on main.)
- Hold to talk: a consent withdrawn on another phone during a hold doesn't stop the fallback recognizer. The language-pack fallback should check consent again.
- A refused offline cash bill (no items in its body) isn't counted on the Counter, and isn't kept beyond Today.
- The Manual late-payment note blames a server outage for every hand-off.
