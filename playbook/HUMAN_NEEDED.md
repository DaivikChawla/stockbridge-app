# HUMAN_NEEDED: what only a person can do

Autopilot adds items here and sends a notification. It removes an item once it's done. Newest items go at the top of the open list.

**Format:** `- [ ] (who) what is needed · why · how · blocks: <task IDs>`

## Open
- [ ] **(Daivik, or autopilot W with Daivik's OK) Reset the demo on Supabase after c2 merges.** Supabase still holds the Patiala names; c2 moved the seed to Bengaluru (same ids, new names). Runners must not write to the shared database (Parv's Android track uses it). **How:** `cd backend && uv run python -m app.seed.load --today <demo day>` (or `POST /v1/demo/reset` as the demo admin), then sign in again on the dashboard, which caches the old names. **blocks:** Bengaluru names on the live demo.
- [ ] **(Parv) Finish the A-track keys on his laptop.** The tools, `gh`, Codex and agy are set up, and 18 ran there (#58). Still missing: `backend/.env` (`DATABASE_URL`, `JWT_SECRET`, `NVIDIA_API_KEY`, `SARVAM_API_KEY`) and the Firebase credentials. **How:** paste them into the Claude session; never commit them. **blocks:** the live WebSocket check (18 only tested against a mock server), real data in 19–26, push in 22.
- [ ] **(Daivik, optional) Let headless agy run its tools.** `agy -p` is denied tool permission in autopilot runs, so Gemini returns nothing; a fresh reviewer subagent stands in. **blocks:** nothing; Gemini second opinions only.
- [ ] **(Amogh and Parv) S24 time.** Book the S24 for the real-hardware checks: UPI notifications, microphone and haptics in 20–22, and the 31–32 runs. From 18 (#58): install the demo build, check 120 Hz, haptics, predictive back and the launcher icon on its mask, and run `./gradlew :app-shop:generateReleaseBaselineProfile`. Autopilot A says when it needs it. **blocks:** the final checks only.
- [ ] **(Parv) Team voice clips and the speech eval** (from p17). The clip script's 8 Punjabi lines are now English (c1): record from the current `docs/field/clip_script.md`. Record the clips, then run `uv run python -m evals.report --only speech` with `SPEECH_CLIPS_DIR` set. **blocks:** honest speech numbers in 33.
- [ ] **(Amogh or Daivik) Vercel deploy of the dashboard** (steps in `web/README.md`). This needs a Vercel login. **blocks:** a public demo link for 33.

## Done
- [x] Parv's laptop runs the A track: toolchains on the T7, `gh`, Codex and agy signed in (Parv, 5 Dec).
- [x] Migration 0005 applied to the shared Supabase database: now at 0005, no users left on `pa` (Daivik approved, 5 Dec).
- [x] Evals re-run after c1 with the NIM key; README Results refreshed; the last Punjabi fillers swapped (autopilot c2, 5 Dec).
- [x] Secrets for the W track (`DATABASE_URL` via the aws-0 Mumbai session pooler, `JWT_SECRET`, `NVIDIA_API_KEY`, `SARVAM_API_KEY`) are in `backend/.env` on Daivik's Mac, each tested (Daivik, 5 Dec).
- [x] Design and logo final; Bengaluru demo; white delivery tile; autopilot merges (Daivik, 5 Dec).
- [x] Android runs on Parv's laptop with Android Studio, so no disk clean-up is needed on Daivik's Mac (Daivik, 5 Dec).
