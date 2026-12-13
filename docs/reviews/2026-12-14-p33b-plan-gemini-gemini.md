# Gemini review: p33b-plan-gemini (2026-12-14 00:39)

**Question:** Do NOT run any commands or tools; everything you need is in the text given. Review this Remotion demo-video plan against the VOICEOVER script and AGENTS rules included. Find gaps, risks (rendering, footage detection, captions) and rule violations. Rank by importance; be brief.

### Critical (breaks playback, rendering, or clip syncing)

1. **Playwright `chromium_headless_shell` likely lacks H.264/AAC decoders for real `.mp4` footage** — *Plan §1 (`remotion.config.ts`), §6, Risks*
   - **Problem:** Placeholder renders (PNG stills) will pass, but `chromium_headless_shell` is Chromium (not Chrome for Testing) and typically lacks proprietary H.264/AAC codecs. When real S24 `adb screenrecord` / camera `.mp4` files are dropped in, `@remotion/media` `<Video>` can fail or decode blank frames. Also, `~/Library/Caches/ms-playwright/...` hardcodes macOS.
   - **Change:** In the §6 `testsrc` proof, explicitly encode with `-c:v libx264 -pix_fmt yuv420p -c:a aac` (matching S24/camera output) to prove H.264 decode works on the chosen browser *now*. If it fails, use Chrome for Testing / Remotion's managed browser (not headless shell) and resolve via env or OS-aware fallback.

2. **`HEAD` fetch in `calculateMetadata` is fragile and misses per-beat voice files** — *Plan §4 (Existence check), §5 (Voice)*
   - **Problem:** Static dev/render servers can return `405` on `HEAD` or `200` with an HTML fallback for missing paths, falsely setting `footage[id] = true` and crashing `<Video>`. Worse, §4 only probes `footage/Fxx.mp4` and `voice/voiceover.mp3`, omitting the `voice/beat1.mp3`..`beat6.mp3` files added in §5.
   - **Change:** Drop the runtime `HEAD` probe entirely and make the `sync` script (which already runs in `pre*` hooks) the sole source of truth, scanning `public/footage/` and `public/voice/` (including `beat1..6.mp3`) into `src/generated/media.json`. Also add a `pretypecheck` hook and git-ignore `video/src/generated/`.

3. **`trimBefore` unit mismatch (seconds vs frames) and clip underrun** — *Plan §4 (`src/footage.ts`)*
   - **Problem:** Plan specifies `trimBefore` in **seconds**, but Remotion's `<Video trimBefore={...}>` takes **frames**. Passing seconds directly puts every cut off by 30×. Plan also doesn't define behavior when a trimmed clip is shorter than its slot duration.
   - **Change:** Store `trimBeforeSec` in `footage.ts`, convert `Math.round(trimBeforeSec * fps)` inside `<FootageSlot>`, and document/handle short clips explicitly (e.g., freeze last frame or warn in `sync` via `ffprobe` if raw duration minus `trimBeforeSec` < slot length).

---

### High (judging criteria, VOICEOVER / AGENTS compliance, timing)

4. **Title card steals 4 s from an already-over-budget Beat 1** — *Plan §3 (Timeline) vs `VOICEOVER.md` (Beat 1 & Word budget check)*
   - **Problem:** `VOICEOVER.md` already budgets 395 words into 3:00 (~3:02 at 130 wpm with *zero* pauses). Putting a silent 4 s title card (`0:00–0:04`) inside Beat 1 squeezes ~45 words into 16 s (~169 wpm) and leaves no breathing room for the F01 establishing shot and two stat cards.
   - **Change:** Either shorten the title card to 2 s and start Beat 1 voiceover over it (or fade title over F01 wide at 0:00–0:03), or reallocate 3–4 s from Beat 4/6 and update `VOICEOVER.md` so the voice script and `timeline.ts` match.

5. **Missing required `VOICEOVER.md` callouts, including an AGENTS.md §5 consent rule** — *Plan §3 vs `VOICEOVER.md` (Beats 2, 3, 4) & `AGENTS.md` §5*
   - **Problem:** Several scripted on-screen elements are missing from Plan §3:
     - **Beat 2 (0:20, 0:28, 0:35):** Missing `"Listening only after the customer says yes"` (explicit consent is an `AGENTS.md` §5 judging requirement), `"Heard: Parle-G × 3, Surf Excel × 1"`, and `"Real UPI notification"`.
     - **Beat 3 (1:05, 1:18):** Missing `"Run agent"` and the red-hand note `"Would expire on the next shelf too."` (key for the "refuses unsafe moves" agentic AI criterion).
     - **Beat 4 (2:12):** Omits `F04` (dashboard return) for the `"Picked up"` twin update (`VOICEOVER.md` lists `F08, F04`).
   - **Change:** Add every missing callout and Beat 4's `F04` cut to the Beat 2–4 scene specs so no judging signal is dropped.

6. **Caption band will collide with phone/app UI and drift on re-cuts** — *Plan §2 (Safe area), §5 (`<CaptionBand>`, `src/captions.ts`)*
   - **Problem:** A 52 px, 2-line `<CaptionBand>` inside a 100 px bottom safe area consumes ~240–260 px (nearly a quarter of 1080p height). It will obscure bottom sheets and confirm buttons in Beat 2 (`Surf ₹10 or ₹20?`) and Beat 4 (`Owner confirms`). Also, storing absolute `startMs`/`endMs` in `src/captions.ts` defeats §3's "re-cut is one edit in `src/timeline.ts`" goal.
   - **Change:** Reserve a dedicated bottom caption zone in layout coordinates so phone/browser frames stay above `y ≈ 800`, and define caption timings *relative to their beat start* (derived from `timeline.ts`). Prefix customer lines (e.g., `Customer: "..."`) so muted viewers can distinguish live speech from narration.

---

### Medium (audio mixing, guardrails, build hygiene)

7. **Beat 2 audio clash & undefined voiceover precedence** — *Plan §4, §5 (Voice)*
   - **Problem:** Unmuting `F01` for all of Beat 2 will let counter ambient noise/voices bleed under the narrator at `0:20–0:28`, `0:35–0:47`, and `0:52–1:02`. Also, if both `voice/voiceover.mp3` and `voice/beat*.mp3` exist, both tracks will play together.
   - **Change:** Add a volume envelope on `F01` (1.0 during the two Hindi customer windows, 0.0–0.15 during narration) and enforce explicit precedence (`voiceover.mp3` overrides `beat1..6.mp3`).

8. **No guardrail against accidentally rendering a final submission with placeholders** — *Plan §4, §6, §8*
   - **Problem:** The content check greps `src/` for em dashes, `"pending"`, `"limitation"`, and hexes, but nothing fails a release build if a footage slot silently falls back to a dashed placeholder box.
   - **Change:** Add a `render:final` script (or `REQUIRE_ALL_MEDIA=1` flag) that fails fast in `sync` if any of `F01..F10` or a voice track is missing.

9. **Cross-directory JSON import, Remotion version parity, and variable-font axis loading** — *Plan §1, §2*
   - **Problem:** Importing `../design/tokens.json` outside `video/` can trip strict `tsc` (`rootDir` / `resolveJsonModule`). `@remotion/*` packages crash if versions diverge by even a patch. And `Anek` wide `125` requires the actual variable font file (not a static normal-width TTF) plus explicit `font-variation-settings` / `loadFont()` waiting before frame 0.
   - **Change:** Copy `design/tokens.json` into `video/src/generated/tokens.json` in `sync`, pin exact identical versions for `remotion` and all `@remotion/*` packages (no `^`), and verify the `wdth 125` axis renders in the title/Beat 5 proof stills.

---

### Low (polish & consistency)

10. **JPEG intermediate frames vs crisp ledger/UI lines** — *Plan §1 (`remotion.config.ts`)*
    - **Problem:** Default JPEG quality (`80`) can ring/blur thin 1 px red ledger rules and dense dashboard screenshots (`F04`, `F07`, `F09`).
    - **Change:** Set `jpegQuality` to `92–95` (or use PNG for the 5 proof stills) and inspect Beat 3/5 stills at 100% zoom.

11. **Minor copy/surface alignment with `VOICEOVER.md`** — *Plan §3 vs `VOICEOVER.md` (Beat 1, Beat 6)*
    - **Problem:** `VOICEOVER.md` Beat 6 specifies `"st-bridge logo on paper"` (whereas Beat 1 title is dark carbon; Plan §3 doesn't specify paper ground for the closing card) and doesn't mention `stockbridge-three.vercel.app`.
    - **Change:** Explicitly use paper ground on the Beat 6 closing card, and confirm `stockbridge-three.vercel.app` matches the deck/README and is live before freezing the video.
