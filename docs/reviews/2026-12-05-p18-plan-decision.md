# p18 plan decision (5 Dec 2026)

Reviews: `2026-12-05-p18-plan-codex.md` (Codex) and `2026-12-05-p18-plan-reviewer.md` (fresh subagent; Gemini via `agy -p` gave no output twice because headless mode auto-denies its tool permission, so the runner fallback was used). This replaces human plan approval under autopilot (ADR-022).

## Both raised (taken)
- **Outbox rows bound to their session.** Each row stores the server URL, the user id and the scope (shop or route) it was made under, and keeps its body and `Idempotency-Key`. The sender drains only rows that match the signed-in session. Test: an account switch leaves the other user's rows alone; a lost response retried with the same key.
- **HiltWorkerFactory:** the default WorkManager initializer is removed in both manifests.
- **Reconcile (section 5.4):** first connect and `resync` both run a snapshot step while live frames queue; the cursor (keyed by server, user and stream) moves only after the handler applies an event or a snapshot. `demo.reset` clears the cursor and cache, then snapshots. 4400 stops with a visible error; 4408 retries with backoff and is shown. Snapshot endpoints with `as_of_seq` belong to the screen prompts (inbox 22, route 25); p18 ships the mechanism and the handler interface.
- **Prove the Gradle combination first:** a spike build with Hilt, Room and a HiltWorker through KSP before the rest. KSP is declared once.
- **Trim:** components limited to what the first screens need (button, stamp, red hand, amount, status and fate tags, Simulated tag, answer chips, empty/loading/error, wordmark); strike-and-rewrite, ledger rules and the chit tear edge move to the screen prompts that use them. One multipreview annotation. Coil, MapLibre and FCM stay catalog-only.

## One reviewer only (judged)
- **`demo` build type** (subagent): taken. Release-like (R8, not debuggable), debug-signed so it installs, and includes the debug menu so the S24 demo runs smooth with the Simulated controls. CI still builds debug; the demo build is checked locally.
- **Flush the outbox in-process** when the network returns or the stream goes live, with WorkManager as the backstop; other 4xx are final (subagent): taken.
- **MissingTranslation as a warning** (subagent): taken; ADR-020 makes Hindi optional. We still ship Hindi for every p18 string. A CI grep blocks string literals in `Text(`.
- **Network monitor and process-lifecycle stop/resume of the stream** (subagent): taken; small and needed for journey i.
- **Drop `isReturnDefaultValues`, drop `room-ktx`, Java 17 everywhere** (subagent): taken. Java 17 is the bytecode target; Gradle runs on the JDK 21 in CI.
- **Key the token store by shop for phone 2's two sessions** (subagent): deferred to the demo shop picker (prompt 31). Outbox rows and cursors already carry their scope, so the second session can be added without a migration.
- **Book the S24 and a reachable backend for the acceptance check** (Codex): taken as HUMAN items. This machine has no `backend/.env` and no Postgres, so the live WebSocket check runs only against a MockWebServer WebSocket here.
- **Codex: the metadata reason for KGP 2.4 is overstated** (Ktor and Dagger use 2.3 metadata). Accepted; serialization 1.13 and Coil 3.6 (2.4 metadata) are the real reason. ADR-023 says so.

## Rejected
- Cutting the baseline profile module: it configured cleanly with AGP 9.5.3 on the first try and costs nothing at build time. Generating the profile needs a device; it is listed as a follow-up on the S24.
