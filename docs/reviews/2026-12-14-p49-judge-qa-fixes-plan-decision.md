# p49 Judge QA fixes: plan decision

**Reviewers.** Codex was asked (`2026-12-14-p49-judge-qa-fixes-plan-codex.md`); it answered only with a usage-limit error (out of quota until 19 Dec). As the task allowed, the plan was self-reviewed, with an independent reviewer pass from a stronger model in the same session.

**Taken from that review:**
- Item 3: prove the "already carried" claim with a Postgres test before building on it. Done: `test_one_shop_says_no_asks_a_receiver_that_said_yes_only_for_more` shows New Hira's round-1 move is `approved` (3) before round 2, and round 2's take is the extra 5 with `already_agreed == 3`. So the change stays wording, params and a trace line; no planner or `plan_input` change.
- Item 3: the smaller-yes re-ask in `resolve_lot` also says "more" when the take carries `already_agreed`.
- Item 2: do not remove Run agent in demo mode (the finale shows owners' real noes remembered across runs). Both modes now show a quiet, labelled "Start a new run" after a finished run; in the demo, "Start the demo again" is the suggested action. Same for the "no move approved" ending.
- Item 1: no reset button before the first run (nothing to reset; fewer Simulated tags). A 404 from the server (reset switched off) shows "Starting again is switched off on this server." inline.
- Item 4: the `weekly_sales` param stays (the WhatsApp and app templates require it; omitting it would raise). Only the trace text changes; Android's own "about %d a week" is listed as a follow-up.
- Item 6: the live API is being moved to main 48d4f04 (with #104's 200-shop evals), so this item is about the deck's counter numbers and headings that always match their subtitle; both are done here.
- 404: `Providers` (next-intl) is mounted in the root layout, so `app/not-found.tsx` can use translations; it is a client component.

**Not changed:** the counter and checksum code; the planner model; the One-shop-says-No button's choice of shop (first pending take, order varies), which is out of scope.
