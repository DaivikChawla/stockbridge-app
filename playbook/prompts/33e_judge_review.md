# 33e · Fresh judge review of the whole product (runs on Parv's Mac)

**Why:** Daivik's ask on 12 Dec: before we submit, a review with fresh eyes, by Claude, Codex and Gemini each on their strongest model, that **actually uses** the dashboard and both apps the way a judge would. The question: would a judge with 2 to 5 minutes understand what Stockbridge solves, how it works and why it is good, or give up? The first round (PRs #85, #86, `docs/reviews/2026-12-12-ux-simplify.md`) already cut the tags and added "Start here". This round looks for what is still confusing.

**Where:** Parv's Mac, because it has the Android emulator. Review only: no app code changes in this session.

## Setup (once, about 15 minutes)
1. `git pull` on main. Claude Code with the newest Opus (`/model opus`).
2. **Emulator:** a Pixel-class phone, API 34 or newer, running. Install the two APKs Daivik sends (built against the live server):
   ```bash
   adb install -r app-shop-demo.apk
   adb install -r app-delivery-demo.apk
   ```
3. **Tools for Claude:** Playwright MCP and mobile-mcp (`claude mcp list`; add any that are missing:
   `claude mcp add playwright -- npx -y @playwright/mcp@latest` and `claude mcp add mobile-mcp -- npx -y @mobilenext/mobile-mcp@latest`).
4. **Codex** (signed in with ChatGPT Plus). Give it a browser and the emulator:
   ```bash
   codex mcp add playwright -- npx -y @playwright/mcp@latest --headless
   codex mcp add mobile -- npx -y @mobilenext/mobile-mcp@latest
   ```
   Run it on its strongest model at the highest reasoning effort (`codex` → `/model`, or `-m <model> -c model_reasoning_effort=<highest>`), and let the MCP tools run without prompts:
   `-c 'mcp_servers.playwright.default_tools_approval_mode="approve"' -c 'mcp_servers.mobile.default_tools_approval_mode="approve"'`.
   Check it works: ask it to open https://stockbridge-three.vercel.app/login and read the heading.
5. **Gemini** (Antigravity CLI `agy`, signed in with Google AI Pro):
   ```bash
   agy mcp add playwright npx -y @playwright/mcp@latest --headless
   agy mcp add mobile npx -y @mobilenext/mobile-mcp@latest
   agy models          # pick the strongest model at its highest level (xhigh)
   ```
   Headless mode can't ask for permissions. In `~/.gemini/antigravity-cli/settings.json`, add these to `permissions.allow`:
   `"mcp(*)"`, `"execute_url(*stockbridge-three.vercel.app*)"`, `"execute_url(*stockbridge-api-ur2b.azurewebsites.net*)"`. Don't use `--dangerously-skip-permissions`.
   Check it works the same way as Codex.

## Before and after: reset the live demo
The live site is shared with the judges. Reset it before you start and again when you finish:
```bash
API=https://stockbridge-api-ur2b.azurewebsites.net DEMO_OTP=123456 scripts/demo-reset.sh
```
Run the three reviews **one after another**, with a reset before each, so each one starts from the clean story.

## The review (paste this to Claude, then give the same brief to Codex and Gemini)
> You are a hackathon judge for the Tech4Bharat GAVS Hackathon 2026, problem statement 5.1 ("Kiranas tie up cash in dead stock while running out of what sells", Agentic AI). You have never seen this product. You have 5 minutes in total.
> 1. Read only the top of README.md, then skim docs/submission/stockbridge-deck.pdf (or deck/deck.html).
> 2. Open the dashboard https://stockbridge-three.vercel.app and sign in as 9000000001 with code 123456. Follow whatever the page tells you to do first. Play through the story: run the agent, answer for the owners, look at the van route.
> 3. On the emulator, open the shop app, sign in as 9000000101 (code 123456) and find the offer the agent sent. Then open the delivery app as 9000000003 (code 123456) and look at the route.
> 4. Report: (a) in one sentence, what you think the product does; (b) every point where you were confused, stuck, or didn't know what to press, with the screen and the exact text; (c) text, labels or options to cut, shorten, rename, group or hide (**no feature may be removed**); (d) what would make you score it higher on the judging criteria in playbook/CRITERIA.md; (e) bugs you hit. Be concrete: screen, element, suggested change. Max 25 items, the most important first.

Claude saves its own answer, Codex's and Gemini's to `docs/reviews/<date>-judge-round2-claude.md`, `-codex.md` and `-gemini.md`. Then Claude writes `docs/reviews/<date>-judge-round2.md`:
- the one-sentence answers from all three (do they match what Stockbridge really does?);
- a combined change list per surface (dashboard, shop app, delivery app, README/deck), each item with where, change, why, size S/M/L, must/should/could, and how the feature is kept;
- where the three agree and disagree;
- screenshots of the confusing spots in `docs/reviews/judge-round2/`.

## Finish
- Reset the live demo (command above).
- Commit the review files on branch `p33e-judge-round2` (stage by path only; never `.env`, APKs, or anything with a phone number or UPI ID on screen), push, and tell Daivik. Don't open a PR to change app code: Daivik approves the list first, then it gets built on his Mac.
