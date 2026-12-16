# FOOTAGE: what to record for the 3-minute video

**Who:** Amogh records; Daivik plays the owner; Parv drives the laptop and phone 2. **Status (16 Dec):** every clip is recorded. F04 to F09 and F08-twin are cut in. **F02** was recorded on 16 Dec (1:33, Sarvam speech) and cut to 45.5 s; see "How the 16 Dec F02 take was cut" below.
**Plan change (14 Dec, approved by Daivik):** there is no counter camera clip (F01), no separate notification-shade clip (F03) and no team clip (F10). The counter is **one continuous S24 screen recording with the microphone on** (F02), with the UPI notification shade pulled down inside the same take. Beat 6 shows a team title card instead of a clip.
**Goal:** every clip in one session of about 90 minutes, two takes each. The script these clips serve is `video/VOICEOVER.md`; the beats come from `docs/DEMO_SCRIPT.md`.
**Where the clips go:** the team's shared drive, folder `stockbridge-video/raw/`, named as below (for example `F05_take1.mp4`). Don't commit video to git. When a clip is in, tick it in the table at the end and add its link.

## Before you start (15 minutes)
1. **Pick the time.** Offers close when the van day starts, so **don't record F04 to F08 in the last hour before a Tuesday or a Thursday** (DEMO_SCRIPT).
2. **Server.** If the deployed server is up, use it (dashboard https://stockbridge-three.vercel.app; check the API at https://stockbridge-api-ur2b.azurewebsites.net/v1/readyz). If not, run the backend on the Mac and put every phone on the same Wi-Fi (Local mode). Either way, run `scripts/demo-reset.sh` first; it checks `/v1/readyz`. Reset again before each second take of F04 to F08.
3. **Dashboard.** Sign in again on the day (a sign-in lasts 12 hours). Open the Route book. Browser at 1440 px wide, zoom 100%, light theme, bookmarks bar hidden.
4. **S24 (shop app, Sri Sai Super Mart).** Charged; light theme, English; Do Not Disturb on so no personal notifications appear, but allow the UPI app's alerts; all notifications cleared; consents checked in Settings. Auto starts only when Daivik, as the owner, taps **Start** (the owner's consent is already given in Settings; the owner may tell the customer first, as a courtesy).
5. **Phone 2 (shop app, Manjunatha Provisions)** and **phone 3 (delivery app, the driver)**: signed in, charged, Do Not Disturb on.
6. **The customer's phone (Amogh's):** any UPI app, unlocked, the S24 owner's UPI saved as a payee, ₹80 ready (₹50 + ₹30). These are real payments; the money comes back to the team.
7. **Screen recording:** for **F02**, use the S24's own Samsung Screen recorder with the microphone on (see "F02: the counter take" below), so the customer's voice is in the clip. For the other phone clips, scrcpy on the Mac, one window per phone, `--no-audio`:
   ```bash
   scrcpy -s <S24 serial> --no-audio --record F05_take1.mp4
   ```
   Without scrcpy, record on the phone itself over USB (3 minutes at most per file), then pull the file:
   ```bash
   adb -s <S24 serial> shell screenrecord --bit-rate 12000000 /sdcard/F05_take1.mp4   # Ctrl-C to stop
   adb -s <S24 serial> pull /sdcard/F05_take1.mp4
   ```
   **Record the phone clips on the S24 and the real test phones.** Use the Android emulator only as a last resort for a clip that shows no payment and no speech (F05, F06, F08): the emulator has no real UPI notification and no microphone, so F02 must come from the S24.
   Dashboard: macOS screen recording (Shift-Cmd-5), the browser window only.
8. **Privacy.** Before recording, hide or crop any real UPI ID, phone number or bank name on screen, and the payer's name on the notification unless that person agreed. Whoever's voice is in F02 agrees to it being used.

## The clips
| ID | What and where | What to do, in order | Length | Used in |
|---|---|---|---|---|
| **F02** | S24 screen recording **with the microphone on**, one continuous take. **Staged:** team members play the customer and the owner. | See "F02: the counter take" below: the order, the real UPI payment, the notification shade pulled down, "Saved". The sound of this clip is used. | at least 50 s | Beat 2 |
| **F04** | Dashboard, screen recording | From the Route book: click **Run agent**. Wait for the plan. Open **Overview** (₹5,018 at risk, tagged Synthetic). Open **Agent log**, scroll slowly over Saw, Refused (bread, 2 days left, brand claim), Planned, Asked. Back to the Route book; click the Horlicks lot so the carton unfolds (6 and 3). | 60 s | Beat 3 |
| **F05** | S24 screen, scrcpy | Open the inbox: "9 × Horlicks 500 g won't sell here before expiry… Credit note ₹2,160." Hold 3 s. Tap **Approve**; let the stamp land. | 15 s | Beat 3 |
| **F06** | Phone 2 screen, scrcpy | Open the Horlicks offer ("6 × Horlicks 500 g… You sell about 3 a week"). Tap **Only N**, enter 3, confirm. Hold on "Accepted 3". | 20 s | Beat 3 |
| **F07** | Dashboard, screen recording | Open **Answer for owners** (Simulated): Mahaveer **No** to Bournvita, every other round-1 offer Yes. Show the Agent log's round 2: "Re-planning round 2 around the answers" and "Sri Sai Super Mart already agreed… not asking again". Answer round 2: New Hira Yes to 3 more Horlicks, Raghavendra Yes to 4 Bournvita. Open **Documents**: the credit note and invoices, "Draft for the accountant". | 50 s | Beats 3 and 4 |
| **F08** | Phone 3 (delivery app) screen, scrcpy; then the S24 | The route list re-orders, with the New Hira drop marked. Go to stop 1, Sri Sai Super Mart: tick the batch, count each Horlicks line 3, 3 and 3. On the S24, Daivik taps **Confirm**. Then about 7 s of the dashboard's **Stock by shop** page showing Sri Sai's Horlicks lot drop, as a separate recording (F08-twin). | 45 s | Beat 4 |
| **F09** | Dashboard, screen recording | Open **Impact and evals**. Scroll slowly over the checksum result so each label is readable. The video uses F09 only under the checksum numbers (the year-long backtest has its own card), so stop before the backtest and the speech-on-clips rows. | 20 s | Beat 5 |

**Into the video:** export each chosen take as `Fxx.mp4` into `video/public/footage/` (F08's dashboard insert as `F08-twin.mp4`); see `video/README.md` for trims, the voice files and `pnpm render:final`.

**Voice-over:** record separately, after the cut is roughly timed: a quiet room, a phone or laptop mic 20 cm away, one take per beat, WAV. Read from `video/VOICEOVER.md`.

## F02: the counter take (one S24 screen recording)
This is Daivik's shot list from issue #56 (14 Dec), with the timing the video needs.

**Prep (agent):**
- Reset the demo through the API. Set the S24 to **light theme, English, Do Not Disturb on**, and clear all notifications.
- Install the latest shop demo APK (7eb6922). Sign in as Sri Sai Super Mart.

**Mic test (agent, about 10 s):**
- Open Samsung Screen recorder with **Sound: Mic** (or "Media and mic"). Start it.
- Put the shop app in **Auto** mode. Say "two Parle-G and one Tata Salt".
- **Pass** if the app shows the heard words while the recorder runs. If the app hears nothing, set the recorder to **Sound: None** and retest. Note which setting worked. (With Sound: None the clip has no sound; the video still works, and the customer's lines show as subtitles only.)

**The take (a human must send the UPI payment; an agent cannot):**
1. Start the screen recording with the setting that passed. The app is in Auto mode on the counter screen.
2. A person says clearly, in English: "Three Parle-G and one Surf, please." Pause 2 s. (Daivik's list gives "two Parle-G and one Tata Salt" as an example.) This is the order the narration, the subtitles and the callouts use (₹50 = 3 × Parle-G ₹10 + Surf Excel ₹20). Any order from the demo catalogue works on the phone, but a different one means changing `VOICEOVER.md`, the subtitle rows in `src/timeline.ts` and the callouts in `src/scenes/Counter.tsx` to match.
3. From a team phone, send a **real UPI payment for exactly that bill's amount** (₹50 for the order above) to the S24.
4. When the notification arrives, pull the shade down for about 2 s, then go back. Wait until the bill shows **Saved**. Hold 3 s.
5. *(Optional, as a second take)* say an order, pay a **wrong** amount, and show the "Check the bill" question. Tap the right answer.
6. Stop the recording. Name the files `F02.mp4` (main take) and `F02b.mp4` (optional mismatch take).

**Timing, so one trim fits the narration.** The video plays 45 s of F02 in one piece from 0:20 (`F02_TRIM.b2` in `src/timeline.ts`); since script v2 (14 Dec) beat 1 no longer uses F02. In the cut, the customer speaks at 0:28, the shade is down from 0:36 to 0:41, "Saved ₹50" shows at 0:41, and the narration then talks about a second customer (0:47) and the "two baskets" question (0:52 to 1:02). So:
- In Auto, wait about 8 s before the customer speaks.
- Keep recording for **at least 40 s after the customer starts speaking**. `pnpm sync` reports a take that is too short for its trim.
- Best: do step 5 inside the same take, straight after step 4, with the script's second line, "One Surf and one Good Day, please.", paying ₹30, so the question in the narration is on screen. A separate `F02b.mp4` is kept on the drive but the video doesn't use it.

**Check before upload:** if the notification shows a real person's name or UPI ID, reply on issue #56 with the timestamps so they can be blurred. Upload to the same Drive folder and post the file IDs there.

## If something goes wrong while recording
- **The UPI alert doesn't arrive within 5 s:** ask whether the payment was sent. If it was, wait for the real alert; if it never comes, stop the take and start again after a reset. Use the demo panel's **Send as a Simulated bill** only if no money was sent, and then that take can't be used for F02.
- **Speech mishears:** stop and do the take again; don't fix the bill by hand on screen.
- **Anything crashes:** note the time, keep recording a few seconds, then reset and retake. Tell Parv the time so the log can be checked.

## How the 16 Dec F02 take was cut
The raw take runs 1:33; the video plays 45.5 s from 0:20, so `F02.mp4` is the cut file and `F02_TRIM.b2` is 0. The moments that matter play at normal speed with their sound; the waits are sped up and silent.

| Raw take | In the video | Speed | What shows |
|---|---|---|---|
| 1.0 to 10.5 s | 0:20.0 to 0:27.5 | 1.3x, silent | Start listening, consent line |
| 10.5 to 17.0 s | 0:27.5 to 0:34.0 | normal, with sound | First customer speaks; the words appear |
| 17.0 to 26.5 s | 0:34.0 to 0:35.5 | 6.3x, silent | Waiting for the payment |
| 26.5 to 42.5 s | 0:35.5 to 0:51.5 | normal, with sound | ₹50 UPI banner, bill Paid, second customer speaks |
| 42.5 to 59.0 s | 0:51.5 to 0:53.0 | 11x, silent | Live bill waits for the payment |
| 59.0 to 72.2 s | 0:53.0 to 0:56.5 | 3.8x, silent | ₹30 UPI banner, the two baskets |
| 72.2 to 73.2 s | 0:56.5 to 0:57.5 | normal, with sound | The owner taps Basket A |
| 73.2 to 79.2 s | 0:57.5 to 0:58.7 | 5x, silent | Undo countdown |
| 79.2 to 86.0 s | 0:58.7 to 1:05.5 | normal, with sound | ₹30 Paid, then the paid bills |

Sound: 80 Hz high-pass and FFT noise reduction (ffmpeg `highpass=f=80,afftdn=nr=14:nf=-48`), checked by loudness only, not by ear. The payer's name on both UPI banners is covered with the banner's own grey. The take was made with Sarvam speech; the app now defaults to the phone's own recognizer (ADR-005 update, 16 Dec).

## Tick list
| ID | Take used | Link | Notes |
|---|---|---|---|
| F02 | 16 Dec take, cut to 45.5 s | team drive | payer's name masked on both UPI banners; audio denoised |
| F02b (optional, not used) | | | |
| F04 | | | |
| F05 | | | |
| F06 | | | |
| F07 | | | |
| F08 | | | |
| F09 | | | |
