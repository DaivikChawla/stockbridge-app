# p24c PR decision (review round 1)

Reviewers: Codex (`2026-12-07-p24c-pr-codex.md`), Gemini via agy (`2026-12-07-p24c-pr-gemini.md`).
Merge policy: only consent, money and minimal-data findings are P0 and must be fixed; the rest is listed.

## Fixed
- **P0 money (Codex):** a Simulated alert could close a real basket outside demo mode. The server now refuses
  Simulated payments outside demo mode on `/payments/notification` and `/sales` (422 `demo_only`), with a test.
  The demo-line path itself keeps every consent check (both reviewers agree).
- StrikeRewrite: strike and rewrite now start together, so the true figure is never hidden (both, P1/P2); keyed by
  customer so a new ledger never "corrects" the last one (Gemini P1).
- Bill detail: the shared bounds wrap the amount only, not the weighted row (Gemini P1).
- Reduced motion: the offer button rewrite and the heard lines show at once (Gemini P1).

## Listed, not fixed (P1/P2, non-P0 under the policy)
- A lost response to a demo send can, if the presenter sends the line again, make a second Simulated bill (new
  idempotency key per send). Demo mode only; no consent or real money.
- Demo-line fetches are not cancelled when demo mode flips quickly; not bound to the login.
- Bill detail loads from the server, so the forward shared transition of the amount shows only when the read beats the
  transition (it always shows on back). Seed the detail from the row later.
- Bottom-nav tab switches use the same horizontal slide as detail pushes; fade-only for peers would be calmer.
- "Simulate payment" stays in the Manual panel (it needs the alerts consent and, now, demo mode on the server).
