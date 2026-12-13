# Gemini review: p33b-pr-gemini (2026-12-14 00:53)

**Question:** Do NOT run any commands or tools; everything is in the text given. Review this diff (a Remotion demo video project in video/). Find correctness bugs (timing, footage slot logic, trim in frames, audio volume callback, caption splitting/timing, getStaticFiles use during render), mismatches with video/VOICEOVER.md on-screen text and number labels, and AGENTS.md section 6 design-rule violations. Rank by severity; be concise.

Review of the `video/` Remotion project diff, ranked by severity. No files were edited and no tools were run.

---

### High Severity (correctness, render failures, visible overlaps, or audio/timing breaks)

1. **Multiple layout collisions at 1080p (missing `boxSizing: "border-box"` + hardcoded `top`)**
   - `video/src/components/trace.tsx:9-24` & `video/src/scenes/Agent.tsx:80`: At 6 steps (`108–115 s`), `Trace` starts at `y = 100` with a ~56 px header, 16 px container padding, and 6 rows of `112 + 8 (paddingTop) + 1 = 121 px` (content-box), reaching **`y ≈ 898 px`**. That crosses `layout.stageBottom` (`860 px`) and **collides with `CaptionBand`** (`video/src/components/captions.tsx:14`, `top: 884 px`). Its outer width is also `420 + 48 + 3 = 471 px`, pushing its right edge to `1851 px` (past `1920 - layout.right = 1800 px`).
   - `video/src/scenes/Agent.tsx:53-67` & `video/src/components/paper.tsx:70-86`: `Callout` lacks `boxSizing: "border-box"`, adding `48 + 4 = 52 px` to `w`. `Credit note ₹2,160` (`x = 168, w = 520`) renders to `x = 740 px`, **overlapping** Phone 2's callout at `x = 720 px` by 20 px.
   - `video/src/scenes/Evals.tsx:21-48`: `Checksum` (`top: 110, width: 800`) has a 2-to-3 line 60 px stretched headline (132–198 px) + Tag (62 px) + label (82 px) + 96 px bar row (104 px), reaching **`y ≈ 490–556 px`**, **overlapping** `Checked` hardcoded at `top: 470`.
   - `video/src/scenes/Counter.tsx:43-51`: `Saved ₹30` (`x = 168, w = 330`) renders to `x = 550 px`, **overlapping** `<Hand x={540} y={700}>` by 10 px.
   - `video/src/scenes/Van.tsx:17,40`: `Callout` at `x = 1380, w = 420` reaches `1852 px` (52 px past the right safe margin).
   - **Change:** Add `boxSizing: "border-box"` to `Callout`, `Trace`, and `Trace` rows; shrink `Trace` `ROW` to ~96–98 px so 6 rows finish above `860 px`; stack `Checksum` and `Checked` in a single flex container (or move `Checked` down to `top: 550`); trim `Credit note` `w` to `<= 500` and move `Counter.tsx`'s `Hand` to `x = 560`.

2. **Title card (`0–3.3 s`) overlaps Beat 1 voice, captions, and `Problem`'s fade-in**
   - `video/src/scenes/Title.tsx:27`, `video/src/Demo.tsx:38-44`, `video/src/timeline.ts:21,85`: `Title` sits after `Problem` in DOM order and stays opaque with `fade={0}` until **`3.3 s`**, hiding `Problem`'s `b1Counter` and `Staged` tag (`from: 3`, `fade: 6/8`) through their entire fade-in before hard-cutting away. Meanwhile, `voiceBeatStarts[0]` and `voiceRows[0].start` begin at **`2.0 s`**, so Beat 1 narration and the caption `"India has 1.3 to 1.4 crore kirana shops..."` play over the dark carbon Title card for 1.3 s before `Problem` appears.
   - **Change:** End `Title` at `beats.title.end` (`3.0 s`, or `2.0 s` if Beat 1 starts at `2.0 s`) with a fade-out, and align `voiceBeatStarts[0]`, `voiceRows[0].start`, and `beats.problem.start` to the same hand-off second.

3. **Contradictory `muted` + non-zero `volume` callback on `<Video>`, plus un-ramped gain jumps**
   - `video/src/components/footage.tsx:42,46-55`: When `cut.volume === undefined` (13 of 15 cuts), `RealClip` passes both `muted={true}` and `volume={() => 0.15}`. Mixing `muted` with a non-zero `volume` callback is contradictory and risks audio leaking at 15% (or validation warnings) in render audio mixing. Also, `counterVolume` (`footage.tsx:42`) switches instantaneously between `0.15` and `1.0` (+16.5 dB in 1 frame) at 28, 35, 47, and 52 s, producing clicks/room-tone snaps.
   - **Change:** Do not pass `volume` when `silent` (`volume={silent ? undefined : ...}`), or return `0` when silent; ramp `counterVolume` over ~0.25 s (7–8 frames) around each `[a, b]` edge. Also check whether `@remotion/media@4.0.549` accepts `objectFit` as a top-level JSX prop (`footage.tsx:53`) rather than inside `style={{ ...fill, objectFit: ... }}` (as used on every `<Img>` in the same file).

4. **`F10` clip length mismatch (5 s shot vs 7 s cut)**
   - `video/src/timeline.ts:70` vs `video/FOOTAGE.md:39` & `video/README.md:45`: `b6Team` plays `F10` for **7 s** (`165..172`), while both `FOOTAGE.md` and `README.md` tell the team to record a **5 s** clip (`F08-twin` at `timeline.ts:68` is similarly exact at `5 s` for a `5 s` shot, leaving zero trim margin). When real footage drops in, `F10` will run 2 s past EOF.
   - **Change:** Update `FOOTAGE.md`/`README.md` to record 8–10 s for `F10` (and 7–8 s for `F08-twin`), or shorten `b6Team` to `165..170`.

5. **Caption timing drifts across scene cuts in Beats 3, 5, and 6**
   - `video/src/captions.ts:41-51` & `video/src/timeline.ts:95,99,100`: Character-proportional timing inside multi-sentence `voiceRows` desyncs captions from visual cuts:
     - **Beat 5 (`timeline.ts:99`, `Evals.tsx:79-84`):** `"Checking them against the UPI amount: zero."` calculates to **`153.44–157.02 s`**, staying on screen after `Checked` is replaced by `Backtest` (`−96%`) at **`156.8 s`**, while `Checked` begins animating early at `152.8 s`.
     - **Beat 3 (`timeline.ts:95`, `Agent.tsx:69`):** `"Here we answer for the other owners from the dashboard,"` starts at **`102.66 s`**, 1.34 s before `b3Answers` replaces the two phones at `104.0 s`.
     - **Beat 6 (`timeline.ts:100`, `Close.tsx:13,25`):** `"Local helpers earn by setting shops up."` runs **`171.56–174.67 s`**, 2.7 s into the closing card (`172 s`) after the business-model panel has disappeared.
   - **Change:** Split `voiceRows[10]`, `voiceRows[14]`, and `voiceRows[15]` into separate timed rows aligned to the scene cuts (`104 s`, `152.8 s` / `156.8 s`, `172 s`).

---

### Medium Severity (runtime edge cases, visual glitches, ADR-042 / judging gaps)

6. **Unlabelled synthetic route twin in Beat 1 (AGENTS.md §5 / ADR-042 / `VOICEOVER.md`)**
   - `video/src/scenes/Problem.tsx:29-31`: Shows `dash-twin.png` (the synthetic Bengaluru demo route with shop stock figures) for 10.5 s (`9.5–20 s`) with no `"Synthetic"` / `"Synthetic demo route"` tag (`Staged` ends at `9.5 s`; `Synthetic demo route` starts at `65 s`).
   - **Change:** Show `<Tag kind="Synthetic" text="Synthetic demo route" />` during `9.5–20 s` (or blur/label the still).

7. **Infinite recursion & uneven space split in `splitLong`**
   - `video/src/captions.ts:20-24`: If a string `> 84` chars has no space (`space === -1`), `sentence.slice(0, -1)` and `sentence.slice(0)` recurse infinitely. Also, `sentence.indexOf(" ", Math.floor(mid))` only searches forward from `mid`, ignoring a closer space just before `mid`. `chunkText` (`captions.ts:30`) also won't split sentences starting with a digit or `₹` (`(?=[A-Z])`).
   - **Change:** Guard `if (space <= 0) return [sentence]` (and `total === 0` at line 43), compare `lastIndexOf(" ", mid)` vs `indexOf(" ", mid)` to pick the truly nearest space, and widen the lookahead to `(?=[A-Z0-9₹])`.

8. **`FadeBox` crashes Remotion `interpolate()` if `length <= 2 * fade` or `length === 1`**
   - `video/src/components/time.tsx:51-55`: When `length === 1` (`f = 0` -> `[0, 0, 1, 1]`) or `length === 2 * fade` (e.g., `length = 16, fade = 8` -> `[0, 8, 8, 16]`), `inputRange` is not strictly increasing and throws at runtime.
   - **Change:** Guard `if (fade <= 0 || length <= 2) return <>{children}</>;` and use `f = Math.min(fade, Math.floor((length - 1) / 2))`.

9. **Hardware frame flashes/blinks on back-to-back clips in the same device**
   - `video/src/components/footage.tsx:129-133`, `Counter.tsx:19-21`, `Van.tsx:21-27`: Because `FrameShell` is inside `<At fade={6}>`, the entire phone/browser bezel fades to 0 and back in at `36 s` (`b2PhoneA -> b2Shade`), `41 s` (`b2Shade -> b2PhoneB`), `115 s` (`b3Answers -> b4Docs`), and `132 s` (`b4Route -> b4Count`).
   - **Change:** Keep a persistent `FrameShell` around consecutive cuts on the same device (or use `fade={0}` on shared-frame cuts and crossfade only the inner media).

10. **`getStaticFiles()` repeated `Set` allocations, bundle size, and per-beat voice truncation**
    - `video/src/media.ts:7,13-19`: `names()` rebuilds `new Set(getStaticFiles().map(...))` on every `footageSrc`/`voiceSrc`/`hasFootage` call (~23 allocations per render pass) and doesn't strip any leading `/` (`replace(/^\/+/, "")`). Memoize the `Set` against the `getStaticFiles()` array reference so Studio stays live without repeated work. Also note `public/footage/*.mp4` is copied into Remotion's temp bundle on every render/still, which conflicts with the `"disk is tight"` constraint in `remotion.config.ts:7`.
    - `video/src/Demo.tsx:25-29` & `video/src/media.ts:15`: Per-beat `<Sequence durationInFrames={...}>` hard-cuts any `beat<n>.wav` that runs slightly over the beat window, and `voiceSrc` silently prefers `.mp3` over `.wav` even though `FOOTAGE.md:43` specifies WAV (an older `.mp3` shadows a newer `.wav`).

11. **Unclamped `Placeholder` zoom/pan during premount + `b5Evals` aspect mismatch**
    - `video/src/components/footage.tsx:79,88`: With `premountFor={fps}` (`time.tsx:38`), `frame` and `seconds - cut.from` are negative during premount, so `zoom` (`footage.tsx:88`) lacks `extrapolateLeft/Right: "clamp"` and `pan` (`footage.tsx:79`) yields negative `%`.
    - `video/src/scenes/Evals.tsx:74` & `footage.tsx:53,80`: Placeholder uses `objectFit: "cover"` while `RealClip` uses `"contain"` for `browser`. In the near-square `740 × 700` `b5Evals` box, a 16:9 `F09.mp4` will letterbox to `736 × 414` with thick ink bars, shrinking the checksum text.

---

### Low Severity (design-rule polish, consistency, judging criteria)

12. **Design-token & unit consistency (`AGENTS.md` §6)**
    - No banned AI slop (no raw hex outside `tokens.ts`, no em dashes, no pills/gradients/eyebrows/emoji). However, several files bypass `tokens.ts` with raw font sizes and easings: `Close.tsx:15` hardcodes `150` despite `size.number = 150` (`tokens.ts:79`); `trace.tsx:23` hardcodes `28` despite `size.source = 28`; raw `60, 64, 96, 200, 56, 40, 22, 20` and `size.body - 4` / `size.source + 4` appear across `Evals.tsx`, `Close.tsx`, `Title.tsx`, `trace.tsx`, and `footage.tsx`; easings are hardcoded in `time.tsx:55`, `paper.tsx:170`, and `Evals.tsx:17`.
    - `paper.tsx:167` (`CountUp`'s `delay` is in **frames**: `delay={12}` at `Evals.tsx:43`) vs `Evals.tsx:17` (`Bar`'s `delay` is in **seconds**: `delay={0.4}` at `Evals.tsx:41`). Standardize both to seconds.

13. **Minor `VOICEOVER.md` / `FOOTAGE.md` / `CRITERIA.md` alignment items**
    - `video/src/scenes/Close.tsx:14-23`: The voice-over highlights `"Local helpers earn by setting shops up"` (job-creation criterion in `playbook/CRITERIA.md`), but the on-screen business model card doesn't mention local helpers / JanAI Café.
    - `video/src/scenes/Evals.tsx:69`: `"A pretend distributor..."` reads informal next to `"Synthetic"` / `"simulation"` — match the deck wording if different.
    - `video/VOICEOVER.md` Beat 4 (`2:12`) still lists `F04` for the twin update instead of `F08-twin` (`FOOTAGE.md:41`, `timeline.ts:68`).
    - `video/src/assets.json:35`: `van-count.png` uses `stop-count-dark.png` while every other placeholder still is light-mode.
