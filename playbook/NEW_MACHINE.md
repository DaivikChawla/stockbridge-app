# New machine: from nothing to autopilot

For a teammate starting fresh, such as Parv on 5 Dec. Claude does almost everything. A person does only the steps marked 👤, because they need a password or a click in a browser.

## Part 1: before Claude (👤, about 10 minutes)
Run these in Terminal on the Mac:
```bash
# 1. Homebrew (asks for the Mac password). Skip if `brew --version` already works.
/bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"

# 2. GitHub: sign in with your own GitHub account in the browser, then get the repo.
brew install gh && gh auth login --web
gh repo clone DaivikChawla/stockbridge-app ~/stockbridge-app

# 3. Claude Code: install it, then sign in with your own Claude account.
curl -fsSL https://claude.ai/install.sh | bash
cd ~/stockbridge-app && claude
```

## Part 2: Claude sets up the machine (it asks you only to click sign-ins)
In Claude Code, type `/model opus`, then paste one of these:
- **Parv (Android track):**
  ```text
  Set up this Mac for Stockbridge track A by following playbook/NEW_MACHINE.md Part 2. Do every step yourself. Ask me only for a password, a browser sign-in, or a key I must copy from a website. Then start /loop /autopilot A.
  ```
- **Daivik (web track):** the same text with `W`.

**What Claude does in Part 2:**
1. **Runs `bash scripts/bootstrap-mac.sh <track>`.** It installs, without questions:
   - node, pnpm, uv, Codex CLI and agy;
   - skills (via `scripts/setup-tools.sh`) and project dependencies;
   - for track A also JDK 21, the Android SDK, an emulator called `stockbridge`, the Android CLI, the Firebase CLI and scrcpy.

   Android Studio is only installed with `--studio`, because the SDK alone is enough for Claude. If a step fails, Claude fixes it (for example a renamed SDK package) and re-runs.
2. **Sign-ins.** Each one is a single click in the browser that Claude opens; Claude asks you to approve each:
   - `codex login`: your ChatGPT account, the free plan is fine;
   - `agy`: your Google account;
   - for track A, `firebase login`: the Google account that owns the Stockbridge Firebase project.
3. **MCP servers.**
   - `.mcp.json` already lists them: playwright, shadcn, context7, mobile-mcp, motion, figma, supabase, github. Claude Code asks once to approve them.
   - Supabase and Figma ask for a browser sign-in only when a task uses them.
4. **Secrets (👤, about 5 minutes).** `backend/.env` is created with a fresh `JWT_SECRET`. Claude then asks you to paste these from their websites:
   - `DATABASE_URL`: Supabase → project → Connect → the URI (with the database password);
   - `NVIDIA_API_KEY`: build.nvidia.com → API keys;
   - `SARVAM_API_KEY`: the Sarvam dashboard → API keys;
   - **track A:** the Firebase service-account JSON (Firebase console → Project settings → Service accounts → Generate key). Save it outside the repo and put its path in `FCM_CREDENTIALS_FILE`.
     - Claude gets `google-services.json` itself with the Firebase CLI after `firebase login`, by registering the shop and delivery app IDs.
   - **Then send the same `backend/.env` lines to Daivik privately** (not in git, a group chat or an issue), so his machine can test against the database too.
5. **Check.** `scripts/ask-codex.sh test "Say hello"`, `scripts/ask-gemini.sh test "Say hello"`, `cd backend && uv run pytest -q`, and on track A, `cd android && ./gradlew assembleDebug`.
6. **Start autopilot:** `/loop /autopilot A` (or `W`). From here it runs the queue in `playbook/AUTOPILOT.md` by itself.

## Part 3: while it runs
- Keep the Mac plugged in and awake: run `caffeinate -dims` in another Terminal tab. Leave the Claude window open.
- It asks only for items in `playbook/HUMAN_NEEDED.md`, with a notification. For example: "book the S24 for the UPI and microphone check".
- **Usage limit:** if Claude stops for a limit, open the same window after the reset and type `/loop /autopilot A` again. It continues from GitHub.
- **Exams:** nothing needs watching. Check `PROGRESS.md` or the PR list on GitHub when you have a minute.
