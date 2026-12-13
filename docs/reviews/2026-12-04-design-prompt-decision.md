# Decision: the Claude Design prompt (4 Dec)

**Inputs:**
- **Codex** (highest effort, live web search): `2026-12-04-design-prompt-codex.md` (kept in the private repository only, with the Gemini transcript).
- **Gemini** (agy, web search): `2026-12-04-design-prompt-gemini.md`. The first run failed because it tried a shell command that headless mode blocks. The second run had the context inline and worked.
- **Claude's research:** `design/v2/PROMPT_RESEARCH.md`, plus Anthropic's frontend-design skill (github.com/anthropics/skills, `skills/frontend-design/SKILL.md`).
- **Daivik's direction:**
  - full creative freedom, no restrictions;
  - four or five directions;
  - a new logo;
  - English is the main language; Punjabi removed; Hindi and Kannada later;
  - the team picks the winner.

## Both reviewers agree, so we act on these
1. **Attach nothing to the first prompt.**
   - CONTENT.md still picks four scenes and scripts their words.
   - The old screenshots pull the layout back, because Opus copies what it sees.
   - The old logo is thrown away.
   - The pack shots pull colour and layout toward product cards, so they come after the team picks. They stay approved for the product.
2. **Keep the product's behaviours; drop the fixed numbers and quotes.** "9 Horlicks", "2 days", "₹30", "only 3, not 7" and "Surf ₹10 or ₹20?" become fixtures that every direction repeats. The behaviours are what make Stockbridge distinctive:
   - it refuses a move and drafts a claim instead;
   - an owner can counter-offer, and the agent re-plans without asking anyone else again;
   - the UPI amount checks the bill.
3. **Say plainly that the UI is in English.**
4. **Don't prescribe where the logo is shown.** A new logo per direction is enough.
5. **Say "don't rank, the team chooses".**
6. **Keep:**
   - the stakes (stage, S24, projector, judges who've seen dozens of dashboards);
   - "directions that genuinely disagree";
   - "from familiar to risky";
   - one signature moment per direction.
7. **Cut "reads numbers well, reads text slowly".** Codex's reason: it assumes literacy. Replace it with the real attention problem: a customer is being served while the next one waits.

## Only one reviewer raised these; judged on merit
- **The list of AI default looks.**
  - Codex: cut it, and use it later only for a pattern that actually repeats.
  - Gemini: keep a tighter version.
  - Anthropic's prompting guide supports both: name the patterns, and "work iteratively: check which styles the first result used instead, and extend the list if needed".
  - **Decision:** leave it out of the first prompt, because Daivik asked for no restrictions, and make it the first follow-up if defaults show up. That costs one message and keeps round 1 free.
- **"Go straight into designing, no clarifying questions; finish every direction in full"** (Gemini). **Accepted.** It isn't a design limit; it stops the run from stalling or stopping early.
- **"We should be able to tell the directions apart with names and logos covered"** (Codex). **Accepted.** It's a positive test for real difference, not a rule.
- **"Bring each to life on the canvas, show the product in use"** (Codex). **Accepted.**
- **The signature moment is one a judge photographs "because the agent's judgement suddenly makes sense"** (Codex). **Accepted, merged with "genuinely hard to make".**
- **Naming the axes of difference** (Gemini: light or dark, structure, density, how the agent shows up). **Kept as one short phrase**, "not palettes or fonts on one layout", rather than a list.
- **"SVG logo"** (Gemini). **Rejected.** It's a technical detail Claude Design decides for itself.
- **"Note fonts and colours for each direction"** (Gemini keep, Codex drop). **Dropped from round 1.** It's hand-off work we can ask for after the pick.
- **Exactly 5 directions** (Gemini). **Rejected.** Daivik chose "four or five".

## Unverified
- Gemini cites "Introducing Claude Design" at anthropic.com/news/claude-design and claims about early stops. Our own fetch found no such announcement post. We use the no-stall line on its merits, not on that citation.
- Codex and Gemini both say nobody has measured whether max effort makes designs more original. We use max because this is a one-off.
