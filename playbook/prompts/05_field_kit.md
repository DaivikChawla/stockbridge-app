# 05 · Voice-clip kit (team-recorded speech test data)

**Who:** Parv (Daivik and Amogh record clips too).
**When:** kit on 26 Nov; clips recorded by 4 Dec, before evals v2 (17).
**Tool:** Claude Code for the kit; the three of us record.
**Depends on:** 01.
**Criteria moved:** T2 Quality of AI (real-speech eval), C1.

**Decision, 26 Nov 2026:** no field interviews with kirana owners or distributors. We don't have the time to visit shops. Consequences:
- E1 (problem relevance) rests on desk research in `docs/research/MARKET.md`. The deck says so honestly; expect a lower E1 score.
- E3 pricing stays an ESTIMATE, not validated with distributors.
- The speech eval uses clips the three of us record, labelled "team-recorded, not real shop counters".

If a shop or distributor conversation happens by chance, note it in `docs/field/notes/` with the notes template and label it as one conversation, not a study.

## Paste into Claude Code
```text
Read AGENTS.md, docs/PRD.md (section 4, T2 real-speech eval), stockbridge/catalogue.py and stockbridge/capture.py.
Create docs/field/ with:
1. clip_script.md: 30 short counter orders for the speech test.
   - Only items and prices from stockbridge/catalogue.py, said the way owners say them (the aliases and local names).
   - Mix: 12 Hindi, 8 Punjabi, 10 code-mixed Hindi-English. 1 to 4 items each; include quantities, pack sizes, one or two corrections ("nahi, do wala"), and filler words.
   - For each order: an id (c01 to c30), the line to read, and the true items, quantities and total amount.
2. clips_truth.csv: the same 30 orders as clip_id, items (item_id:qty;...), total_amount. This is the ground truth prompt 17 reads.
3. recording_protocol.md: how the three of us record.
   - Each person records 10 orders on their own phone (voice memo app), at counter distance (about 1 m).
   - Half with background noise (a shop or street sound played from a second device, or TV), half quiet; note which.
   - File names: <clip_id>_<speaker initial>_<quiet|noisy>.m4a.
   - Storage: a private shared drive folder, never in git. Its path goes in .env as SPEECH_CLIPS_DIR.
   - Every result from these clips is labelled "team-recorded, not real shop counters".
4. notes_template.md: for any chance conversation with a shop owner or distributor (date, shop type, area, no names unless consented, what we heard, what we change).
5. Add SPEECH_CLIPS_DIR= to .env.example with a comment (placeholder only).
Update PROGRESS.md, commit on p05-voice-clips, push, open a PR.
```

## Recording (human)
- Each of us records our 10 orders, the same day if possible. Check one file plays before recording the rest.
- Upload to the private drive folder and share it with the team only.

## Done when
- [ ] `docs/field/clip_script.md`, `clips_truth.csv`, `recording_protocol.md` and `notes_template.md` are merged.
- [ ] 30 clips recorded by the three of us and stored privately, not in git.
- [ ] `SPEECH_CLIPS_DIR` added to `.env.example` (path placeholder only).
