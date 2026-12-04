# Design v2 progress

The "Follow guide" checklist from `design/v2/WORKFLOW.md`, ticked as each step finishes, with what it produced and where.
Branch: `p11b-design-v2`.

## Thursday 3 Dec

- [x] **Pre-flight check** (3 Dec, Claude Code)
  - All required tools ok:
    - Skills: impeccable, motion, design-taste-frontend, imagegen-frontend-mobile/web, frontend-design, m3-expressive-compose, second-opinion.
    - MCP: Motion, Playwright, mobile-mcp, shadcn, context7, Figma, Stitch.
    - CLIs: node, npx, pnpm, uv, gh, codex, agy.
  - Newly installed:
    - agy 1.5.22, signed in as daivikchawlawork@gmail.com. Test calls to agy and codex both answered.
    - pnpm 12.23.0, via npm: Node 26 has no corepack.
    - adb (android-platform-tools).
    - Stitch MCP, user scope; the key is not in the repo.
  - mobile-mcp is connected but no device is plugged in. It is only needed from Step 8.
- [x] **9:00 Step 0: set up the tools** (Daivik, via Claude Code)
  - `npx impeccable install`: project copy v4.13.0 in `.claude/` and `.agents/`. It also added local hooks in `.claude/settings.local.json` and `.codex/hooks.json`; both are git-ignored.
  - `npx motion-ai`: Daivik ran it (interactive). It adds the `motion` server to `.mcp.json`; the `/motion` skill is in `.claude/skills/motion`.
  - `design-taste-frontend`: installed from taste-skill.
  - `imagegen-frontend-mobile` and `imagegen-frontend-web`: **moved** to `Leonxlnx/imagegen-skills` (taste-skill README, "Moved skills"). Installed from there with the same names.
  - Load check: `/motion` and `/impeccable` both load.
  - Installed skills are git-ignored (`.gitignore:23`). Each teammate installs them with the same commands.
- [x] **9:00 Amogh:** skipped. No product photos; mock-ups use web or AI-generated pack images, cut out on white.
- [x] **9:30 Step 1: context pack** (Claude Code, no app code changed)
  - `design/v2/BRIEF.md`: one page, under 450 words.
  - `design/v2/HERO.md`: the four frames, every visible string in English and Hindi with its `strings.js` key, every number, the state. It ends with 8 differences from the master brief; HERO wins.
  - `design/v2/DISLIKES.md`: what makes the current look read as a mock-up, from the four screenshots.
  - `design/v2/anti-refs/`: the 4 PNGs (shop home, counter outcomes, dashboard mock-up, built web overview).
  - Found: the Horlicks expiry is 17 Jan in the strings (BRAND.md's examples say 12 Dec). The bread claim is ₹272 for 8 units on the dashboard but ₹408 for 12 in one shop string.
- [x] **Step 2: master brief** (Claude Code)
  - `design/v2/MASTER_BRIEF.md`: the Step 2 brief updated to match HERO.md, ready to paste. The changes are listed at the end of the file.
- [ ] **10:00 to 14:00 Step 3:** directions A, B, C in Claude Design (**paused**: all three agents hit the usage limit mid-follow-up. The team judged the results over-constrained, so Daivik will run `design/v2/OPEN_PROMPT.md`, one open prompt in Claude Design, instead.)
  - Pack images (rule 3): 8 AI-generated packshots from Figma's image generation, every label checked. They are cut out with macOS Vision and kept in `design/v2/assets/packs/`; `SOURCES.md` says how each was made.
  - Three separate canvases (`design/v2/directions/CANVASES.md`). Each direction is designed by its own fresh agent, which sees only the master brief, its own direction block, HERO, DISLIKES and the anti-refs. This stands in for the workflow's "new chat per direction".
  - Every direction delivers the same files (`directions/CONTRACT.md`). The three follow-ups are the workflow's suggested ones, applied in order.
  - PNGs come from `design/v2/tools/render.mjs`, which renders the canvas files with headless Chrome.
- [ ] **10:00 to 13:00 Step 4:** wildcard D in Stitch (in progress, run by Claude Code through the Stitch MCP, not Amogh)
  - Stitch project "Stockbridge v2 · Wildcard D" on daivikchawla001@gmail.com.
  - **Deviation:** the MCP can't attach images, so the anti-refs went in as a written description from DISLIKES.md.
  - The MCP made the "Mitti" design system and an F4 draft (`directions/D/raw/`). Then it failed twice: the screen list came back empty and the generate calls timed out. The rest is handed to the Stitch web app: `directions/D/HANDOFF.md` (**needs Daivik or Amogh**).
- [x] **10:00 to 10:45 Step 4:** wildcard E in Codex (Claude Code ran Codex CLI image generation on Daivik's ChatGPT account; Daivik approved this, so Parv was not needed)
  - Akhbaar (editorial) direction, in `design/v2/directions/E/`:
    - F1, F2 and F4 at 412 × 915;
    - F3 and F3-alt (dark) at 1586 × 992;
    - the style sheet;
    - NOTES-mobile.md and NOTES-web.md (palette, fonts and type scale).
  - Hindi checked word by word against HERO; all correct. The issues for the panel are in `E/CHECK.md`: F1's clock, a red rule on F4's banner, 1× phone images, and a soft gradient on the plan ribbons.
  - No Moments board. The motion notes are in NOTES-mobile.md.
- [ ] **15:00 to 16:00 Step 5:** folders A to E, AI panel
- [ ] **18:00 to 19:00 Step 5:** real-size test, scores, team picks 1 winner

## Friday 4 Dec

- [ ] **9:00 to 13:00 Step 6:** refine the winner, 2 review rounds, hand-off
- [ ] **14:00 to 17:00 Step 7:** lock into the repo, PR reviewed and merged
- [ ] **Done:** new design locked in the repo

## From 5 Dec

- [ ] Step 8 addenda appended to build prompts 18 to 30
- [ ] 10 to 11 Dec: final polish pass per surface

## Decisions taken during the run
- **3 Dec, Daivik: directions A to E rejected.** They looked "very trash" and were over-constrained by the brief. Replaced by one open Claude Design prompt (`OPEN_PROMPT.md`). The reasons are in `directions/README.md`. Step 5 judges only the new directions.
- **3 Dec, Daivik: English is the default language. Kannada replaces Punjabi** (the Bengaluru judges).
  - Drafted as ADR-020 in `docs/DECISIONS.md`, status Proposed, waiting for Daivik's approval.
  - The running directions continue unchanged, with Hindi phone frames.
  - Step 6 checks the winner's Kannada coverage. Step 7 swaps Gurmukhi for Kannada in the tokens.
