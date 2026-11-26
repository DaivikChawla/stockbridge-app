# Decision: p12 PR review (2026-11-27)

**Reviewed:** PR #38, the prompt 12 diff (generated files left out).
**Reviewers:** Codex CLI ([codex](2026-11-27-p12-pr-codex.md)), Antigravity CLI ([gemini](2026-11-27-p12-pr-gemini.md)) and a fresh Claude subagent, all with the same question: correctness and security bugs, tenancy and privacy leaks, auth, transactions and locking, migrations, and what would break prompt 13.

**Tooling note:** `agy` needed a second run: headless mode denied its shell tool, so it was told to read files only (as in p03). The subagent tested its claims against the local test database.

## More than one reviewer (acted on)
| Point | From | Change |
|---|---|---|
| Two retries with the same Idempotency-Key could both run, or the second got a wrong 409 | Codex, Gemini | The stored response is re-read after the route row lock; the second retry gets the first's response. Test: two concurrent retries, one stock count |
| Stock count read the lot from the identity map, not the locked row (confirmed: a lost update) | Gemini, subagent | `populate_existing` on every locked select (route, lot, routes in reset, `persist_lots`) |
| Sales "newest first" broken for seeded rows (UUIDv5 ids) | Gemini, subagent | Order by `(client_created_at, id)`; the cursor must be a sale of the same shop (else 422, the same for a random id). Same for stock counts. Test walks every page |
| `/auth/otp/verify` not throttled | Gemini, subagent | 5 wrong codes per phone per 10 min → 429; idle phones pruned; `DEMO_OTP` documented for any public server |
| Consent changes emit no events | Codex, Gemini | Grant and revoke go through `route_write` and emit `consent.changed` (status only) |

## One reviewer only
| Point | From | Decision |
|---|---|---|
| Revoked `data_use` still feeds the twin | Codex | Accepted: shops without a live `data_use` consent are left out of the twin (no rates, no lots, no offers). Test |
| A helper can record consent for the owner without the owner's own login | Codex | Kept by design: journey h (ARCHITECTURE §10) has the JanAI Café helper record the owner's consent with the owner present; the row names both, the audit names both, and only the owner can revoke |
| Moves and documents don't tie item and shop to their lot | Codex | Deferred to prompt 15, which writes those rows: validate under the route lock there |
| Events published after the lock is released can go out of order | Gemini | Accepted: `publish` runs under the route lock after commit; it must only enqueue (noted for p13) |
| 404 bodies differ by entity ("No such shop" vs "No such sale") | Gemini | Accepted: every 404 is the same body |
| Shop updates emit no event | Gemini | Deferred to p13 with the projections; the twin is reloaded per cycle |
| A blank `helper_org` makes a café helper a counter helper (bill access) | Gemini | Accepted: `helper_org` is trimmed and must be 2+ characters when given. An explicit helper kind is left for the Android onboarding (p18) |
| Scope deletes rely on the guard, which covered selects only | Gemini | Accepted: explicit tenant filter on the deletes, and the guard now covers ORM UPDATE and DELETE too |
| New tables in later migrations need RLS too | Gemini | Noted in `backend/README.md` |
| `"role": null` → 500; `"disabled": null` re-enables a user | subagent | Accepted: explicit nulls are 422. Test |
| Requests queued on a route lock hold a pooled connection | subagent | Accepted: the read transaction is committed before waiting on the lock |
| Import doesn't re-check the shop's route inside the lock | subagent | Accepted: same check as the stock count (409 `route_changed`) |
| A device clock running ahead beats the stale-count check | subagent | Accepted: counts observed more than 5 minutes in the future are flagged |
| Demo reset wipes the audit and consent history | subagent | Kept: the reset replaces the synthetic demo users, and audit rows reference them; the reset itself is audited. Revisit if real tenants ever get a reset |
| Demo mode is the only sign-in | subagent | Known for the prototype (OTP is simulated by the brief). Throttling and a custom `DEMO_OTP` reduce the risk; a real SMS provider is out of scope |
