# p48 Counter buttons: plan (14 Dec 2026)

**Problem (Daivik, S24 test):** in Manual mode the bill's "Clear" control reads as small black text, not a button.
`ButtonKind.Text` in `StockbridgeButton` renders a bare M3 `TextButton`; its content colour is the theme primary,
which on the paper theme is ink, with no fill, border or other cue. The counter uses this kind for actions that change
or discard the owner's work.

## Changes (Android only)
1. **Counter actions become `ButtonKind.Outlined`** (card fill, ink outline, 12 dp shape that squares on press):
   - Manual: Clear bill (`ManualScreen.kt` BillLines), Change (cash step).
   - Auto: Stop (listening and paused), Next customer (saved, waiting-expired, queued), drop handoff.
   - Shared: Undo in `UndoLine` (`OneTap.kt`).
   No leading icon: `StockbridgeButton` has no icon slot, and adding one is not needed for the fix.
2. **Clear bill moves** from the "Bill" heading row to below the bill (after the total), aligned to the end. It sits
   nearer the thumb and can never squeeze the heading at 200% font. It still only shows when the draft is not empty.
   Label "Clear" becomes "Clear bill" (`values`), "बिल हटाएँ" (`values-hi`).
3. **The Text kind gets one affordance, in `StockbridgeButton` only:** the label is underlined (the ledger's way of
   marking a word to act on) and set in `labelLargeEmphasized` (700; `labelLarge` is already 600). Colour stays the
   theme's ink (primary): carbon is reserved for claim drafts and munim red for the agent's voice, so neither is
   overloaded. Disabled keeps M3's faded colour. The remaining ~28 Text call sites (dialog Cancel, Retry, Later,
   Listen, hint dismiss, Allow, Type amount, debug) are low-stakes secondary actions; an underlined ink label suits
   each.
4. **Behaviour unchanged.** Clear has no undo today and the counter feature has no snackbar pattern, so per the task
   no undo snackbar is added. The bill is rebuilt with a few taps.
5. **Previews:** `ManualTilesPreview` already shows a bill with items under `@StockbridgePreviews` (light, dark, Hindi,
   Hindi dark, 200%); it now shows the outlined Clear bill. Add a cash-step preview check (exists: `ManualCashPreview`
   shows Change). No test asserts the old "Clear" label (grep), so no test change is needed; add a unit/UI test that
   the Clear bill button empties the bill in `ManualScreenTest` (Robolectric Compose test already in place).

## Gates
No Android SDK on this Mac: CI (`.github/workflows/android.yml`) runs `spotlessCheck lint testDebugUnitTest
assembleDebug`. Device screenshots are a HUMAN item on the S24 after merge.
