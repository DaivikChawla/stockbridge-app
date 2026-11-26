# Decision: p05 clip script review (2026-11-26)

**Reviewed:** `docs/field/clip_script.md` and `clips_truth.csv`, for natural Hindi and Punjabi counter speech and for correct totals.

**Reviewers:**
- Gemini: answered ([gemini file](2026-11-26-p05-clip-script-gemini.md)).
- Codex: not run. The CLI's default model is refused on a ChatGPT account (same issue as p01; `scripts/ask-codex.sh` has no model option yet).

**Agreed / accepted:**
- No truth row is wrong; the four pack-unspecified clips (c01, c15, c19, c23) each fit only one pack at the amount paid. This matches our own script check against `stockbridge/catalogue.py`.
- c07: "..., haan ji" at the end sounds awkward in Punjabi. Changed to "... kissan jam de dyo ji".

**Rejected:**
- c06 `ਸਾਬਣ` vs Reading "sabun": kept. `ਸਾਬਣ` is the natural Punjabi word, and the speaker says it however they naturally would. The parser still matches "dettol".
