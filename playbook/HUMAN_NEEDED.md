# HUMAN_NEEDED: what only a person can do

Autopilot adds items here and sends a notification. It removes an item once it's done. Newest items go at the top of the open list.

**Format:** `- [ ] (who) what is needed · why · how · blocks: <task IDs>`

## Open
- [ ] **(Daivik) Room for Android: about 8 GB free.**
  - **Why:** the Android SDK, the Gradle caches and the builds need it. Right now the Mac has 3.9 GB free.
  - **How:** pick one.
    - **(a)** Reply "clear caches". Autopilot deletes only data that rebuilds itself, about 14 GB: the npm cache (`npm cache clean --force`, 4.9 GB) and app caches in `~/Library/Caches`.
    - **(b)** Delete your own duplicates in Downloads: `archive-… 2`, `Minecraft-server 2`, the CubicLands zips (about 8 GB).
  - **Then:** autopilot installs the command-line Android SDK itself (`brew install --cask android-commandlinetools`, plus `sdkmanager` for the platform and build-tools). Android Studio isn't needed.
  - **Fallback:** Parv runs the A track on his laptop, using the same `/loop /autopilot` and pulling this repo.
  - **blocks:** 18 and the whole A track.
- [ ] **(Parv → Daivik) Secrets.**
  - **What:** values for `backend/.env` (`DATABASE_URL`, `JWT_SECRET`, `NVIDIA_API_KEY`, `SARVAM_API_KEY`, `FCM_CREDENTIALS_FILE` with its JSON, `LYZR_*` when ready), `google-services.json` for the Android apps, and `web/.env.local`.
  - **How:** Parv sends them privately. Daivik saves them in the files; never commit them.
  - **blocks:** local checks for c2 and 28–31, and push in 22.
- [ ] **(Daivik, when 18 starts) The S24.** Turn on USB debugging, plug it in, and accept the "Allow USB debugging" prompt on the phone. **blocks:** 19–26, 31, 32.
- [ ] **(Parv) Team voice clips and the speech eval** (from p17). Record the clips, then run `uv run python -m evals.report --only speech` with `SPEECH_CLIPS_DIR` set. **blocks:** honest speech numbers in 33.
- [ ] **(Amogh or Daivik) Vercel deploy of the dashboard** (steps in `web/README.md`). This needs a Vercel login. **blocks:** a public demo link for 33.

## Done
- [x] Design and logo final; Bengaluru demo; white delivery tile; autopilot merges (Daivik, 5 Dec).
