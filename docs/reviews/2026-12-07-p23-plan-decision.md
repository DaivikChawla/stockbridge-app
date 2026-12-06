# p23 plan: review decision (autopilot, replaces human plan approval)

Reviews: `2026-12-07-p23-plan-codex.md` (Codex, read the repo), `2026-12-07-p23-plan-gemini.md` (Gemini through
`agy`; the first run tried a tool and headless mode refused it, so the second run got the plan plus the code excerpts
on stdin and was told not to use tools).

## Both raised (taken)
- **The budget override must be exact.** Codex: a queued `over_budget_ok=true` could replay after the budget changed
  and authorise more than the dialog showed. Gemini: the overage must be computed under the lock, not from a stale
  read. **Change:** `ReorderSend.over_budget_accepted_paise` (default 0) is the overage the owner saw and accepted in
  the dialog. The send locks the shop row, computes the overage now, and refuses 409 `over_budget` unless the overage
  is at most what was accepted. The quantities are in the body, so the order itself is fixed. `budget_left_paise` is
  rewritten at send time to what the order was checked against, so `over_budget_paise` is true on every read.
  **Reorder does not go through the outbox**: an order is a money step and must be sent while the owner sees the
  live budget. No network: the edited quantities stay on the screen with "Couldn't send. Your order is kept here; send
  it again when you're online."
- **Stock fates must agree with the agent.** Unsold is capped by free (unreserved) units, as `at_risk()` does; stock at
  or past its expiry is `claim` (the agent drafts a claim for `expired` too); no rate means no fate, shown as
  "Not enough sales yet", never a guess. Fates are only computed from this shop's own lots and sales.
- **Café helper sees a count-only view.** Codex P0, Gemini on khata. `/stock` for a JanAI Café helper returns lots,
  quantities and expiry only: no rate, cover, sales, fate, request or claim. Khata was already 404 for café helpers
  (`shop_for_own_data` needs `reads_bill_lines`); a test now proves it.
- **Missing states:** empty week (distinct from first week), no suggestion, voice khata offline, outbox results.
- **All-zero order** is refused 422 and Send is disabled at 0.

## One raised (judged)
- **Confirm spoken khata before it's written** (Codex): taken. New `POST /shops/{id}/khata/parse` reads the words
  (microphone consent checked, nothing written, words not stored) and returns name, amount and direction. The app
  shows it; the owner taps Save, which posts a normal entry with `source="voice"` (additive field on `KhataCreate`).
  `/khata/heard` stays for older clients, now behind the microphone consent too.
- **Customer history beyond 200 entries** (Codex): taken. `GET /khata?customer=` returns that customer's entries;
  `KhataBalance.since` gives the date the current due started.
- **Report accounting** (Codex): taken. Cash bills on khata are counted as `khata_paise`, not cash. The saved section
  is labelled as drafts for the accountant (they are drafted at approval). Claims are shown apart and not added to
  "saved".
- **Stock count results through the outbox** (Codex): taken. Online the count posts directly and shows Applied or
  Flagged from the response. Offline it goes into the outbox (`OutboxKind.StockCount`, already there) and the screen's
  "Recent counts" list, read from `GET /stock-counts`, shows the server's final status once it lands.
- **One stepper per item with the source breakdown** (Codex): taken; the send API already takes one quantity per item
  and fills take-back first.
- **Strip source-shop lot ids from owner-facing reorder lines** (Codex): taken; `lot_id` is null for shop roles.
- **Keep `on_khata` and do the bill adjustment later** (Codex): rejected. The task asks for it if it falls here, and it
  does (khata math). The change is a new linked ledger line in the same transaction, never a rewrite, with tests.
- **A migration column for the overage** (Gemini): rejected; rewriting `budget_left_paise` at send time gives the same
  truth without a migration.
- **Split into three PRs** (both, P2): rejected. The autopilot task is the whole prompt and one PR; commits are per
  area so the review can read them apart. The alert and the image share stay because the prompt's "Done when" needs
  the report and the expiry alert.
- **Share image clipping** (Gemini): taken; the shared PNG is drawn from a fixed-size share card, not the scrolling
  screen.
- **Refresh on request and consent changes** (Codex): taken for requests (`request.*` events re-read stock);
  consent changes re-read on resume.
