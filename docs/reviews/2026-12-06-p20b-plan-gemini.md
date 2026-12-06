# Gemini review: p20b-plan (2026-12-06 11:32)

**Question:** The piped text is a fix plan followed by the code it changes (Android Auto counter). Do not run any tools; answer from the piped text only. Consent before reading notifications and before opening the mic is a judged rule: be strict. Does each fix close its hole by construction? Any remaining path to read an alert or open the mic without a fresh server confirmation? Test gaps? Rank by severity, concise.

Here is a strict review of the plan against the piped code and [AGENTS.md](file:///Volumes/PARV/dev/stockbridge/stockbridge-app/AGENTS.md) / `playbook/CRITERIA.md` (note: the piped text has no line numbers, so citations use `File > symbol / code`).

---

### Summary Verdict
- **Item 1 (Alerts):** Closes the cached-grant hole **on arrival** by construction (`awaitAlertTicket` holds `StatusBarNotification` unread until `confirmNow` returns `Granted`). One edge case in `awaitAlertTicket` on sign-out/session-change needs explicit handling.
- **Item 2 (MicGate):** **Does not close all paths yet.** `MicGate` fixes the `Pause -> Resume` race during `Checking`, but routing `ACTION_RESUME` straight to `gate.open()` in `CounterService` leaves `stoppedByOwner`, `promote()`, `watchGates()`, and `consentTimer()` exposed.
- **Item 3 (Tickets / Retries):** Fixes session-crossover on `retryHeld`, `pairOffline`, and `answerUnverified`, but `retryHeld` still lacks a consent-revocation check while retrying, and `tickets` eviction could drop an unverified alert's ticket.
- **Item 4 (Parser):** Fixes the trailing `"available"` bug cleanly; check word boundaries.

---

### Findings by Severity

#### 1. [P0] `ACTION_RESUME` calling `gate.open()` bypasses `stoppedByOwner`, `promote()`, and `watchGates()`
- **Where:** `CounterService.kt` (`onStartCommand` > `ACTION_RESUME`, `ACTION_START`, `watchGates`) vs Plan §2.
- **Problem:** Currently `ACTION_START` guards on `repository.stoppedByOwner.value`, calls `promote()` (required for `FOREGROUND_SERVICE_TYPE_MICROPHONE`), and starts `watchGates()` only after `micStartBlocker` succeeds. `ACTION_RESUME` only checks `engine == null && repository.listen.value != ListenStatus.Off`. Simply changing `ACTION_RESUME` to call `gate.open()` lets a stale `ACTION_RESUME` intent (e.g., tapped from the notification just as `ACTION_STOP` runs) open the mic after `stoppedByOwner = true`, or open the mic without an active foreground service (`promote()`), or run without `watchGates()`.
- **Change:** In `CounterService.kt`, `ACTION_RESUME` must check `!repository.stoppedByOwner.value && gate.phase == Paused` (or `!= Off`) and ensure the service is foreground-promoted before calling `gate.open()`. Start `watchGates()` whenever `gate.open()` enters `Open` (or have `watchGates()` observe `gate.phase`).

#### 2. [P0] Removing `engine` breaks `consentTimer()` (silent no-op or compile break)
- **Where:** `CounterService.kt` (`consentTimer`: `if (engine == null) continue`) vs Plan §2 ("The `engine` job field goes").
- **Problem:** `consentTimer()` gates its 30 s server check on `if (engine == null) continue`. With `engine` removed, `consentTimer()` must check `gate.phase == MicGate.Phase.Open`, or it will stop checking live consent while listening.
- **Change:** Update `consentTimer()` to check `gate.phase == MicGate.Phase.Open` (or move the periodic check inside `MicGate`'s active `listen()` scope so it is tied to the same job lifecycle).

#### 3. [P0] `MicGate.open()` concurrent calls can launch two `listen()` sessions
- **Where:** Plan §2 (`MicGate.open()`).
- **Problem:** Plan states "`open()` launches one job... `pause()` and `close()` cancel that job", but does not specify what `open()` does if called while `phase` is already `Checking` or `Open` (e.g., rapid `ACTION_START` / `ACTION_RESUME` intents). Launching a new job without cancelling the prior one risks two concurrent `SpeechEngines` streams.
- **Change:** Make `MicGate.open()` idempotent if `Open`, or `job?.cancel()` (and await cleanup) before launching the new `Checking -> Open` job. Also ensure `MicGate.pause()` during `Checking` updates `CounterRepository.listen` to `ListenStatus.Paused` and updates the notification (`update(paused = true)`).

#### 4. [P0] `micVerified()` (used by `consentTimer()`) still hits `verify()`'s 30 s freshness cache
- **Where:** `CounterRepository.kt` (`micVerified`, `verify`: `if (last != null && now - last <= CONSENT_FRESH_MS && held) return true`) and `CounterService.kt` (`CONSENT_CHECK_MS = 30_000L`).
- **Problem:** `micStartBlocker` moves to `confirmNow`, which is good. However, if `confirmNow` still writes `verifiedAt[key]`—or if `CONSENT_CHECK_MS` (30 s) fires at `<= 30_000 ms` after the last write—`micVerified()` will hit the `CONSENT_FRESH_MS` (30 s) shortcut and skip the server check on the first timer tick. (Note: `pairOffline()` also calls `verify(..., MICROPHONE)` intentionally for offline grace; keep `verify` only if needed for offline grace, not for `micVerified()`.)
- **Change:** Have `micVerified()` do a fresh server read (or `confirmNow` / `ConfirmResult` with an explicit grace policy if intended for mid-stream blips), and do not share `CONSENT_FRESH_MS` with `micStartBlocker` / `confirmNow`.

#### 5. [P0] `retryHeld()` does not check consent before retrying `api.payment()`
- **Where:** `CounterRepository.kt` (`retryHeld`) vs Plan §3.
- **Problem:** Plan §3 adds `still(ticket)` before and after each `api.payment(body, key)` call in `retryHeld`. `still(ticket)` only checks `userId`, `baseUrl`, and `shopId`—not `notification_access` consent. If the owner revokes consent during the 30 s retry window, `retryHeld` keeps retrying the payment post.
- **Change:** In `retryHeld`, abort if `!consents.state.value.let { it.shopId == shop && it.isLive(ConsentKind.NOTIFICATION_ACCESS) }` (or re-check consent on each retry), in addition to `still(ticket)`. Also guard `loadShelf(shop)` on `still(ticket)` after `api.payment` returns `Ok`.

#### 6. [P1] `awaitAlertTicket` must not emit `AlertUnchecked` on sign-out or session change
- **Where:** Plan §1 (`awaitAlertTicket(postedAt)`).
- **Problem:** Plan says `Refused` (server said off or session changed) drops at once with no problem line, while `Unconfirmed` loops for 30 s then shows `AlertUnchecked`. If `tokens.current()` becomes null or `still(ticket)` becomes false *during* the 5 s retry loop, `awaitAlertTicket` must exit immediately as `Refused` (no `AlertUnchecked` banner).
- **Change:** Check `still(ticket)` on every iteration of `awaitAlertTicket` and return `null` without dispatching `AlertUnchecked` if the session/shop changed or signed out.

#### 7. [P1] Bounded `tickets` map could evict a waiting unverified alert's ticket
- **Where:** Plan §3 (`tickets: LinkedHashMap<hash, AlertTicket>`, bounded like `recent`) vs `CounterRepository.kt` (`onAlert`, `waitingToAsk`, `answerUnverified`).
- **Problem:** If enough verified alerts arrive to evict an older entry from `tickets` while an unverified alert is still on screen or queued in `waitingToAsk`, `answerUnverified(true)` will not find its original ticket and will silently drop a valid owner-confirmed payment.
- **Change:** Store `ticket: AlertTicket` directly on `UnverifiedPayment` (or keep it referenced alongside `waitingToAsk` / `mutable.value.unverified`) rather than relying solely on the bounded `tickets` map.

#### 8. [P1] Concurrent `awaitAlertTicket` polling for updated notifications & `UpiParser` boundary
- **Where:** `PaymentAlertListener.kt` (`onNotificationPosted`) and Plan §4 (`UpiParser`).
- **Problem:**
  1. When `confirmNow` is `Unconfirmed`, `onNotificationPosted` holds `sbn` and polls every 5 s. If the UPI app updates the same notification (`sbn.key`), a second coroutine starts polling concurrently.
  2. In Plan §4, truncating at `"available"` without word-boundary matching could mis-handle substrings (e.g., `"unavailable"`).
- **Change:**
  1. Deduplicate or cancel-previous in-flight `awaitAlertTicket` work per `sbn.key` (before reading `extras`).
  2. Ensure the balance-keyword truncation in `UpiParser` uses word boundaries (`\b`).

---

### Test Gaps
1. **Item 1:** Add a test where the session changes or signs out *mid-wait* inside `awaitAlertTicket` and verify it drops immediately **without** emitting `CounterProblem.AlertUnchecked`.
2. **Item 2:** Add tests for:
   - `ACTION_STOP` (`stoppedByOwner = true`) followed by `ACTION_RESUME` never opening the mic.
   - `open()` called twice while `Checking` or `Open` only starting one `listen()` session.
   - `consentTimer()` still firing when `MicGate` is `Open` and not when `Paused`.
3. **Item 3:** Add tests for:
   - `pairOffline()` dropping when the held payment's `AlertTicket` no longer holds (Plan §3 changes `pairOffline`, but no test is listed for it).
   - `answerUnverified(true)` when `confirmNow` returns `Unconfirmed` (emits `AlertUnchecked`, does not post) vs `Refused` (drops silently).
   - `retryHeld()` stopping if `notification_access` consent is revoked mid-window.
