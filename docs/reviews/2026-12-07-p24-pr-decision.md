# PR decision: task 24 (#74), 7 Dec

Reviews: `2026-12-07-p24-pr-codex.md` (Codex; its wrapper hung after the answer was saved and was stopped) and `2026-12-07-p24-pr-gemini.md` (Gemini via agy, diff on stdin). **Neither found a P0.** One round.

## Fixed
- **`typed` in the `/sales` digest (Codex P1 4).** Left out of the digest when false, so an outbox retry written before this change keeps its digest. The 40 bill and counter tests pass.
- **Claims on every counter update (Codex P2 5).** `HeardApplied` filters claimed lines as well, not only `CounterLoaded`.
- **Receipt recovery (Codex P2 8, Gemini P2 5).** A failed lookup by van day keeps the "already sent" state instead of reloading into a sendable order. The receipt is matched by its exact id.
- **`confirmLiveAs` (Gemini P1 3).** It no longer has a default body, so every implementation sends the read as the captured session; the test doubles say so explicitly.

## Not fixed (listed in the PR as left, with reasons)
- **Gemini P1 1 (regenerate the contract).** Already done: the review saw a diff with the generated files left out. `gen-api-clients.sh --check` is clean.
- **Codex P1 2 and Gemini P1 2 (`typed` trusts the client).** This applies only with `DEMO_MODE` on, only on a Simulated bill with no real app or payment id. It narrows the earlier rule, which exempted any such text. A server-owned fixture path is the real fix; left for task 31.
- **Codex P1 1 (device recognizer restarts after a same-shop login change).** Pre-existing. It needs the device engine bound to the ticket the way Sarvam is now. Left for task 31.
- **Codex P1 3 (payment POST and the Manual outbox insert as the captured login).** These are the remaining calls of the same class this PR began; the outbox takes the session at enqueue. Left for task 31.
- **Codex P2 6 (sign-out window between the clear and the token clear).** Narrow. The push path checks `sameLogin` under the notifier lock. Left.
- **Codex P2 7 (the giver's `lot_id` to the receiver).** Already known (c4 note, plan decision). Left.
- **Gemini P2 6, 7 and 8.** The deadline computed in composition (it is re-read on the next state change), the code keys held in memory only (process death is rare at a door), and a claim left after a failed read (harmless: the line ids never come back). Accepted as they are.
