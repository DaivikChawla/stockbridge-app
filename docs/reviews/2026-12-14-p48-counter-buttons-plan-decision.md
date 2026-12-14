# p48 Counter buttons: plan decision (14 Dec 2026)

Reviewers: Codex (`2026-12-14-p48-counter-buttons-plan-codex.md`, answered in about 4 minutes) and an internal advisor
pass. Gemini (`agy`) not run: the task asked for Codex only, if it answered within about 5 minutes.

Codex agreed the Text-kind style (underlined `labelLargeEmphasized` in theme ink) fits the paper design and keeps the
palette's meanings (carbon for claims, munim red for the agent).

| Point | Taken? | Why |
|---|---|---|
| Clear can race with Save: a failed save after Clear loses the basket | **Taken** | Small and real now that Clear is a prominent button. Clear bill is disabled while the bill is saving; a test covers it. |
| Clearing a bill with a late UPI alert drops the alert; confirm first | Not taken | Changes behaviour; the task says leave Clear's behaviour unchanged unless an undo pattern exists. Recorded for later. |
| Clear below the total must still show with no total (only unanswered asks) | **Taken** | Clear bill sits after the total block, guarded by `!draft.isEmpty`, so it shows with asks only or an unknown price. |
| Shared Text style also reaches consent "No" and the refuse-count dialog | Checked, kept | Both are secondary choices; underlined bold ink makes them clearer, which is what the owner needs for a refusal. No per-site change (the task asks for one change in `StockbridgeButton`). |
| Verify the layout on a device (Hindi, 200%) | HUMAN | No Android SDK on this Mac; the PR lists the S24 steps. `@StockbridgePreviews` covers Hindi and 200% in previews. |
| Advisor: don't set a colour on the Text (keeps the disabled fade); watch 140-char lines; `performScrollTo` in the test | **Taken** | |
