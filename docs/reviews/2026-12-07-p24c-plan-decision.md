# p24c plan decision

Reviewers: Codex (`docs/reviews/2026-12-07-p24c-plan-codex.md`) and Gemini via agy (`...-gemini.md`; the first agy run
was refused a tool permission in headless mode, the second run reviewed the plan text only).

## Taken
- **Cash demo line** (both, P0/P1): the panel offers only lines with a story amount (`paid_paise` set). A demo bill is
  always a Simulated UPI bill; the cash line is not shown.
- **Shared scopes per destination** (Gemini P0, Codex P1): every shop destination goes through one `screen<T>` helper
  that provides its `AnimatedContentScope`; `sharedPaper()` is a no-op when either scope is missing (previews, deep
  link) or with reduced motion. Keys are namespaced (`bill/`, `offer/`, `item/`). `sharedBounds`, not
  `sharedElement`, for size changes.
- **Predictive back** (Codex P1): `predictivePopEnterTransition` / `predictivePopExitTransition` set explicitly; all
  four transitions are `None` under reduced motion; specs read from `MaterialTheme.motionScheme` in composition.
- **Demo lines cleared when demo mode turns off** (Gemini P1).
- **Send once** (Codex P1): the panel clears the chosen line on Send, so the button disables at once; each send has one
  idempotency key.
- **Profile journey** (both P2/P1): the startup profile stays its own collector; an extra journey only if a signed-in
  emulator is available, recorded with `includeInStartupProfile = false`.

## Not taken (listed in the PR)
- Codex P1 "bind the demo-line list and send to the captured login": a demo-mode-only Simulated bill with a
  server-owned line; no consent, money or personal data is at stake under the parent's merge policy (P2).
- Codex P0 "the demo backend shares real shop data": operational, not code. Demo mode is a seeded demo server; noted for
  the rehearsal checklist.
- Gemini P2 scope guard: agreed; the order is demo panel, polish, baseline profile, then top 10.
