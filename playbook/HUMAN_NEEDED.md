# HUMAN_NEEDED: what only a person can do

Autopilot adds items here and sends a notification. It removes an item once it's done. Newest items go at the top of the open list.

**Format:** `- [ ] (who) what is needed · why · how · blocks: <task IDs>`

## Open
- [ ] **(Daivik) Allow applying migration 0005 to Supabase.** The shared database is at 0004 with 6 users still on `pa`. Merged code (#54) no longer accepts `pa`, so `cd backend && uv run alembic upgrade head` must run before the new API or a demo reset touches it. Autopilot's attempt was held for approval. **How:** run that command yourself, or tell the session "apply 0005". **blocks:** c2's local seed check, and any local API run against Supabase.
- [ ] **(Parv) Start the A track on his laptop (he starts fresh).**
  - Do `playbook/NEW_MACHINE.md` Part 1: Homebrew, `gh auth login`, clone, install Claude Code. About 10 minutes.
  - Paste the Part 2 text into Claude. Then click the sign-ins (Codex, agy, Firebase) and paste the keys from the Supabase, NVIDIA, Sarvam and Firebase websites when Claude asks.
  - **blocks:** 18 and the whole A track.
- [ ] **(Amogh and Parv) S24 time.** Book the S24 for the real-hardware checks: UPI notifications, microphone and haptics in 20–22, and the 31–32 runs. Autopilot A says when it needs it. **blocks:** the final checks only.
- [ ] **(autopilot W, in c2; the key is now on Daivik's Mac) Re-run the evals after c1** (Punjabi removed).
  - **What:** run `uv run python -m evals.report` in `backend/` with the key set. Then refresh the README Results from `REPORT.md`.
  - **Optional, in the same run:** swap the synthetic generator's last Punjabi filler words in `backend/evals/eval_capture.py` (`"veerji "`, `" te "`) for Hindi or English ones of the same list length.
  - **Why:** the LLM capture column and the LLM script-text column were measured before c1 changed the parser prompt and the clip script. They cannot be re-measured without the key.
  - **blocks:** honest LLM numbers in 33.
- [ ] **(Parv) Team voice clips and the speech eval** (from p17). The clip script's 8 Punjabi lines are now English (c1): record from the current `docs/field/clip_script.md`. Record the clips, then run `uv run python -m evals.report --only speech` with `SPEECH_CLIPS_DIR` set. **blocks:** honest speech numbers in 33.
- [ ] **(Amogh or Daivik) Vercel deploy of the dashboard** (steps in `web/README.md`). This needs a Vercel login. **blocks:** a public demo link for 33.

## Done
- [x] Secrets for the W track (`DATABASE_URL` via the aws-0 Mumbai session pooler, `JWT_SECRET`, `NVIDIA_API_KEY`, `SARVAM_API_KEY`) are in `backend/.env` on Daivik's Mac, each tested (Daivik, 5 Dec).
- [x] Design and logo final; Bengaluru demo; white delivery tile; autopilot merges (Daivik, 5 Dec).
- [x] Android runs on Parv's laptop with Android Studio, so no disk clean-up is needed on Daivik's Mac (Daivik, 5 Dec).
