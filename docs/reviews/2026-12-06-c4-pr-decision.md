# c4 PR decision

Reviewers: Codex (`2026-12-06-c4-pr-codex.md`) and a fresh reviewer subagent (its report is summarised here). Gemini
(`agy -p`) returned an empty answer again (headless permission), so the subagent replaced it.

## Fixed
- **Codex 3, reviewer P2-2: a carried retry stop hid the shop's new pending stop.** The shop's `route.updated` copy
  now picks the pending stop first. Stops in `route.updated` carry `fail_reason`, and the driver's allow-list passes
  it, so live and REST views agree. Test in `test_projection.py`.
- **Codex 2 (part), reviewer note: the giver's lot reached the receiver through `route.updated` drop items.** A shop's
  copy drops `lot_id` from drop items. The shop app does not read `route.updated` stop items (checked in `android/`).
- **Codex 6: the old failure could show a later change of the same move.** `/delivery` now matches a failure to the
  change asked for that failure's day (`from_run_on`).
- **Codex 6, test: the second leg's event.** The backend test now asserts a `move.updated` written after the second
  report (by sequence), not the first report's.
- **Reviewer note: a move already moved to another day was listed as waiting.** `fail_stop` checks the day first.
- **Reviewer P2-1, Codex 2 (wording): ADR-031 said a staged move rides no van in every case, and that the accountant
  keeps the full payload.** Reworded: staging alone does not rebuild the failed day (ADR-030); the accountant keeps
  its allow-list.

## Not taken (listed in ADR-031 and the PR)
- **Codex 1: block dispatch of a drop whose pick-up failed, and tell the delivery stream.** The van-side confirm is
  task 26; ADR-031 now says its confirm must refuse a drop whose pick-up leg is not done. Changing c3's "the route
  stays as it is until both say yes" is a product decision.
- **Codex 2 (rest): the take offer's `lot_id` and the invoice's lot through document REST.** REST and request
  payloads the shop app reads; they need the A track.
- **Codex 4, reviewer note: strict checks on the No path and the API's `approved` for a lone row.** Two rows are
  always written together, so a lone accepted row cannot exist; the No path moves no date.
- **Codex 5: no driver assigned leaves old stops published; an emptied old day hides the next van.** Both predate
  c3 (every failure rebuilt the day before c3). Listed.

## Parent review round (coordinator)
- **ADR-031 overclaimed "the giver never gets the receiver's id".** True for `move.*` events only. The giver's clearance
  bill names its buyer by design (a GST invoice names both parties; `/documents` serves it to both, issue #56
  point 1). ADR-031 and the PR body now say so, and `test_documents_between_two_shops_name_each_other` pins it.
- **A day that is over was rebuilt.** The No/expiry path, and the both-yes path, now rebuild the old day only while
  `from_day >= today`; otherwise a route update and a push went out about a past van. The both-yes guard goes one step
  past the request, for the same reason. Test: `test_a_day_that_is_over_is_not_rebuilt` (fails without the guard).
- **The trace line "Until then the route stays as it is" was false when the same failure cancelled a move.** It now
  says the van day does not change until both say yes, and, when a move was cancelled, that the day's route was rebuilt
  without the cancelled moves and those waiting for their owners; "The route stays as it is" only when nothing was
  cancelled.
