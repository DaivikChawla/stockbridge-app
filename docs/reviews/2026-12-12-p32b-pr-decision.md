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
