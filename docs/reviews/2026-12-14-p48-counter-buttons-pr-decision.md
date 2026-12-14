# p48 Counter buttons: PR review decision (14 Dec 2026)

**Reviewers:** Codex was asked to review `git diff main...HEAD -- android`. It returned a usage-limit error (ChatGPT
plan quota, resets 19 Dec), so its file was not kept. Gemini (`agy`) was not run: the task asked for Codex only, with
a self-review if Codex could not answer. This is the self-review of the diff, done line by line.

| Check | Result |
|---|---|
| Compiles: `labelLargeEmphasized` is read inside the function that already opts into `ExperimentalMaterial3ExpressiveApi`; `Modifier.align(Alignment.End)` is called inside `BillLines`'s `Column` (a `ColumnScope`) | OK |
| A first push imported `assertDoesNotExist`, which is a member of `SemanticsNodeInteraction`, not an extension, so the import would not resolve | **Fixed** before CI finished; other tests in the repo call it without an import |
| ktlint: imports in ASCII order; no line over 140 (the `Undo` call is wrapped onto several lines; the handoff line is 137) | OK |
| No colour set on the Text kind's label, so `TextButton`'s disabled fade still works ("Type amount" before items) | OK |
| Clear bill shows whenever the draft is not empty, including when only an unclear-pack question waits or a price is unknown (it sits after the total block, not inside it) | OK |
| Clear bill is disabled while saving (plan review point) and has two Robolectric tests | OK |
| Test tags `undo`, `save`, `cash`, `type-amount` unchanged; no test asserted the old "Clear" label | OK |
| Tokens only: no hex, no dp literals added; shapes and 48 dp height come from `StockbridgeButton` | OK |
| Strings: English "Clear bill", Hindi "बिल हटाएँ"; no new string keys | OK |

**Not changed (recorded):** asking before Clear drops a late UPI alert (Codex plan review). It changes behaviour, and
the task said to leave Clear's behaviour alone. A follow-up if Daivik wants it.
