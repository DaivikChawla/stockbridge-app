# p50 video motion pass: plan (14 Dec 2026)

Brief: the signature motion pass on the 3-minute demo video (`video/` only). Frozen: narration, caption rows,
voice windows, numbers, honesty labels, beat boundaries, F02 timing, the paper look. `pnpm -C video test` must
pass with no caption or VOICEOVER change.

## Build order
1. `src/design.ts`: extend `motion` with the new timings (entrance 20, flight 30, camera 40 to 90, exit 12), the
   device tilt (rotateX 9 deg, perspective 1900 px), kinetic words (rise 16 px, blur 6 px, stagger 3 frames),
   the stamp (1.15 to 1, 2-frame ink spread, 1 px shake), parallax depths (0.92, 1, 1.04).
2. `components/camera.tsx`: one desk camera (scale and focus point, eased keyframes) with parallax layers;
   `components/kinetic.tsx` (word build), `components/ink.tsx` (hand-drawn box path, drawn arrows),
   `components/flight.tsx` (shared element: rect to rect along an eased path, CameraMotionBlur while moving).
3. Scenes in order, one hero motion each:
   - Title: logo strokes draw on, promise writes, the sheet lifts off (rotateX + shadow) onto the desk.
   - Hook: camera close on the expiring shelf, travels the kilometre to the sold-out shelf (whose jar slot is
     empty), pulls back; "Nobody sees both shelves. Stockbridge does." builds word by word; "Stockbridge does."
     lands with weight, scale .96 to 1 and a red hairline; the Horlicks jar glides along an ink arc into the
     empty slot. Loop: arrows and arrowheads draw as one stroke.
   - Counter: Heard and Paid stack, then assemble into the bill (the check card); on save the bill flies into the
     phone. Paid stamp with ink spread.
   - Counter to Agent: match cut. The camera pulls back from the phone; the dashboard grows out of the phone's rect.
   - Agent: device tilt entrances; each ledger row is born from the highlight: an ink line draws from the
     highlighted UI row to the ledger, then the row writes in.
   - Van: a schematic route beside the phone: the line draws through 3 stops (from the footage: Sri Sai Super
     Mart, Basava General Stores, Sri Lakshmi Stores, then "5 more to JP Nagar"), "+8 Horlicks" joins stop 1,
     the van glyph drives to stop 1, stop 1 ticks when the owner confirms.
   - Evals: label words build; 46 lands heavy; 0 lands beside it and 46 dims to 35%.
   - Close: the dark sheet slides back over the desk, the logo settles, the URL writes on. Hold.
4. Highlights everywhere become ink strokes with a 1 to 2 px hand-drawn wobble.
5. Check: 8-frame strips over each hero motion, half-size stills, two self-critique passes, full render,
   before/after contact sheets, a 10 s showcase clip.

## Risks
- Motion blur multiplies render cost: only around small flying elements (no video inside).
- 3D tilt softens text: tilt only on entrances; at rest the transform is exactly none.
- Measuring ledger rows: use offsetTop (not affected by Remotion's preview scale).
