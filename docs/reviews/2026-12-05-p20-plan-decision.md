# p20 plan review decision

**Reviewers:** Codex (`2026-12-05-p20-plan-codex.md`) and a fresh general-purpose reviewer subagent (its report is summarised here). agy headless has no tool permission on this machine, so it was not used. Both reviewers asked for changes; they agree on the two biggest ones.

## Taken
1. **No offline replay of heard lines and payments (both, blocker).** The server stamps both on arrival and matches within its own 120 s / 30 s windows, so a replay after an outage could join two customers into one bill.
   - Online: the server matches, as built in prompt 14 (`/counter/heard`, `/payments/notification`).
   - Offline: the phone pairs them. When a payment arrives and words are held, one `OutboxKind.Sale` row goes to `POST /sales` with `text`, `paid_paise`, `payment_source: upi`, `upi_app`, `notification_hash` and `client_created_at`. The server runs the same checksum. No new outbox kinds.
   - Unpaired words stay in memory only and are dropped after 120 s. A payment with nothing heard while offline waits in memory for words or Manual.
   - Retention: a sent row's body (which holds heard words) is blanked once the server has it.
2. **One idempotency key from the first try through the outbox (reviewer).** `Outbox.enqueue` takes an optional key. A replayed answer that gets 409 `not_waiting` or `payment_used` counts as already done, and the sale is read again. 409 `route_changed` retries instead of failing.
3. **Consent before reading any extra (both).** Order in the listener: package allow-list → signed-in session → live `notification_access` consent (one refresh if not loaded; unknown or offline means dropped) → only then the extras. Parsing happens in the callback; only app, paise, `postTime` and the digest leave it. `UpiAlert.toString()` hides the text. Alerts older than 2 minutes are dropped; recent digests are kept in memory to skip re-posts. `posted_at` is `sbn.postTime`. NBSP and narrow NBSP are normalised. The listener tracks connected/disconnected and asks for a rebind.
4. **Only a verified shape may close a bill on its own (Codex).** Google Pay's captured shape is verified. A PhonePe, Paytm or BHIM credit is shown to the owner first ("₹240 received on PhonePe? Yes / No"); Yes posts it. They switch to verified when their S24 captures are in the fixtures.
5. **The reducer follows the server (both).** Sales keyed by id. A pack answer can bring another question or a flag. Baskets are drawn only when every other line has one pack; otherwise the question shows as answer chips. `HeardOut.sale`, `sale.updated` and `sale.needs_answer` are applied.
6. **The PAID stamp lands only when the server says saved (both).** A tap on a basket shows the chosen morph and "Wrong one? Reopen" for 4 s, then sends. The pending answer is sent at once if the screen stops, the view model clears or a new payment arrives. If the process dies in the window, the sale stays `needs_answer` on the server and is asked again (safe).
7. **Doesn't add up (Codex).** A flagged sale already owns its payment, so Manual can't make a replacement (409 `payment_used`). The choices are "Fix it in Bills" (prompt 21 edits flagged bills) and "Switch to Manual". Cash is offered only for words with no payment (`POST /counter/close`).
8. **Paid, nothing heard (reviewer).** A local 30 s timer matches the server's window; then Manual is offered with the `payment_id`.
9. **Foreground service (both).** Started only from the resumed Counter screen. `startForeground` with the microphone type first, then the gates; `SecurityException` and `ForegroundServiceStartNotAllowedException` are caught. `START_NOT_STICKY`. Pause releases the mic and the socket but keeps the service; Stop ends it. `POST_NOTIFICATIONS` is asked with a one-line reason; Pause and Stop are always on the screen too.
10. **SpeechRecognizer (both).** `<queries>` for `RecognitionService`. Created and called on the main thread. On-device when available, else the system recognizer, and the screen says which. Bounded backoff on errors; busy, language-unavailable and too-many-requests handled. `utterance_id` made once per final and kept for retries. A debug probe shows the recognizer, on-device yes/no and the locale.
11. **Sarvam path (Codex).** PCM only after `ready: sarvam`; `ready: device` switches to the device engine even without a `fallback`. `items.parsed` is the commit. PCM is never replayed.
12. **Privacy (reviewer).** No transcript, partial, notification text or notification key is logged.
13. **Shelf counts** re-read `/lots` after a save.

## Not taken
- **Defer the Sarvam engine (reviewer).** The prompt asks for both engines behind one interface, so it stays. It is built last and kept small; its live check is an S24 item.
- **`EXTRA_SEGMENTED_SESSION` instead of restarting the recognizer (reviewer).** Not testable on the emulator (no on-device recognizer, no mic). The restart loop with backoff is built; whether the start chime bothers the counter is an S24 check, with segmented sessions as the follow-up.
- **"Mark cash" on a payment that doesn't add up (prompt text).** A UPI payment can't be cash. Cash stays for words with no payment.

## Still for the S24 (HUMAN)
Real spoken sale plus a real UPI payment under 3 s; screen-off survival on One UI (and the battery "Unrestricted" hint); the recognizer chime; PhonePe, Paytm and BHIM captures; haptics; 120 Hz on the demo build.
