# Task 23 PR review: decision (2026-12-07)

Two rounds, the most the brief allows. The reviews are in `2026-12-07-p23-pr-r1-{codex,gemini}.md` and `2026-12-07-p23-pr-r2-{codex,gemini}.md`.

## Found on the emulator before the review (fixed)
- **Owner checks used the wrong role string.** The session stores the role enum's name (`SHOP_OWNER`). Reorder, the report, the alert worker and the stock check compared it with `shop_owner`, so Reorder told the owner "Only the owner orders stock". All checks now compare without case. A regression test covers both forms.
- **The alert link reopened a saved item screen.** Stock is a top-level tab, and `restoreState` brought back the item on top. The link now opens the Stock list itself. The filter lives in the singleton repository, so the screen being popped can't consume it.

## Round 1: taken
| Finding | Source | Fix |
|---|---|---|
| The expiry worker could not be created: no androidx Hilt compiler in `feature:stock` | Codex | Added `ksp(libs.androidx.hilt.compiler)`. On the emulator the worker ran (`Worker result SUCCESS`) and posted "1 item needs you this week: Bread". Tapping it opened Stock on Expiring. |
| The server took any override at or above the overage | Codex | A positive overage must equal `over_budget_accepted_paise` (the plan's "exact" rule). Test added for `over + 1`. |
| A retry after a lost answer used a new key; `already_sent` opened a fresh order | Codex | The same order keeps its key. `already_sent` shows the sent receipt. |
| Steppers stayed live while sending | Gemini | Locked while `sending`. |
| "Got paid" dropped paise; ₹0 could be saved | Codex, Gemini | Amounts take up to 2 paise digits, and 0 is refused. Prefill shows the exact balance. Tests added. |
| A dismissed voice entry kept its read-back running | Codex, Gemini | The parse job is cancelled on dismiss, a new press, or a new result. |
| A count could move to another batch on reload | Codex | The count is bound to its lot (`countedFor`). Test added. |
| The stock check spun forever when the first load failed | Gemini | Error state with Retry. |
| Khata and Reorder stuck on Loading with no shop in the session | Gemini | They show the not-ours or owner-only state. |
| The offer card showed the shelf count as the offer's size | Codex | No number; the offer screen has the real quantity (never invent numbers). |
| A bill edited down read as "Paid" | Codex | It now reads "Bill changed" (English and Hindi). Test added. |
| The share file was always the same name | Codex | Each share gets a fresh file name, and older cards are removed. |

## Round 1: deferred to task 24 (P1)
- **A new shop with no sales history gets no fate, so it gets no alert** (Codex). This is the plan's rule: no invented fates. The alert needs wording for "unknown demand" before it can include these.
- **A report week with zero bills hides savings** (Codex).
- **A stale token for the same shop can update the stock cache** (Gemini). This is narrow: signing out clears the session first.

## Round 2: taken (Codex; Gemini found nothing)
- **P0: the batch can change between render and tap.** The stepper and Save now carry the lot id on screen. The view model ignores a tap for a lot that is no longer current.
- **P0: backing out after a lost answer could lead to a second order.** On open, Reorder shows the receipt when this van day's order is already `sent`. It never makes a fresh suggestion over it.
- **P1:**
  - the prefill is formatted with `Locale.ROOT`;
  - a typed save also cancels a read-back;
  - the contract's description of `over_budget_accepted_paise` now says "equals", and the clients are regenerated.

## Round 2: deferred (P1, listed in the PR for task 24)
- **The receipt lookup after `already_sent` can fail.** It then shows the "stale" message and Send stays on. The server still refuses a second send of that suggestion.
- **Deleting older share files can break a share the receiving app hasn't opened yet.** A retention window is better. Today the card is one small PNG.

Gates after both rounds:
- backend: ruff clean, 363 passed;
- Android: spotlessCheck, lint, testDebugUnitTest (276 tests) and assembleDebug all green;
- web: lint, typecheck, 52 tests and build all green.

## Parent's Codex check of #72 (`2026-12-07-2026-12-07-p23-parent-codex.md`): one bounded round
| Item | Fix |
|---|---|
| 1. Double reorder after a lost send | **Server:** a send is refused (409 `already_sent`, naming the sent order) when the shop already has a sent order for that van day. The check runs under the shop row lock that every send takes, so two sends can't both pass. No migration: the lock already serializes sends for a shop, and a partial unique index would need 0009 on shared Supabase for no extra safety. **App:** Reorder always reads the list first. A van day's sent order opens as its receipt, ahead of any open suggestion. A failed list read never makes a fresh suggestion. `already_sent` loads the receipt the server names. Tests: `test_one_sent_order_per_shop_and_van_day`, `ReorderRecoveryTest` (2). `test_agent_books` now expects `already_sent` for a second same-day order; over-budget refusal keeps its own test. |
| 3. An owner's late read in a café helper's view | `StockRepository.refresh` is bound to the session that started it (token, user, role). A late answer after a sign-out and new sign-in is dropped, even for the same shop. Test: `anOwnersLateReadNeverLandsInTheHelpersView`. I checked that it fails without the fix. |
| 4. Simulated UPI unlabelled in the report | `WeeklyReportOut.simulated` is true when any bill in the week was paid by simulated UPI. The card, which is also the shared PNG, shows "Simulated UPI payments" next to "Synthetic demo data" (string resources, English and Hindi). Tests: backend `test_weekly_report_is_marked_simulated_when_any_bill_was_simulated_upi`, Android `theCardCarriesEachLabelItsDataCallsFor`. |
| 2. Khata replay after the 7-day idempotency expiry | **Task 24:** a durable mutation id on the khata entry, with a per-shop unique constraint (migration). |

### Codex re-check of a0a1e55..HEAD (`2026-12-07-p23-parent-recheck-codex.md`): no P0. Three P1s go to task 24.
- **Stock refresh:** move the session check inside the atomic `held.update`; StockState would carry the user id. This closes a window between the check and the publish.
- **Reorder:** add a shop-scoped lookup of the sent order by id and by van day, independent of the 20-row list.
- **Reorder:** a receipt should win only when its `for_on` is the van day the server is suggesting for.
