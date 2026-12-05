# HUMAN_NEEDED: what only a person can do

Autopilot adds items here and sends a notification. It removes an item once it's done. Newest items go at the top of the open list.

**Format:** `- [ ] (who) what is needed · why · how · blocks: <task IDs>`

## Open
- [ ] **(Parv) Start the A track on his laptop (he starts fresh).**
  - Do `playbook/NEW_MACHINE.md` Part 1: Homebrew, `gh auth login`, clone, install Claude Code. About 10 minutes.
  - Paste the Part 2 text into Claude. Then click the sign-ins (Codex, agy, Firebase) and paste the keys from the Supabase, NVIDIA, Sarvam and Firebase websites when Claude asks.
  - **blocks:** 18 and the whole A track.
- [ ] **(Amogh and Parv) S24 time.** Book the S24 for the real-hardware checks: UPI notifications, microphone and haptics in 20–22, and the 31–32 runs. Autopilot A says when it needs it. **blocks:** the final checks only.
- [ ] **(Parv → Daivik) Secrets for the W track's local checks.**
  - **What:** the `DATABASE_URL`, `NVIDIA_API_KEY` and `SARVAM_API_KEY` lines of `backend/.env`, after Parv's setup.
  - **How:** Parv sends them privately. Daivik's autopilot puts them in `backend/.env` when Daivik pastes them into the chat; never commit them.
  - **blocks:** local checks for c2 and 28–30 (CI still runs without them).
- [ ] **(Parv or whoever has `NVIDIA_API_KEY`) Re-run the evals after c1** (Punjabi removed).
  - **What:** run `uv run python -m evals.report` in `backend/` with the key set. Then refresh the README Results from `REPORT.md`.
  - **Optional, in the same run:** swap the synthetic generator's last Punjabi filler words in `backend/evals/eval_capture.py` (`"veerji "`, `" te "`) for Hindi or English ones of the same list length.
  - **Why:** the LLM capture column and the LLM script-text column were measured before c1 changed the parser prompt and the clip script. They cannot be re-measured without the key.
  - **blocks:** honest LLM numbers in 33.
- [ ] **(Parv) Team voice clips and the speech eval** (from p17). The clip script's 8 Punjabi lines are now English (c1): record from the current `docs/field/clip_script.md`. Record the clips, then run `uv run python -m evals.report --only speech` with `SPEECH_CLIPS_DIR` set. **blocks:** honest speech numbers in 33.
- [ ] **(Amogh or Daivik) Vercel deploy of the dashboard** (steps in `web/README.md`). This needs a Vercel login. **blocks:** a public demo link for 33.

## Done
- [x] Design and logo final; Bengaluru demo; white delivery tile; autopilot merges (Daivik, 5 Dec).
- [x] Android runs on Parv's laptop with Android Studio, so no disk clean-up is needed on Daivik's Mac (Daivik, 5 Dec).
