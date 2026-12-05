# p18 Android foundation: PR review decision (5 Dec)

**Reviewers.**
- Codex: `2026-12-05-p18-pr-codex.md`. It ran read-only, so it could not run Gradle itself.
- A fresh general-purpose reviewer subagent, used in place of Gemini. `agy -p` (Antigravity headless) auto-denies its own tool permission on this machine and returned nothing for the plan review too. Permission settings were not changed; that is the user's call.

**Taken (fixed in this PR).**

| Finding | Source | Fix |
|---|---|---|
| An outbox row can go out under another account's token after a mid-drain account switch | both | `OutboxTransport.send(row, session)` sets the bearer of the session the drain checked; the drain stops if the current session changes. Test `anotherAccountSigningInStopsTheDrain`. |
| The cursor can pass events nothing applied (replay-0 SharedFlow) | both | New `EventApplier` Hilt set: every applier writes the event before `onEvent` returns and the cursor moves. `events` is now only a live hint. Screens register appliers in 22 and 25. |
| Malformed or new-type events were skipped, and a later ping moved the cursor past them | Codex | `ServerFrame.Undecodable(seq)` triggers a snapshot at that seq. Test added. |
| The WorkManager backstop could miss a row saved just before process death; `KEEP` could drop a request | both | `enqueue` schedules the worker with the row (`APPEND_OR_REPLACE`); start-up `flushNow` reconciles. |
| `WorkManager.getInstance` ran during Hilt field injection (field-order fragile) | reviewer | WorkManager is looked up lazily. |
| Sign-out events had no consumer, so a 401 or 4401 looped | both | `RealtimeRepository` clears the token store on any sign-out event. |
| A server switch left the stream and outbox on the old server; OTP request and verify could hit different servers | Codex | Sign-in is pinned to one server for both steps; changing environment or the local URL ends a session from another server and reconnects. |
| Release started on the emulator URL even with Azure configured | Codex | The default environment is Azure when the build has an Azure URL. |
| A hung snapshot stalled the stream; queue unbounded; reset left "Connecting" | Codex | 30 s snapshot timeout (drop and retry, test added), bounded frame buffer (512), Live restored after `demo.reset` (test asserts it). |
| 4001 and 1013 looped with no backoff | reviewer | One immediate retry, then backoff until the stream goes live. Test added. |
| Network return didn't cut the backoff wait | reviewer | `EventStream.retryNow()` is called when the network returns. |
| `stop()` then `start()`: the old run could overwrite the new state with Idle | reviewer | Run generation: only the latest run resets the state. |
| `NET_CAPABILITY_VALIDATED` shows Offline on a LAN or hotspot with no internet | reviewer | Uses `NET_CAPABILITY_INTERNET`. |
| Wall-clock watchdog | reviewer | Monotonic clock. |
| A socket's internal `CancellationException` ended the run silently | reviewer | `ensureActive()`, then treated as a drop. |
| `BadHandshake` showed "Not signed in" | both | Its own error tag: "Can't connect. Update the app". |
| An empty app locale showed English selected while the app followed a Hindi phone | Codex | Falls back to the phone's language. |
| The debug form missed IME insets, and had no preview | Codex | `consumeWindowInsets` and `imePadding`; added a `@StockbridgePreviews` of its sections. |
| Answer chips didn't wrap at 200% font | reviewer | `FlowRow`. |

**Found by us on the emulator.**
- The REFUSED stamp wrapped onto three lines, and rotated stamps overlapped. Stamps are now single-line and reserve their rotated bounds. Verified in preview renders: light, Hindi and 200% font.
- The launcher mark was clipped by the circle mask. It is scaled from 0.42 to 0.30, so it sits inside the 66 dp safe zone. `design/brand/app-icons/*.svg` still use 0.42 and should follow. Device re-check pending.

**Not taken, and why.**
- *Demo build allows cleartext* (Codex P2.8): kept on purpose. The stage fallback is a laptop server on the venue LAN over HTTP (ARCHITECTURE section 7). Release stays HTTPS-only. Revisit when the Azure URL is final.
- *Honour `Retry-After` and per-kind retry eligibility* (Codex P2.6): no backend endpoint sends `Retry-After` yet. The worker's exponential backoff covers it. Left for prompt 22 when real writes exist.
- *Keystore I/O failures as recoverable sign-in states* (Codex P2.6): `KeystoreTokenStore.current()` already returns null on a decrypt failure, which shows sign-in.
- *Snapshot loaders report `as_of_seq`* (Codex P2.5): the snapshot endpoints arrive in 22 and 25. The interface can grow then.
- *Outbox pending count and cache table not scoped to the session* (reviewer, low): one session per app today. Prompt 31 (two shop sessions on phone 2) scopes them. The rows already carry server, user and scope.
- *Log handler exceptions to the event log* (reviewer, low): deferred to 22, when real handlers exist.
- *CI grep misses `text = "..."` and literal content descriptions* (reviewer, low): lint's `HardcodedText` does not see Compose. The grep covers the common case; a custom lint rule would be the real fix.
- *Raw dp in components* (reviewer, low): the stamp stroke, tag icon size and wordmark height are component-internal sizes, not spacing. They stay named constants inside their components.

**Result.** No blocking issue remains. Gates re-run green after the fixes (33 unit tests, lint 0 errors, both debug and demo variants assemble).
