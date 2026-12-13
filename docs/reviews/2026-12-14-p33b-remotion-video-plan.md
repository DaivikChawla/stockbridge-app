# p33b plan: the 3-minute demo video in Remotion (before footage exists)

**Branch:** p33b-remotion-video. **Scope:** `video/` only, plus `.gitignore` and the review/PROGRESS records. No change to backend/, web/ or android/.
**Inputs:** `video/VOICEOVER.md` (beats, timings, on-screen text, labels; #97), `video/FOOTAGE.md` (F01 to F10), `docs/DEMO_SCRIPT.md`, `design/v2/README.md`, `docs/submission/deck/deck.html` (look, fonts, tags).

## 1. Project
- `video/package.json` (pnpm, private, TypeScript strict): `remotion`, `@remotion/cli`, `@remotion/media` (Video, Audio), `@remotion/fonts`, `react`, `react-dom`, `typescript`, `@types/react`. Nothing else (disk is tight; no Tailwind, no transitions package: cross-fades are a few `interpolate` lines).
- `remotion.config.ts`: `Config.setBrowserExecutable()` from `REMOTION_BROWSER` env or the newest Playwright headless shell found under `~/Library/Caches/ms-playwright/chromium_headless_shell-*`, so no extra Chrome download. Codec h264, CRF 20, JPEG frames.
- Scripts: `sync` (copies the fonts, logo, product packs and the chosen stills into `video/public/{fonts,brand,stills}`; git-ignored, generated, so the repo keeps one copy of each image), `studio`, `still`, `render` (`remotion render StockbridgeDemo out/stockbridge-demo.mp4`), `typecheck` (`tsc --noEmit`). `pre*` hooks run `sync`.
- `.gitignore` (root): `video/out/`, `video/public/footage/`, `video/public/stills/`, `video/public/fonts/`, `video/public/brand/`. Voice audio stays allowed by the existing `!video/**/*.mp3` rule.

## 2. Look (design v2, deck-matched)
- Tokens: `src/tokens.ts` reads `design/tokens.json` (import of the JSON; no hex in scene code). Paper ground with ledger rules and the red margin rule, ink text, Anek (wide 125 for big numbers and headlines) and Kalam red hand for the agent's notes, label tags as in the deck (Synthetic in carbon, Our estimate in amber, source lines in ink-soft).
- Banned per AGENTS.md section 6: no accent bars, glow, gradients, pills, eyebrow capitals, numbered circles, emoji, em dashes. A test script greps `src/` for em dashes, "pending", "limitation" and raw hex outside `tokens.ts`.
- Safe area: key text 120 px from the sides, 100 px top and bottom. Minimum text 44 px, headlines 84 px+.

## 3. Timeline (30 fps, 5,400 frames = 3:00), one file per beat
Times follow VOICEOVER.md exactly; `src/timeline.ts` holds every start and length in seconds so a re-cut is one edit.
| Beat | Time | Scene content |
|---|---|---|
| Title | 0:00 to 0:04 | Dark (carbon sheet) title card: st-bridge wordmark, one-line promise, "Tech4Bharat GAVS Hackathon 2026 · Problem statement 5.1" |
| 1 Problem | 0:04 to 0:20 | F01 wide, then number cards over the route still: "1.3 to 1.4 crore kirana stores" (count up, source AICPDF; DPIIT/ONDC), "~₹5 crore expired and damaged stock uncollected in Kerala, April 2026" (source AICPDF via Madhyamam and South First). Red hand "Nobody sees both shelves." |
| 2 Counter | 0:20 to 1:05 | F01 + F02 split, F03; "Staged: team members play the customer and the owner" tag for the whole beat; callouts per VOICEOVER rows; Hindi subtitles in the caption band; "Saved ₹50: 3 × Parle-G ₹10 + Surf Excel ₹20" card; "Surf ₹10 or ₹20?", PAID stamp (stamp motion), "Saved ₹30", red hand "It asks; it never guesses.", "Mic off" |
| 3 Agent | 1:05 to 1:55 | F04 then F05/F06 phones then F07; "Synthetic demo route" tag the whole beat; "₹5,018 at risk" counter with Synthetic; Refused line circled in red pen; trace overlay Saw, Refused, Planned, Asked, then Heard, Re-planned; "Credit note ₹2,160", "You sell about 3 a week", "Only 3", "Not asking Sri Sai again.", "Simulated" tag on dashboard answers |
| 4 Van | 1:55 to 2:25 | F07 Documents "Drafts for the accountant"; F08 delivery "Route changed: what changed is spelled out"; "Driver counts 3, 3, 3", "Owner confirms", "Picked up" |
| 5 Evals | 2:25 to 2:45 | F09 dimmed behind the numbers: 51 to 0 bar (51 bar shrinks to 0, number counts down) "Bills saved wrong without warning: 51 to 0, of 224" Synthetic; "Expired stock: −96%, 200 shops, 1 year" Synthetic (counts to −96) |
| 6 Close | 2:45 to 3:00 | F10 team, "₹150 per active shop a month, paid by the distributor" Our estimate; closing card: logo, stockbridge-three.vercel.app, "Team Terra: Daivik Chawla, Amogh Anand, Parv Dua · Thapar Institute, Patiala", "Tech4Bharat GAVS 2026 · PS 5.1" |
The title card takes 4 s out of beat 1, whose voice line (about 45 words) then runs 0:04 to 0:20.

## 4. Footage slots
- `src/footage.ts`: one entry per clip F01 to F10: file name, `trimBefore` seconds into the raw clip for each use, whether its sound is used (only F01, the counter sound), frame kind (camera, phone, browser), and the placeholder stills.
- `<FootageSlot id="F04" use="runAgent" />`: if `public/footage/F04.mp4` exists it plays it (`@remotion/media` `Video`, muted unless F01), fitted in its frame. If not, it shows a placeholder: the stills (from `docs/screens/**` and `docs/submission/deck/img/`) in a phone or browser frame, slow pan, cross-fading between stills, and a clear dashed ink border with "F04 placeholder: dashboard recording" in the corner.
- Existence check: the composition's `calculateMetadata` sends a HEAD `fetch` for each `staticFile("footage/Fxx.mp4")` and `voice/voiceover.mp3`, and passes `{footage: {F01: true, ...}, voice: bool}` as props. Works in Studio (refresh after dropping a file) and in render. Fallback if HEAD fails in the renderer: a `sync` step writes `src/generated/media.json`.
- Still mapping: F01 product packs (Parle-G, Surf Excel, Good Day) on the counter; F02 deck `s-bill.png`, `s-two.png`, counter stills 32 to 37; F03 `43-counter-payment-first-saved`; F04 p33c `book-cold`, `overview`, `daybook`, deck `s-plan.png`; F05 p22 `inbox`, `offer-stamp`; F06 deck `s-offer.png`, p22 `offer-only`; F07 p33c `approvals`, `daybook`, `documents`; F08 deck `s-van.png`, delivery `p26/stop-count`, p35 `twin`; F09 p30 `evals`; F10 the logo board.

## 5. Captions and voice
- `src/captions.ts`: every voice line of VOICEOVER.md as `{text, startMs, endMs, kind: "voice" | "subtitle"}` (the Caption shape of `@remotion/captions`, without the dependency), split into chunks of at most two lines (about 12 words). Customer lines in Hindi are shown as their English subtitle in quotes.
- `<CaptionBand>`: bottom safe area, paper card with ink text, Anek 52 px, max width 1500 px, fade 4 frames. Readable at phone size (52 px at 1080p is about 17 px on a phone screen held landscape).
- Voice: `<Audio src={staticFile("voice/voiceover.mp3")}>` when the probe finds it; the file is expected to be one take laid to the same timeline. Optional per-beat files `voice/beat1.mp3` .. `beat6.mp3` placed at each beat start (the FOOTAGE.md plan records one take per beat). Without audio the video is captions-only. F01's own sound plays in beat 2 when F01 exists.

## 6. Render and proof
- `pnpm render` writes `video/out/stockbridge-demo.mp4`. Run it once with placeholders; record duration (ffprobe) and size. Delete intermediate artefacts and the Remotion cache after.
- 5 stills with `pnpm remotion still` (title, beat 2 callout, beat 3 trace, beat 5 numbers, closing) into `docs/screens/p33b/`, compressed.
- A quick local test (not committed): a 5 s ffmpeg `testsrc` clip dropped in as `F04.mp4` to prove the video path renders, then removed.

## 7. Docs
- `video/README.md`: how to drop footage in (name `Fxx.mp4`, `trimBefore` in `footage.ts`), add the voice track, render, swap a clip, re-time a beat.
- `video/FOOTAGE.md`: clips can be screen recordings from the S24 (`adb shell screenrecord` or scrcpy); the emulator only as a fallback (no real UPI notification, no mic). F09: keep the scroll to the checksum and backtest; no "pending" rows in frame.

## 8. Gates
- No backend/web/android change, so their gates don't apply. Video gate: `pnpm typecheck`, the content check script, one full render, stills. CI is not changed.

## Risks
- Headless shell version vs Remotion: if the Playwright shell is rejected, fall back to Remotion's own download (about 90 MB) and delete it afterwards.
- Render time for 5,400 frames: concurrency at half the cores; JPEG frames.
