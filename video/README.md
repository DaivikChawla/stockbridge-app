# video/

The 3-minute demo video for the prototype round, made with [Remotion](https://www.remotion.dev/) (task 33b).

- `VOICEOVER.md`: the script, beat by beat, with timings, on-screen text and the source of every number.
- `FOOTAGE.md`: the clips to record (F01 to F10), and a tick list.
- `src/timeline.ts`: the whole cut in one file: beats, every use of every clip, and the voice lines that become captions.

The video renders today with **placeholders**: where a clip is missing, its slot shows existing stills from `docs/screens/` and the deck, with a dashed red border and "Placeholder Fxx" in the corner. Drop the real clips in and render again; nothing else changes.

## Set up (once)
Needs Node 22+ and pnpm. From the repo root:

```bash
cd video
pnpm install
```

Rendering uses the Playwright headless Chromium already on the Mac (`~/Library/Caches/ms-playwright/chromium_headless_shell-*`), so Remotion does not download its own browser. To use another browser, set `REMOTION_BROWSER=/path/to/chrome`. If neither exists, Remotion downloads one (about 90 MB).

`pnpm studio`, `pnpm still` and `pnpm render` first run `pnpm sync`, which copies the fonts, the logo and the placeholder stills into `public/` (git-ignored copies) and lists the footage and voice it finds.

## Preview
```bash
pnpm studio          # opens Remotion Studio in the browser; scrub the timeline
```
After dropping in a file, refresh the Studio page.

## Drop in the footage
1. Export each chosen take as H.264 MP4 (what scrcpy, `adb shell screenrecord` and phone cameras give you).
2. Name it by its clip ID and put it in `video/public/footage/`:

   | File | What |
   |---|---|
   | `F01.mp4` | the counter, phone camera, landscape, **with sound** (the customer's lines are used) |
   | `F02.mp4` | S24 screen during the sale |
   | `F03.mp4` | S24 notification shade with the real UPI alert |
   | `F04.mp4` | dashboard: Run agent, Overview, Agent log, the Horlicks carton |
   | `F05.mp4` | S24: the Horlicks offer, Approve |
   | `F06.mp4` | phone 2: Only 3 |
   | `F07.mp4` | dashboard: Answer for owners (Simulated), round 2, Documents |
   | `F08.mp4` | delivery app: route re-ordered, stop 1 counts, then the S24 confirm |
   | `F08-twin.mp4` | dashboard: about 7 s of Stock by shop as the batch drops |
   | `F09.mp4` | dashboard: Impact and evals, the checksum part |
   | `F10.mp4` | the team, 8 s |
3. Run `pnpm sync`. It prints each clip's length, codec and size, and the ones still missing.

The footage folder is git-ignored: clips stay on the shared drive (`stockbridge-video/raw/`), never in git.

## Choose the moment of each clip (trim)
A clip can be used more than once. Each use is one entry in `cuts` in `src/timeline.ts`:

```ts
b2PhoneB: { clip: "F02", from: 41, to: 65, trim: 21, ... },
```
- `from` and `to`: where it sits in the video, in seconds (41 s to 65 s here).
- `trim`: the second of the raw clip that plays at `from`. Work it out from one moment you can see: `trim = (its time in the raw clip) - (its time in the video - from)`. Example: "Saved ₹50" is at 0:47 in your F02 recording and should show at 0:41 in the video, where this use starts (`from: 41`), so `trim: 47`.
- Check it in Studio, then render.

**F01 and F02 stay in sync.** The counter camera (F01) and the S24 screen (F02) are recorded at the same time, so beat 2 cuts them together: set the two F01 trims (`counterA`, `counterB` in `timeline.ts`) and one offset, `F02_MINUS_F01` (the time of one visible moment, such as the "Saved ₹50" chit, in F02 minus its time in F01). Every F02 trim follows. If the customer's lines move, move `counterSoundFull` (when F01's sound is full) and the two subtitle rows with them.

`pnpm sync` checks each clip: a video stream, sound on F01, and enough length for its latest trim plus its slot. `pnpm render:final` stops on any of these.

## Swap a clip
- **Another take:** replace the file (same name) and check the `trim` of its uses.
- **Another clip in a slot:** change `clip` in that entry of `cuts` (for example `"F04"` to `"F07"`), and its `trim`.
- **Another still as the placeholder:** add the file to `src/assets.json` and name it in the entry's `stills`.

## Add the voice
Record in a quiet room, phone or laptop mic 20 cm away, reading `VOICEOVER.md` (see `FOOTAGE.md`). Then either:
- one file timed to the finished cut: `video/public/voice/voiceover.mp3` (or `.wav`), starting at 0:00; or
- one file per beat: `voice/beat1.mp3` to `voice/beat6.mp3`, each placed at its beat start (0:02, 0:20, 1:05, 1:55, 2:25, 2:45) and never cut off. Leave silence in the beat 2 take where the customer speaks (0:28 to 0:35 and 0:47 to 0:52), and keep each take inside its beat.

`voiceover` wins if both exist. With no voice file the video plays with captions only. Voice files may be committed (the root `.gitignore` allows sound files under `video/`).

F01's own sound plays at full volume while the customer speaks (`counterSoundFull` in `timeline.ts`) and at 15% under the narration.

## Captions
Every voice line in `timeline.ts` (`voiceRows`) is burned in at the bottom, split into short captions timed inside its row. The customer's Hindi lines show as English subtitles. If you re-time the voice, move the row's `start` and `end`; the captions follow. `pnpm check` fails if a narrator line no longer matches `VOICEOVER.md` word for word.

## Render
```bash
pnpm render         # out/stockbridge-demo.mp4, with placeholders where clips are missing
pnpm render:final   # the same, but stops if any clip or the voice is missing (use this for the submission)
pnpm still -- StockbridgeDemo out/frame.png --frame=1800   # one frame (here 1:00)
```
The output is 1920 x 1080, 30 fps, H.264, 3:00. A full render takes about 5 minutes on an M2 laptop. `video/out/` is git-ignored.

## Checks
```bash
pnpm test           # TypeScript, plus the content rules: no em dashes, no "pending",
                    # no raw colours outside tokens.ts, captions match VOICEOVER.md
```

## How it is built
- `src/numbers.ts`: every number on screen and in the captions, with its label and source. Change a figure there; `pnpm check` warns while `VOICEOVER.md` still has the old one.
- `src/tokens.ts` reads `design/tokens.json` (design v2, ADR-021). Paper page, ledger rules, red margin rule, Anek and Kalam, as in the deck.
- `src/scenes/`: one file per beat (`Title`, `Problem`, `Counter`, `Agent`, `Van`, `Evals`, `Close`).
- `src/components/`: the paper objects (tags, callout chits, the red hand, the Paid stamp, counting numbers, the red-pen ring), the footage slot and its frames, the caption band and the agent's step list.
- Proof callouts that only make sense over real footage (such as "Real UPI notification") are hidden while that clip is a placeholder.
