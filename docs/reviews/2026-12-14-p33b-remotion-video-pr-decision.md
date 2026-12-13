# p33b PR decision (14 Dec 2026)

Reviews of `git diff main...HEAD`: `2026-12-14-p33b-pr-codex-codex.md` (Codex) and `2026-12-14-p33b-pr-gemini-gemini.md` (Gemini through `agy`, with the diff and VOICEOVER.md inlined).

## Both raised, fixed
- **Callout and trace boxes wider than declared** (padding and border outside the width): `boxSizing: "border-box"` on callouts and the trace; the two owner callouts no longer overlap; trace rows 108 px so six steps end above the caption band.
- **Frames blink between back-to-back clips** (S24 at 0:36 and 0:41, the browser at 1:55, the delivery phone at 2:12): those slots are hard cuts now (`fade={0}`), as screen recordings are.
- **Captions drifted across scene cuts:** the long rows of beats 3, 5 and 6 are split at the cuts (1:44, 2:32.8, 2:36.9, 2:50, 2:52.8), so "Checking them against the UPI amount: zero" no longer sits on the backtest card.
- **F10 is recorded 5 s but fills 7 s:** FOOTAGE.md now asks for 8 s (and about 7 s for the F08-twin insert), and `pnpm sync` checks every clip is long enough for its latest trim plus its slot.
- **Caption splitter edge cases:** no-space strings can't recurse; the split picks the nearest space on either side; sentences may start with a digit or ₹.

## Only Codex, fixed
- **F01 and F02 could drift apart:** beat 2 now cuts F01 in the same two places as F02, and every F02 trim is its F01 trim plus one offset, `F02_MINUS_F01`.
- **`render:final` checked names only:** it now also needs a video stream in every clip, sound on F01, and enough length for each use.
- **Per-beat voice was cut at the next beat:** each take now runs to the end of the video; README asks for silence where the customer speaks and for each take to stay inside its beat.
- **Paid stamp:** lands as FINAL_DIRECTION.md says (scale 1.8 to 0.94 to 1, rotated −14°).
- **Zero drawn as a 6 px bar:** a zero is now drawn as no bar.

## Only Gemini, fixed
- Title card ends at 0:03 with a short fade (it covered beat 1's first frames until 0:03.3). Narration still starts at 0:02 over the title, as the plan review decided.
- `muted` and a volume callback no longer go together; the counter sound ramps over 0.25 s instead of jumping 16 dB.
- `FadeBox` can't build a non-increasing interpolate range on very short sequences.
- "Synthetic demo route" tag on the route still in beat 1.
- Placeholder zoom and pan are clamped during premount; F09's frame is 16:10 so a real recording isn't letterboxed.
- `CountUp` delay in seconds, like the bars; the fee uses `size.number`.
- The fee card adds "Local helpers earn by setting shops up." when the voice says it (job creation).

## Not taken, and why
- **"Excluding opening stock" next to −96% (Codex):** the task fixes the labels to the deck's, and the deck says "stock expired a year, without and with the agent: ₹24.9 lakh to ₹0.95 lakh, −96%", Synthetic. Raised to the coordinator: if the deck adds the qualifier, add it in `Evals.tsx` too.
- **Circle the refusal in the recorded Day book, not the trace overlay (Codex):** the overlay is drawn by us, so its position is known; circling a line inside a screen recording needs the real footage to place. Revisit when F04 exists.
- **Memoise `getStaticFiles()` (Gemini):** about 20 small lookups a frame; no measurable cost in a 5-minute render.
- **Raw type sizes in scenes (Gemini):** colours, fonts, radii, spacing and springs come from `design/tokens.json`; the extra video sizes are in `tokens.ts` where reused. One-off sizes for a single headline stay in the scene; no colour or font is raw.
- **VOICEOVER.md's beat 4 row lists F04 for the twin shot (Gemini):** VOICEOVER.md is being updated by the coordinator for the #96 numbers; left to that edit to avoid a conflict.

## Number update during review
The coordinator sent the #96 eval result: "Bills saved wrong without warning: 46 to 0, of 224" and "216 of 224 UPI bills saved correctly", Synthetic. Every figure now comes from `video/src/numbers.ts`; overlays and captions read it. VOICEOVER.md on main says 46 since #99, so `pnpm check` passes with no warning; if a number changes again before the script, `pnpm check` warns for that line (it fails on any other difference).
