# p49 Judge QA fixes: PR review decision

**Reviewers.** Codex: out of usage until 19 Dec (skipped, as the coordinator said). Gemini (`agy -p`): refused in headless mode (permission prompt), no review (`-pr-gemini.md`). Reviewer subagent: stopped by the usage limit before it reported. So this is a self-review of `git diff origin/main...HEAD`.

**Checked and kept:**
- Carried takes are summed per (receiving shop, item) over this cycle's live moves (`approved`, `picked_up`, `delivered`); this round's own `proposed` moves are not counted. Two lots of the same item to one shop sum, which matches "already agreed to take 3 × Horlicks".
- The new `memory` trace line has no `lot_id`, so the route book's "not asked again" count (holders, by lot) is unchanged.
- `already_agreed` is the receiver's own number; adding it to `TAKE_PARAMS` leaks nothing about the giver. Android reads only its known params and ignores it.
- `weekly_sales` stays a whole number: the app and WhatsApp templates require it (a missing param raises in `messaging.templates.render`).
- `rate_words`: Python rounds 0.5 to 0, which then reads "1 every 2 weeks"; very slow rates give a large but true N. Kept.
- Reset dialog: closing clears the error; it cannot close while the reset is in flight; a 404 (reset switched off) says so.
- Run agent stays reachable after a finished run (owners' real noes are remembered across runs on the S24), labelled "Start a new run".
- Four reminder tests failed on main too, from about 15:00 IST until midnight before the pinned demo's van day (offers close at that midnight). The `open_all_day` fixture keeps offers open 12 hours in those tests only; `answer_by` itself is unchanged.

**Not changed (follow-ups):** Android offer and stock screens print "about %d a week" from the rounded number; the sheet's "One shop says No" picks the first pending take, so which shop says No varies between runs.
