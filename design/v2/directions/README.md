# Directions A to E: rejected (3 Dec)

**Verdict (Daivik, 3 Dec):** the designs in this folder are rejected. They looked "very trash" and do not reach the bar. Don't build from them, don't pick from them and don't feed them to the panel as candidates. They stay here only as a record of what didn't work.

Instead, Daivik runs one open prompt in Claude Design: `design/v2/OPEN_PROMPT.md`. The research and the Codex and Gemini reviews behind it are in `docs/reviews/2026-12-04-design-prompt-decision.md`.

## Why they failed
1. **Too many restrictions.** This was Daivik's own diagnosis.
   - Every tool got the same long master brief: four fixed frames at fixed sizes, every string spelled out, a long banned list, plus a direction block and a fixed output contract.
   - That left no room for real design ideas. The tools filled in a form instead of designing.
2. **Every direction was pinned to the same four screens with the same content.** That made them easy to compare, but it pushed all of them toward the same layouts and the same weight.
3. **The defaults won anyway.** Anthropic's own guides say these models fall back on a house style without strong direction: cream backgrounds, serif headlines with italic accents, terracotta or amber accents, small monospace labels and pill buttons. A long list of rules doesn't stop that. Naming the specific patterns does.
4. **The old beige look was attached as a reference.** The model is very good at copying what it sees, so the anti-reference screenshots also pulled the work back toward the look we were trying to leave.
5. **Work stopped partway.** The A, B and C agents hit the usage limit mid follow-up. D failed twice in the Stitch MCP and was handed off. E was finished in Codex, but it was built on the same over-tight brief.

## What changed in the new prompt
- **Full creative freedom:** no fixed screens, sizes or format.
- **A wide spread:** four or five directions that disagree with each other, from familiar to risky.
- **A real moment:** each direction needs one genuinely hard moment that comes from what the agent does.
- **A new logo:** each direction makes its own from scratch. The old mark is dropped.
- **Defaults named, not a long ban list:** the model's default looks are named once and are off the table unless a direction says why it needs one.
- **No old screenshots up front:** the old look is described in words instead.
