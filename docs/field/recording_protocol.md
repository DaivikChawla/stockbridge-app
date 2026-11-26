# Recording protocol: team voice clips

We (Parv, Daivik, Amogh) record 30 short counter orders for the real-speech eval (PRD §4, T2; prompt 17).
They are **team-recorded, not real shop counters**. Every number that comes from them carries that label, with the sample size.

**Deadline:** all 30 clips in the shared folder by **4 Dec 2026**, so prompt 17 can run on 5 Dec.

## Who records what
| Speaker | Initial | Clips | Noisy | Quiet |
|---|---|---|---|---|
| Parv | P | c01 to c10 | c01, c03, c05, c07, c09 | c02, c04, c06, c08, c10 |
| Daivik | D | c11 to c20 | c11, c13, c15, c17, c19 | c12, c14, c16, c18, c20 |
| Amogh | A | c21 to c30 | c21, c23, c25, c27, c29 | c22, c24, c26, c28, c30 |

The lines are in [`clip_script.md`](clip_script.md). Read the rules at its top first.

## Setup
- **Phone:** your own phone, the built-in voice memo or recorder app. Default quality is fine; don't turn on noise reduction if the app has it.
- **Distance:** about 1 m from the phone, like a customer across a counter. Phone flat on a table, mic facing you.
- **Quiet clips:** an ordinary room with the fan on is fine. No music or TV.
- **Noisy clips:** play shop or street sound, or a Hindi news channel, from a second device (laptop or phone) about 2 m away, at a level you would talk over at a shop. Keep it on for the whole clip.
- Start recording, wait a second, say the line, wait a second, stop.

## Before you record all ten
Record your first clip, play it back from the start, and check that you can hear every item. Then record the rest.

## File names
`<clip_id>_<speaker initial>_<quiet|noisy>.m4a`

Examples: `c01_P_noisy.m4a`, `c12_D_quiet.m4a`, `c30_A_quiet.m4a`.

If your app saves another format (`.aac`, `.wav`, `.ogg`), keep it and only change the name before the dot. Don't convert.
If you re-record a clip, delete the old file so there is one file per clip id.

## Storage
- Upload to the team's **private** shared drive folder, shared with the three of us only.
- **Never commit audio to git.** `.gitignore` blocks common audio formats as a guard.
- Each of us puts the local path of the synced folder in our own `.env`:
  ```
  SPEECH_CLIPS_DIR=/path/to/your/synced/clips/folder
  ```
  `.env` is git-ignored. `.env.example` has the empty key only.

## Consent and privacy
- We are recording our own voices, for this project's eval only. Saying your lines is your consent; you can ask for your clips to be deleted at any time.
- Don't record anyone else, including people in the background. If someone walks in and talks, record the clip again.
- The clips are test data. They are not used for training and not shared outside the team.

## How the results are reported (prompt 17)
- Every metric says "measured on N team-recorded clips (not real shop counters)".
- The eval compares the parser alone with parser plus checksum, and reports item F1, silent-wrong rate and latency, split by quiet and noisy.
- No target is set in advance; we report what we measure.

## Checklist
- [ ] First clip played back and checked
- [ ] 10 clips recorded, 5 quiet and 5 noisy, matching the table
- [ ] File names follow the pattern
- [ ] Uploaded to the private folder
- [ ] `SPEECH_CLIPS_DIR` set in your `.env`
