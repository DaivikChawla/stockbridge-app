# HUMAN_NEEDED: what only a person can do

Autopilot adds items here and sends a notification. It removes an item once it's done. Newest items go at the top of the open list.

**Format:** `- [ ] (who) what is needed · why · how · blocks: <task IDs>`

## Open
- [ ] **(Parv) Set up the A track on his laptop.**
  1. Install Android Studio. Then `git clone` the repo, or `git pull` it.
  2. Follow `playbook/LAPTOP_SETUP.md` §2–3 and run `bash scripts/setup-tools.sh`.
  3. Sign in to his own Claude, Codex (free is fine) and agy.
  4. Put the secrets in `backend/.env` and `web/.env.local`, and add `google-services.json`.
  5. Create an emulator with Google Play (API 37).
  6. Run `claude`, then `/model opus`, then `/loop /autopilot A`.
  - **blocks:** 18 and the whole A track.
- [ ] **(Amogh and Parv) S24 time.** Book the S24 for the real-hardware checks: UPI notifications, microphone and haptics in 20–22, and the 31–32 runs. Autopilot A says when it needs it. **blocks:** the final checks only.
- [ ] **(Parv → Daivik) Secrets for the W track's local checks.**
  - **What:** values for `backend/.env` (`DATABASE_URL`, `JWT_SECRET`, `NVIDIA_API_KEY`, `SARVAM_API_KEY`, `FCM_CREDENTIALS_FILE` with its JSON, `LYZR_*` when ready), `google-services.json` for the Android apps, and `web/.env.local`.
  - **How:** Parv sends them privately. Daivik saves them in the files; never commit them.
  - **blocks:** local checks for c2 and 28–30 (CI still runs without them).
- [ ] **(Parv) Team voice clips and the speech eval** (from p17). Record the clips, then run `uv run python -m evals.report --only speech` with `SPEECH_CLIPS_DIR` set. **blocks:** honest speech numbers in 33.
- [ ] **(Amogh or Daivik) Vercel deploy of the dashboard** (steps in `web/README.md`). This needs a Vercel login. **blocks:** a public demo link for 33.

## Done
- [x] Design and logo final; Bengaluru demo; white delivery tile; autopilot merges (Daivik, 5 Dec).
- [x] Android runs on Parv's laptop with Android Studio, so no disk clean-up is needed on Daivik's Mac (Daivik, 5 Dec).
