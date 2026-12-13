# Continue Stockbridge on Daivik's laptop

Checked on 5 Dec 2026 on Daivik's MacBook: what is already set up, what is missing, and how to resume. For the full reference, see `TOOLS_SETUP.md`. For the daily loop, see `MASTER_WORKFLOW.md` §3.

## 1. Already done on this Mac
| Item | State |
|---|---|
| Repo clone `~/stockbridge-app` | ok |
| git, gh (signed in as DaivikChawla) | ok |
| node 26, pnpm 12.23.0 | ok. Node 26 has no `corepack`; pnpm came from `npm i -g pnpm@12.23.0` |
| uv 0.13 (it installs Python 3.12 for the backend itself) | ok |
| Claude Code | ok |
| Codex CLI, signed in with ChatGPT Plus | ok |
| Antigravity `agy`, signed in with Daivik's work Google account | ok |
| adb (platform-tools), JDK 25 | ok |
| Project skills in `.claude/skills/`: impeccable, motion, design-taste-frontend, imagegen-frontend-mobile, imagegen-frontend-web, m3-expressive-compose, compose-expert, second-opinion | ok |
| User-level skills and plugins: frontend-design, emil-design-eng, remotion, superpowers | ok |
| MCPs in `.mcp.json`: playwright, shadcn, context7, mobile-mcp, figma, supabase; Motion MCP added by `npx motion-ai` | ok (approve them on first run) |
| Web dependencies (`web/node_modules`) | ok |

## 2. Still to do (in this order)
1. **Android SDK.** The command-line SDK is enough. Autopilot builds with Gradle and tests on the S24, so it never needs the Studio window. It needs about 8 GB free (see `HUMAN_NEEDED.md`), and autopilot installs it itself:
   ```
   brew install --cask android-commandlinetools
   sdkmanager "platform-tools" "platforms;android-37.1"   # compileSdk 37.1 (android/gradle/libs.versions.toml); AGP fetches build-tools itself
   ```
   Android Studio is optional, if you want previews and the layout inspector in a window. The Studio steps follow.

   **Android Studio** (latest stable): https://developer.android.com/studio
   - Open it once and let it install the SDK, platform tools and an emulator image.
   - Then add these to `~/.zshrc`:
     ```
     export ANDROID_HOME="$HOME/Library/Android/sdk"
     export PATH="$ANDROID_HOME/platform-tools:$PATH"
     ```
   - It ships its own JDK 21, which Gradle uses. Prompt 18 can't start without this.
2. **Android CLI:**
   ```
   curl -fsSL https://dl.google.com/android/cli/latest/darwin_arm64/install.sh | bash
   ```
   Then run `android update`, `android init`, and finally `bash scripts/setup-tools.sh` from the repo root. It adds the Android skills and the rest of the skill set; it is safe to re-run.
3. **Secrets.** Ask Parv for the values; never commit them.
   - `cp backend/.env.example backend/.env`, then fill in:
     - `DATABASE_URL` (Supabase)
     - `JWT_SECRET`
     - `NVIDIA_API_KEY`
     - `SARVAM_API_KEY`
     - `FCM_CREDENTIALS_FILE` (the Firebase service-account JSON, kept outside the repo)
     - `LYZR_*` when the credits arrive
   - `cp web/.env.example web/.env.local`, then set `BACKEND_URL=http://localhost:8000` and `NEXT_PUBLIC_WS_URL=ws://localhost:8000`.
   - Prompt 18 will also need Firebase's `google-services.json` for the Android apps. Get it from the Firebase console of the project Parv set up.
4. **Phone:** turn on USB debugging on the S24 and plug it in. `adb devices` should list it.
5. **Optional:**
   - scrcpy for recording the demo: `brew install scrcpy`.
   - A GitHub fine-grained token (this repo only) as `GITHUB_PAT` for the github MCP. `gh` already covers everything, so this isn't required.

## 3. Check it all works (5 minutes)
- `claude` in the repo, then `/model opus`, then `/mcp`: playwright, shadcn, context7, mobile-mcp and motion are connected.
- `scripts/ask-codex.sh test "Say hello"` and `scripts/ask-gemini.sh test "Say hello"` each print an answer.
- `cd backend && uv sync && uv run pytest -q`
- `cd web && pnpm dev`, then open http://localhost:3000/login. The st-bridge logo and the paper colours should show.
- `cd android && ./gradlew assembleDebug` (after step 1).

## 4. Autopilot (the default from 5 Dec)
`claude` → `/model opus` → `/loop /autopilot`. See `AUTOPILOT.md`. It asks you only for items in `HUMAN_NEEDED.md`.

## 5. How to resume by hand, every session
1. `git checkout main && git pull`, then read the newest entry in `PROGRESS.md`.
2. Read `design/v2/README.md` once: it is the look to build (ADR-021).
3. Open the next prompt in `playbook/prompts/`, start Claude Code in plan mode, and paste its block. Work on `p<NN>-slug`, run the gates (AGENTS.md §7), add a PROGRESS entry, push and open a PR. You merge.
4. `/clear` between prompts.

## 6. Where the project stands (5 Dec)
- **Merged:** prompts 01–17 (plan, architecture, research, brand v1, design system, screen designs, the whole backend and agent, evals) and 27 (dashboard shell and live twin).
- **Merged on 5 Dec:** design v2 final, the st-bridge logo and the v2 tokens (ADR-021, #50).
- **Next:** **prompt 18, Android foundation.**
  - It blocks your shop prompts 19–24 and Amogh's delivery prompts 25–26.
  - It bundles Anek Latin and Kalam and builds the launcher icons from `design/brand/app-icons/`.
  - The demo freeze is **12 Dec**, so start it as soon as Android Studio is installed.
- **After merging this PR,** Amogh and Parv must `git pull`: the tokens and the dashboard fonts changed.
