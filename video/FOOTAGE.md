# FOOTAGE: what to record for the 3-minute video

**Who:** Amogh records; Daivik plays the owner; Parv drives the laptop and phone 2. **Status:** nothing recorded yet (12 Dec).
**Goal:** every clip in one session of about 90 minutes, two takes each. The script these clips serve is `video/VOICEOVER.md`; the beats come from `docs/DEMO_SCRIPT.md`.
**Where the clips go:** the team's shared drive, folder `stockbridge-video/raw/`, named as below (for example `F02_take1.mp4`). Don't commit video to git. When a clip is in, tick it in the table at the end and add its link.

## Before you start (15 minutes)
1. **Pick the time.** Offers close when the van day starts, so **don't record F04 to F08 in the last hour before a Tuesday or a Thursday** (DEMO_SCRIPT). Daylight helps F01.
2. **Server.** If the deployed server is up, use it (dashboard https://stockbridge-three.vercel.app; check the API at https://stockbridge-api-ur2b.azurewebsites.net/v1/readyz). If not, run the backend on the Mac and put every phone on the same Wi-Fi (Local mode). Either way, run `scripts/demo-reset.sh` first; it checks `/v1/readyz`. Reset again before each second take of F04 to F08.
3. **Dashboard.** Sign in again on the day (a sign-in lasts 12 hours). Open the Route book. Browser at 1440 px wide, zoom 100%, light theme, bookmarks bar hidden.
4. **S24 (shop app, Sri Sai Super Mart).** Charged; Do Not Disturb on so no personal notifications appear, but allow the UPI app's alerts; consents checked in Settings; counter in **Manual**, mic off. Auto starts only when Daivik, as the owner, taps **Start** (the owner's consent is already given in Settings; the owner may tell the customer first, as a courtesy).
5. **Phone 2 (shop app, Manjunatha Provisions)** and **phone 3 (delivery app, the driver)**: signed in, charged, Do Not Disturb on.
6. **The customer's phone (Amogh's):** any UPI app, unlocked, the S24 owner's UPI saved as a payee, ₹80 ready (₹50 + ₹30). These are real payments; the money comes back to the team.
7. **Screen recording:** scrcpy on the Mac, one window per phone. Use `--no-audio`; the counter's sound comes from the camera in F01.
   ```bash
   scrcpy -s <S24 serial> --no-audio --record F02_take1.mp4
   ```
   Without scrcpy, record on the phone itself over USB (3 minutes at most per file), then pull the file:
   ```bash
   adb -s <S24 serial> shell screenrecord --bit-rate 12000000 /sdcard/F02_take1.mp4   # Ctrl-C to stop
   adb -s <S24 serial> pull /sdcard/F02_take1.mp4
   ```
   **Record the phone clips on the S24 and the real test phones.** Use the Android emulator only as a last resort for a clip that shows no payment and no speech (F05, F06, F08): the emulator has no real UPI notification and no microphone, so F02 and F03 must come from the S24.
   Dashboard: macOS screen recording (Shift-Cmd-5), the browser window only.
8. **Privacy.** Before recording, hide or crop any real UPI ID, phone number or bank name on screen, and the payer's name on the notification unless that person agreed. Everyone in F01 and F10 agrees to appear.

## The clips
| ID | What and where | What to do, in order | Length | Used in |
|---|---|---|---|---|
| **F01** | Counter, filmed with a phone camera on a stand, landscape, 1080p. **Staged:** a team member plays the customer. | Wide shot of the counter with the S24 on its stand. Daivik: "Can the shop listen while you order?" Amogh: "Yes." Daivik switches to Auto and taps Start. Amogh: "Bhaiya, teen Parle-G ek Surf dena." Amogh pays ₹50 by UPI. Pause until "Saved ₹50" shows. Amogh: "Ek Surf, ek Good Day de do." Pays ₹30. Daivik taps **₹20**. Daivik taps Stop. Keep the room quiet; the sound of this clip is used. | 70 s | Beats 1 and 2 |
| **F02** | S24 screen, scrcpy, recorded **at the same time** as F01 | Nothing extra: record the whole of F01 from Manual to Stop. It must show the chips appearing, the real UPI notification, "Saved ₹50", the "Surf ₹10 or ₹20?" question, the tap, "Saved ₹30" and the mic going off. | 70 s | Beat 2 |
| **F03** | S24 notification shade, scrcpy (can be a separate short take) | Pull down the shade right after the ₹50 payment lands, so the real UPI notification is readable. This is the proof that the listener reads a real alert. | 8 s | Beat 2 |
| **F04** | Dashboard, screen recording | From the Route book: click **Run agent**. Wait for the plan. Open **Overview** (₹5,018 at risk, tagged Synthetic). Open **Agent log**, scroll slowly over Saw, Refused (bread, 2 days left, brand claim), Planned, Asked. Back to the Route book; click the Horlicks lot so the carton unfolds (6 and 3). | 60 s | Beat 3 |
| **F05** | S24 screen, scrcpy | Open the inbox: "9 × Horlicks 500 g won't sell here before expiry… Credit note ₹2,160." Hold 3 s. Tap **Approve**; let the stamp land. | 15 s | Beat 3 |
| **F06** | Phone 2 screen, scrcpy | Open the Horlicks offer ("6 × Horlicks 500 g… You sell about 3 a week"). Tap **Only N**, enter 3, confirm. Hold on "Accepted 3". | 20 s | Beat 3 |
| **F07** | Dashboard, screen recording | Open **Answer for owners** (Simulated): Mahaveer **No** to Bournvita, every other round-1 offer Yes. Show the Agent log's round 2: "Re-planning round 2 around the answers" and "Sri Sai Super Mart already agreed… not asking again". Answer round 2: New Hira Yes to 3 more Horlicks, Raghavendra Yes to 4 Bournvita. Open **Documents**: the credit note and invoices, "Draft for the accountant". | 50 s | Beats 3 and 4 |
| **F08** | Phone 3 (delivery app) screen, scrcpy; then the S24 | The route list re-orders, with the New Hira drop marked. Go to stop 1, Sri Sai Super Mart: tick the batch, count each Horlicks line 3, 3 and 3. On the S24, Daivik taps **Confirm**. Then about 7 s of the dashboard's **Stock by shop** page showing Sri Sai's Horlicks lot drop, as a separate recording (F08-twin). | 45 s | Beat 4 |
| **F09** | Dashboard, screen recording | Open **Impact and evals**. Scroll slowly over the checksum result so each label is readable. The video uses F09 only under the checksum numbers (the year-long backtest has its own card), so stop before the backtest and the speech-on-clips rows. | 20 s | Beat 5 |
| **F10** | Phone camera, landscape | The three of us at the counter table, looking at the camera, 8 s. No talking needed. | 8 s | Beat 6 |

**Into the video:** export each chosen take as `Fxx.mp4` into `video/public/footage/` (F08's dashboard insert as `F08-twin.mp4`); see `video/README.md` for trims, the voice files and `pnpm render:final`.

**Voice-over:** record separately, after the cut is roughly timed: a quiet room, a phone or laptop mic 20 cm away, one take per beat, WAV. Read from `video/VOICEOVER.md`.

## If something goes wrong while recording
- **The UPI alert doesn't arrive within 5 s:** ask whether the payment was sent. If it was, wait for the real alert; if it never comes, stop the take and start again after a reset. Use the demo panel's **Send as a Simulated bill** only if no money was sent, and then that take can't be used for F03.
- **Speech mishears:** stop and do the take again; don't fix the bill by hand on camera.
- **Anything crashes:** note the time, keep recording a few seconds, then reset and retake. Tell Parv the time so the log can be checked.

## Tick list
| ID | Take used | Link | Notes |
|---|---|---|---|
| F01 | | | |
| F02 | | | |
| F03 | | | |
| F04 | | | |
| F05 | | | |
| F06 | | | |
| F07 | | | |
| F08 | | | |
| F09 | | | |
| F10 | | | |
