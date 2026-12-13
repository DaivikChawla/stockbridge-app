# p33b plan decision (14 Dec 2026)

Reviews: `2026-12-14-p33b-plan-codex-codex.md` (Codex) and `2026-12-14-p33b-plan-gemini-gemini.md` (Gemini through `agy`; the first run was denied a tool in headless mode, so it was re-run with the plan, VOICEOVER.md and AGENTS.md sections 5 and 6 inlined). This review replaces the human plan approval (ADR-022).

## Both agree, taken
- **One source for "is the footage there".** Drop the HEAD probe. Use Remotion's `getStaticFiles()` (the public folder listing, captured when the bundle is made, live in Studio), and make the `sync` script check the same folder with `ffprobe` (streams, duration against each slot's length).
- **`trimBefore` is in frames.** `src/timeline.ts` stores seconds into the raw clip; `FootageSlot` converts with the composition fps.
- **Beat 1 is too fast with a silent 4 s title.** The title card is now 0:00 to 0:03 and the beat 1 voice starts at 0:02, over the title's fade; it ends at 0:20 (about 147 words a minute). Beat 3 rows are spread by word count inside the beat (1:05 to 1:55 is unchanged), so the 1:44 passage gets about 15 s, not 11.
- **No placeholder in a submitted cut.** `pnpm render:final` runs `sync` with `REQUIRE_ALL_MEDIA=1`, which fails if any clip or the voice is missing. `pnpm render` (the placeholder proof) still works.

## Only Codex, taken
- **Beat 5 sources.** F09 (the dashboard's evals page) shows the older 40-shop backtest, so the −96% card does not sit on F09: F09 sits under the checksum numbers only, and the −96% card has its own sheet with the deck's wording ("stock expired a year, without and with the agent: ₹24.9 lakh to ₹0.95 lakh", 200 shops, 1 year, Synthetic). The 51 and 0 lines use the deck's words ("Reading the words only", "Words checked against the UPI amount").
- **Proof callouts only on real footage.** "Real UPI notification" is shown only when F03 is a real clip; the placeholder still is a simulated bill.
- **Staged on the opening F01 shot** in beat 1 too, and the demo-data tag ("Synthetic demo route") on the delivery beat as well as the agent beat.
- **Stamp in title case** ("Paid"), as FINAL_DIRECTION.md says.
- **Not taken:** re-ordering the shoot (start the driver's recording before the last approvals) and rewriting VOICEOVER's shot list. Those are FOOTAGE/VOICEOVER content changes for the people recording; noted in FOOTAGE.md as a tip, not changed in the script.

## Only Gemini, taken
- **Prove H.264 decode now** with an `libx264` + `aac` test clip in the browser used for render (Playwright's headless shell); if it can't decode, switch to Remotion's own browser.
- **F01 sound envelope:** full during the two customer lines and the consent question, 0.15 under narration.
- **Voice precedence:** `voice/voiceover.mp3` wins; otherwise `voice/beat1.mp3` to `beat6.mp3` at each beat start; otherwise captions only.
- **Caption zone reserved:** frames stay above y = 860; captions sit in the band below, never over a phone's bottom buttons.
- **Exact pinned versions** for all `@remotion/*` packages (done: 4.0.549 everywhere).
- **JPEG quality 92** for frames.
- **Paper ground for the closing card** (VOICEOVER beat 6 says "the st-bridge logo on paper"); the title card stays dark like the deck's first slide.

## Rejected
- Copying `tokens.json` into `video/src/generated/` (Gemini 9): a relative JSON import of `design/tokens.json` keeps one source; `tsc` and the bundler are checked in the gates. If either fails, fall back to the copy.
- Codex P0 "block the submission until the real S24 flow is in": agreed as a rule, and it is what `render:final` enforces, but this task is the placeholder build, so it does not block this PR.
