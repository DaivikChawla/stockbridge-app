# How the Claude Design prompt was built (research, 3 Dec)

This file explains where each choice in `OPEN_PROMPT.md` came from. Sources are grouped by how much we can trust them.

## 1. Official, read word for word

**Anthropic, "Prompting Claude Opus 5.5", section "Frontend design defaults"**
(platform.claude.com/docs/en/build-with-claude/prompt-engineering/prompting-claude-opus-5-5)
- With no design direction, the model "falls back on a few default styles". A general instruction such as "avoid a generic AI look" mostly swaps one default for another.
- It "responds well to instructions that name specific patterns to avoid". The guide's own example names "a cream or off-white background, italic accent words in headlines, numbered "01/02/03" section labels, monospace labels, or pill-shaped buttons".
- **Used in the prompt:** the list of named default looks.

**Same guide, "Calibrate effort"**
- "Reserve `xhigh` and `max` for work where you've measured a quality gain."
- **Used in the run notes:** we still choose max, because this is a single high-stakes run, and we say so plainly.

**Anthropic, "Prompting Claude Opus 4.8", section "Design and frontend defaults"**
- The default house style is "warm cream/off-white backgrounds (~#F4F1EA), serif display type (Georgia, Fraunces, Playfair), italic word-accents, and a terracotta/amber accent".
- It is "a poor fit for dashboards, dev tools, fintech". The guide recommends naming a concrete alternative, or asking for several distinct directions before building.
- **Used:** our old look sits right on this house style, which is why the screenshots are not attached up front, and why terracotta and amber are named.

**Anthropic, "Prompting Claude Opus 5", "Capability improvements"**
- The model is strong at "UI and frontend visual replication".
- **Used:** this is the risk of attaching four beige screenshots, so they become an optional follow-up.

**Anthropic, "Prompting best practices", sections "Add context" and "Use examples"**
(platform.claude.com/docs/en/build-with-claude/prompt-engineering/claude-prompting-best-practices)
- Giving the reason behind an instruction helps, because "Claude can generalize from the explanation".
- Positive examples work better than lists of what not to do.
- **Used:** the "Why this matters" paragraph; HERO.md as real content to draw from.

**Anthropic cookbook, "Prompting for frontend aesthetics"** (P. Rajasekaran, 21 Oct 2025)
**and blog, "Improving frontend design through Skills"** (Applied AI team, 12 Nov 2025)
- Name the cause: "distributional convergence", meaning safe choices dominate the training data.
- Three remedies: guide specific dimensions, give concrete inspiration, and call out the common defaults.
- The model drifts to another common choice, such as Space Grotesk, even after one is named.
- **Used:** Space Grotesk is named; the directions should spread from familiar to risky.

**Claude Help Center, "Get started with Claude Design"** (30 Oct 2026)
- A good prompt covers the goal, the layout, the content and the audience. "The more context you give Claude, the better your output will be."
- "If you're unsure about a direction, ask Claude to show you 2–3 options."
- "Save what we have and try a completely different approach." There is no version history yet.
- A new project "automatically inherits your organization's design system". We checked: our account has none.
- **Used:** the context-heavy prompt, the run notes, and the follow-ups.

**Claude Help Center, "Set up your design system in Claude Design"** (30 Oct 2026)
- The documented inputs are design systems, uploads and linked repos. Neither page says whether skills or MCP connectors apply in Claude Design.

## 2. Official, summary only
- The second half of the main best-practices page was read as a summary only, not word for word. Nothing in the prompt depends on it.

## 3. Third party (opinion; weighed, not trusted blindly)
- **InfernoRed, "10 tips for getting better results from Claude Design"** (M. Glenn, 9 Sep 2026). The author's own experience.
  - Mock up several directions before polishing.
  - Ask for self-review ("pretend you're a first-time user").
  - Save before big changes.
  - **Used:** in the follow-ups.
- **Geeky Gadgets, "Claude Design prompt strategies"** (24 Nov 2026). A second-hand write-up of a YouTube video by Matt Maher.
  - Describe feel, audience and purpose rather than colours and spacing.
  - Say how far apart the concepts should be (some conventional, some adventurous).
  - Use a "design tournament": four directions, then combine the strongest parts.
  - **Used:** "from the confidently familiar to the genuinely risky", and the "Combine" follow-up.
- **Medium, "Claude Design tips: what Anthropic's own designer actually does".** The page refused our fetch (403), so it is not verified and not used.
- **The prompts Daivik pasted** (a portfolio prompt, an agency-site prompt, generic Stitch-style templates).
  - Kept: describe what the audience has already seen; ask for one genuinely hard moment; ask for directions that disagree.
  - Not kept: fixed section lists, fixed hex palettes and "rank them and pick one". Rule 7 says the team picks.

## What we chose not to do
- **No ranking request.** It would anchor the team vote.
- **No fixed screens, sizes or artboard formats.** Daivik asked for full creative freedom.
- **The named defaults are "off the table by default", not banned.** A direction can use one if it says why. This follows the official advice to name patterns, while keeping the freedom Daivik asked for.
