# Blind design panel: 19 directions (5 Dec)

> **Superseded for the base choice.** Daivik wanted a preference on look and feel only, but this brief scored mostly function: counter clarity, agent judgement and buildability. A second, look-only panel (`design/v2/panel/BRIEF-look.md`) replaces these ranks. The function notes below still help when the chosen look is built.

## How it was run
- Codex (`gpt-6.2-sol`, high) and Gemini (Antigravity) each reviewed all 19 directions on their own.
- **What they got:** the same folder, outside the repo. It held:
  - the brief (`design/v2/panel/BRIEF.md`);
  - a still image of every board;
  - the live HTML;
  - a Playwright helper (`tools/play.mjs`) to click through the interactions and capture frames.
- **What they didn't get:** the team's ranking, any notes from Claude, or which tool made which direction. The sets were labelled 1 to 4.
- **What they tested:** both clicked through the interactive boards in headless Chrome.
- **What it found:** a few boards had buttons that do nothing (Barni shop, Chase, and the phone actions in Mandi, Kaanch and Rishta).
- **Full reviews:** `2026-12-05-design-panel-codex.md` and `2026-12-05-design-panel-gemini.md`.

## Ranks side by side (lower is better)

| Direction | Codex | Gemini | Sum | Made by | Team pick? |
|---|---:|---:|---:|---|---|
| Mandi | 2 | 2 | **4** | Claude, round 3 | yes |
| Pados | 4 | 4 | **8** | Claude, round 2 | no |
| Fuse | 5 | 5 | **10** | Claude, round 1 | no |
| Crease | 1 | 10 | 11 | Codex | yes |
| Loop | 12 | 1 | 13 | Claude, round 1 | no |
| Bahi | 8 | 6 | 14 | Claude, round 1 | yes (team's 1st) |
| Kaanch | 6 | 8 | 14 | Claude, round 3 | yes |
| Bol | 15 | 3 | 18 | Claude, round 1 | no |
| Clickfit | 3 | 16 | 19 | Codex | no |
| Docket | 7 | 13 | 20 | Claude, round 1 | no |
| Almari | 11 | 12 | 23 | Claude, round 2 | yes |
| Barni | 14 | 9 | 23 | Claude, round 3 | yes |
| Chase | 18 | 7 | 25 | Claude, round 3 | no |
| Rushes | 10 | 17 | 27 | Codex | no |
| Graft | 9 | 19 | 28 | Codex | no |
| Mausam | 17 | 11 | 28 | Claude, round 2 | no |
| Chaal | 16 | 14 | 30 | Claude, round 2 | no |
| Tarazu | 13 | 18 | 31 | Claude, round 2 | no |
| Rishta | 19 | 15 | 34 | Claude, round 3 | no |

**Two possible biases:**
- **Self-preference.** Codex placed its own four directions at 1, 3, 9 and 10. Gemini, which had no entry of its own, placed the same four at 10, 16, 17 and 19. Codex didn't know which ones were its own, but its taste may still lean toward its own style.
- **Format.** Set 4 (the Codex directions) was built as full, clickable pages. Sets 1 to 3 were canvas boards, some with fixed states. That helps set 4 on "buildable" and "counter clarity".
- **What it means:** read Codex's Crease-first with caution.

## Where both reviewers agree
**The elements both named as the best:**
- **The Mandi live re-clear.** Approvals held and not re-asked, the leftover split into new asks, every pack accounted for, and "0 owners asked twice". This is the strongest single agreement.
- **Pados editing the plan in place.** One row flashes, the others stay, with "kept" lines across v1 to v3.
- **The Fuse slider against the expiry "wall".** It shows why 10 is the right number, not 8 or 12.
- **Kaanch's rejected plans with their reasons.** It answers "is this a real planner?"
- **The Crease counter.** Real pack photos in two big basket cards, with one tap to close the sale.
- **The Bahi counter.** One tap closes the sale, the shelf counts update in place, and "Wrong one, reopen" undoes it. The `Take only 9` chit, where the button label rewrites itself, also came up.

**What both said to drop or fix:**
- **Bahi's red handwriting.** It's slow to read and won't read from a distance.
- **The cream, serif, italic and small-mono look.** Both named Graft, Docket, Chaal and Bahi; Gemini added Crease and Pados to a lesser degree.
- **Almari's camera shelf recognition.** A prototype can't deliver it, so cut it.
- **Dense projector boards.** Kaanch's trace, Docket's columns and Almari's grid need a condensed stage view.
- **Untested timings and odds.** Label precise "0.38 s" timings and confidence percentages as seeded or simulated unless measured. Keep the planner deterministic so the re-plan really is fast.
- **Accessibility.** Never show a state by colour alone. Make the delivery app light and high-contrast, never dark, for use in the sun.

## Where they disagree
- **The base.**
  - Codex chose Crease: carton, kraft and big numbers.
  - Gemini chose Loop: a light, high-contrast transit-line system with navy, magenta and teal, and a two-tab projector view.
  - Each put the other's base in 10th to 12th place.
- **Bol:** 3rd for Gemini (the best outdoor driver screen), 15th for Codex (heavy on voice).
- **Clickfit, Graft and Rushes:** Codex placed them mid to high, Gemini near the bottom.

## Against the team's picks
- **Mandi** and **Kaanch** are backed by both reviewers.
- **Bahi**'s counter and chit interactions are praised by both. Its look is not: both put it 6th to 8th, mainly because of the handwriting and density. That matches Claude's earlier note: keep Bahi's behaviours, not its ledger look.
- **Almari** and **Barni** placed 9th to 14th.
- **Pados** and **Fuse** were not team picks, but both reviewers put them in the top 5. Neither reviewer picked Loop or Bol consistently.

## Decision for Daivik (not taken by Claude)
1. **The base:**
   - Bahi, with its look reworked (the team's first);
   - Crease (Codex);
   - Loop (Gemini);
   - Mandi (the only direction both reviewers placed in their top 2).
2. **What to fold in.** Whatever the base, the elements both reviewers agree on are:
   - the counter: Bahi's undo plus Crease's photos;
   - Mandi's re-clear;
   - Pados's in-place edit;
   - Fuse's wall slider;
   - Kaanch's rejected plans;
   - Almari's Without/With toggle.
3. **Whether to add Pados and Fuse** to the pick list.
