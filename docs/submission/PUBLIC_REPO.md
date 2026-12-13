# PUBLIC_REPO: the clean public copy for the judges

**Decision:** ADR-041 (Daivik, 12 Dec 2026). The working repository, `DaivikChawla/stockbridge-app`, stays private. Once everything is final, **a new public repository** is made from the final `main` with **a fresh history**, holding all the code and everything that helps the judges select us. Its link goes in the form (field 9 in `CHECKLIST.md`), the README and the deck as `<PUBLIC_REPO_LINK>`.
**Not this:** `DaivikChawla/stockbridge` is the frozen Homingo Hack Days submission. It is not this project and is never linked as its code.
**When:** last, after the final merge to `main`, the deploy and the video, on 14 Dec (internal target) and before 15 Dec, 11:59 PM IST. Nothing is created or pushed before then.

## The repository
| | |
|---|---|
| Name | `DaivikChawla/stockbridge-tech4bharat` |
| Visibility | Public |
| Description | Stockbridge: an AI agent that tracks kirana stock just by listening at the counter, and moves stock that would expire unsold to a nearby shop that can sell it in time. Tech4Bharat GAVS Hackathon 2026, problem statement 5.1 (Agentic AI). Team Terra, Thapar Institute. (266 characters; GitHub allows 350. Same sentence as deck slide 1 and the README headline.) |
| Topics | `agentic-ai`, `kirana`, `fmcg`, `or-tools`, `jetpack-compose`, `fastapi`, `nextjs`, `tech4bharat` |
| Licence | MIT, as in the working repo (`LICENSE`, Team Terra) |
| Homepage | https://stockbridge-three.vercel.app (the live dashboard) |

## History: one fresh commit
The copy starts from `git archive` of the final `main`, then `git init` and **one initial commit**. No old commit, branch, tag, PR or review comment comes across, so nothing that was ever committed and later removed can leak. The working repo keeps the full history for the team.

`git archive` takes **tracked files only**, which already leaves out everything git ignores or never saw: `.env` files, `google-services.json`, worktrees, build output and caches, and the untracked files in the main checkout's root.

## Never copied
| What | Why it can't come across | How we make sure |
|---|---|---|
| `.env`, `backend/.env`, `web/.env.local` and every other env file except `*.env.example` | Database URL, JWT secret, NIM, Sarvam and Lyzr keys | Git-ignored, so `git archive` skips them; the check below fails if one appears |
| `google-services.json` (both apps) and any Firebase service-account JSON | Firebase project keys | Git-ignored; checked below |
| Signing keys (`*.jks`, `*.keystore`, `*.p12`, `*.pem`) | App signing | Not tracked; checked below |
| `.claude/settings.local.json` | One person's local permissions | Git-ignored; checked below |
| The WhatsApp images and videos and the pasted `.tiff` files in the main checkout's root | Private team media | Untracked, so not in `git archive`; checked below |
| `.claude/worktrees/`, `.agents/`, `.codex/`, `.playwright-mcp/`, `shots/`, `node_modules/`, `.gradle/`, `build/`, `.next/`, `.venv/` | Worktrees, tool state and caches | Untracked or ignored; checked below |

## Kept or dropped: the internal folders
Daivik asked to include everything that helps selection. How we worked is part of the story (an agent-built product, with every plan and PR reviewed), so the process folders stay.

| Folder | Recommendation | Why |
|---|---|---|
| `playbook/` (prompts, criteria, autopilot) | **Keep** | Shows the plan, the criteria mapping and the build process |
| `docs/reviews/` (plans, second opinions, decisions) | **Keep** | Independent reviews and what we did with them: evidence of quality |
| `PROGRESS.md`, `AGENTS.md`, `CLAUDE.md`, `docs/DECISIONS.md` | **Keep** | The hand-off log and the rules every agent followed |
| `.claude/agents/`, `.claude/skills/` (tracked: prompt-runner, autopilot, second-opinion) | **Keep** | The autopilot set-up is part of the method |
| `.agents/` (untracked skill installs in the main checkout) | **Not copied** (untracked) | Third-party skill copies; noise |
| `.mcp.json` | **Keep** | Server URLs only; the GitHub token is read from `${GITHUB_PAT}`, not stored |
| `.impeccable/config.json` | **Drop** | A design-lint tool's local ignores; noise for a reader |
| `docs/reviews/2026-12-04-design-prompt-codex.md`, `docs/reviews/2026-12-04-design-prompt-gemini.md` | **Drop** | Raw research transcripts for the design prompt, full of AI model version names (AGENTS.md section 8) and two personal email addresses. The decision file that sums them up stays |
| `.claude/agents/prompt-runner.md` | **Keep, scrubbed in the copy** | Its review step and commit trailer name model versions; the copy replaces them with tool names (step 1). The private file is the runner's live configuration and stays as it is |
| `playbook/HUMAN_NEEDED.md` | **Keep**, after the check below | Shows what needed people; holds no secrets today |
| `docs/screens/android/shop/p24c/stock-item-shared-element.mp4` | **Keep** | Our own recording of the app; small |

**Read once before pushing** (private or noisy, not secret): personal machine paths in `docs/reviews/` (for example `/Users/...`; the dry run found them in 40 review transcripts, and step 1 has an optional line that shortens them), and any team member's personal phone number or email. The seeded numbers (`9000000001` and so on) are fake and stay.

**Already cleaned in the private repo (task 33p, 14 Dec):** Daivik's two personal email addresses (PROGRESS.md, `playbook/LAPTOP_SETUP.md`) and the AI model version names in hand-written docs (PROGRESS.md, `design/v2/final/PROMPT.md`, six review decision files). The NIM model id (`nvidia/nemotron-...`) stays: it is the product's runtime setting (`STOCKBRIDGE_MODEL`), needed to reproduce the evals, not a tool that wrote the code.

## Checks before the push
1. **Secret scan with gitleaks** on the copy (no history to scan): `brew install gitleaks` once, then `gitleaks dir . -c .gitleaks.toml --redact -v`. It must say "no leaks found". `.gitleaks.toml` keeps gitleaks' default rules and allows only the random idempotency-key UUID lines in `backend/tests/test_shop_setup.py`, its one false positive (scoped to that file and line shape). The local test databases (`stockbridge:stockbridge@localhost`, `postgres:postgres@127.0.0.1`) are not flagged.
2. **Pattern grep** as a second net (gitleaks has no rule for NIM keys): NIM (`nvapi-`), OpenAI-style (`sk-`), AWS (`AKIA`), Google (`AIza`), private-key blocks, GitHub tokens (`ghp_`, `github_pat_`), Slack (`xox`), JWT-looking strings, Supabase secret keys (service-role keys are JWTs, caught by the JWT pattern), and Postgres URLs with a password that is not a local test one. `design/v2/final/canvas-export.html` is grepped on its own: it is one line of base64 images, where `AIza` turns up by chance.
3. **File check:** no env file except examples, no `google-services.json`, no key or signing files, no local property or credential files, no media from the root.
4. **Privacy and model-name check** (text files and the deck's .pptx notes): no personal email (only `noreply@anthropic.com` in the scrubbed trailer and the font foundry's `info@` in a licence), no AI model version names.
5. **README and deck check:** the deck PDF and PPTX were committed no earlier than `deck.html`; `README.md` and `docs/submission/deck/deck.html` have no placeholder left (`<YOUTUBE_URL>`, `<SHOP_APK_URL>`, `<DELIVERY_APK_URL>`, `<PUBLIC_REPO_LINK>` all filled, or the row removed); every relative link resolves; the "Code" row points to this public repo; nothing links to `DaivikChawla/stockbridge` (the Homingo repo).
6. **It builds from the copy:** `uv sync --locked && uv run ruff check .` runs on a throwaway copy of the staged `backend/` (proves nothing needed was left behind, and changes nothing in the stage).
7. **One clean commit:** one commit, no remote, author and committer "Team Terra" with a GitHub noreply address, and the commit holds exactly the files and bytes the checks saw. Block B checks the same before it creates anything.

## The exact commands (Daivik, on the final day)
Three blocks. Block A only builds and checks a local folder; nothing leaves the machine until block B.

**Block 0: the final main.**
```bash
cd ~/stockbridge-app
git checkout main && git pull --ff-only
test -z "$(git status --porcelain)" || { echo "working tree not clean"; exit 1; }
```

**Block A: stage, check, commit locally.** Paste it whole from the repo root. It runs in bash whatever your shell is (zsh does not take pasted `#` comments), prints `ok:` or `STOP` for each check, stops at the first failed step that is not a check, and makes the local commit only when every check passed. `OUT` defaults to `~/stockbridge-public` (set it with `export OUT=...` first; it must be an absolute path outside the repo). `DRY_RUN=1` (exported the same way) is a rehearsal: it runs from any branch, lets the placeholder check pass, and never prints READY.
```bash
bash <<'BLOCK_A'
set -uo pipefail
unset GIT_AUTHOR_NAME GIT_AUTHOR_EMAIL GIT_COMMITTER_NAME GIT_COMMITTER_EMAIL
die() { echo "STOP: $*"; exit 1; }
DRY=${DRY_RUN:-0}
OUT=${OUT:-$HOME/stockbridge-public}
case "$OUT" in /*) ;; *) die "OUT must be an absolute path";; esac
ROOT=$(git rev-parse --show-toplevel) || die "run this from the private repo"
case "$OUT/" in "$ROOT"/*) die "OUT must be outside the repo";; esac
if [ "$DRY" != 1 ]; then
  [ "$(git rev-parse --abbrev-ref HEAD)" = main ] || die "not on main (block 0 first)"
  [ -z "$(git status --porcelain)" ] || die "working tree not clean"
fi
SHA=$(git rev-parse --short HEAD) || die "no HEAD"
fail=0
check() {  # check <label> <command...>: the command must print nothing and must not fail with an error
  local label=$1; shift; local out rc
  out=$("$@" 2>&1); rc=$?
  if [ -n "$out" ] || [ "$rc" -gt 1 ]; then echo "STOP ($label, exit $rc):"; echo "$out" | head -20; fail=1; else echo "ok: $label"; fi
}

# 0. The deck PDF and PPTX were rebuilt after the last change to deck.html (so the filled links are in them)
for f in docs/submission/stockbridge-deck.pdf docs/submission/stockbridge-deck.pptx; do
  if [ "$(git log -1 --format=%ct -- "$f")" -ge "$(git log -1 --format=%ct -- docs/submission/deck/deck.html)" ]; then echo "ok: $f is current"
  else echo "STOP ($f is older than deck.html: rebuild the deck)"; fail=1; fi
done

# 1. Export tracked files only, into a fresh folder, and drop or scrub what the tables above say
rm -rf "$OUT" && mkdir -p "$OUT" || die "cannot make $OUT"
git archive --format=tar HEAD | tar -x -C "$OUT" || die "export failed"
cd "$OUT" || die "cannot enter $OUT"
rm -rf .impeccable || die "drop .impeccable"
rm -f docs/reviews/2026-12-04-design-prompt-codex.md docs/reviews/2026-12-04-design-prompt-gemini.md || die "drop transcripts"
sed -i '' -E 's/ with `CODEX_MODEL=[^`]*`//; s/Claude Opus [0-9.]+ </Claude </' .claude/agents/prompt-runner.md || die "scrub prompt-runner.md"
# Optional (Daivik decides): shorten personal machine paths in the review transcripts
# grep -rlI "/Users/" docs/reviews | xargs sed -i '' -E 's#/Users/[A-Za-z0-9._-]+/stockbridge-app#<repo>#g; s#/Users/[A-Za-z0-9._-]+#~#g'

# 2. It still builds, in a throwaway copy of backend/ so nothing in $OUT changes (--locked: uv.lock is not rewritten)
B=$(mktemp -d) || die "mktemp"
cp -R backend "$B/" || die "copy backend"
if (cd "$B/backend" && uv sync --locked -q && uv run ruff check . >/dev/null); then echo "ok: backend builds and lints"; else echo "STOP (backend build)"; fail=1; fi
rm -rf "$B"

# 3. Files that must not be there
envs()  { find . \( -name '.env' -o -name '*.env' -o -name '.env.*' \) ! -name '*.example'; }
keys()  { find . \( -name 'google-services.json' -o -name '*.jks' -o -name '*.keystore' -o -name '*.p12' -o -name '*.pem' -o -name '*.key' -o -name 'settings.local.json' -o -name 'id_rsa*' \); }
local_files() { find . \( -name 'local.properties' -o -name 'keystore.properties' -o -iname '*credentials*.json' -o -iname '*service-account*' -o -name '.npmrc' -o -name '.netrc' -o -name '.vercel' -o -name '.venv' \); }
root_media()  { find . -maxdepth 1 \( -iname 'WhatsApp*' -o -iname '*.tiff' -o -iname '*.mp4' \); }
tool_dirs()   { ls -d .claude/worktrees .agents .codex .playwright-mcp shots .impeccable 2>/dev/null; true; }
check "env files" envs; check "keys and google-services.json" keys; check "local and credential files" local_files
check "media in the root" root_media; check "worktrees and tool folders" tool_dirs

# 4. Secret scan (gitleaks) and pattern grep; only the three known local test URLs and the .env.example template may match
if gitleaks dir . -c .gitleaks.toml --redact --no-banner; then echo "ok: gitleaks"; else echo "STOP (gitleaks)"; fail=1; fi
patterns() {
  { grep -rInE "nvapi-[A-Za-z0-9]|sk-[A-Za-z0-9_-]{20}|AKIA[0-9A-Z]{16}|AIza[0-9A-Za-z_-]{20}|-----BEGIN [A-Z ]*PRIVATE KEY|ghp_[A-Za-z0-9]{20}|github_pat_[A-Za-z0-9_]{20}|xox[bpas]-[0-9A-Za-z-]{10}|eyJhbGciOi[A-Za-z0-9_-]{30}|sb_secret_[A-Za-z0-9_-]{10}|postgres(ql)?(\+[a-z]+)?://[^:@ /]+:[^@ ]{3,}@" \
      --exclude-dir=node_modules --exclude=canvas-export.html --exclude=pnpm-lock.yaml --exclude=uv.lock .; [ $? -le 1 ]; } \
    | grep -vE '^\./\.github/workflows/(backend|e2e)\.yml:[0-9]+: +(TEST_)?DATABASE_URL: postgresql:\/\/stockbridge:stockbridge@localhost:5432\/stockbridge_[a-z0-9_]+$' \
    | grep -vE '^\./backend/README\.md:[0-9]+: +export TEST_DATABASE_URL=postgresql:\/\/postgres:postgres@127\.0\.0\.1:54322\/postgres$' \
    | grep -vE '^\./backend/\.env\.example:[0-9]+:# +postgresql:\/\/postgres\.<project-ref>:<password>@aws-<n>-<region>\.pooler\.supabase\.com:5432/postgres$'
  grep -oE "nvapi-[A-Za-z0-9]{8}|sk-[A-Za-z0-9]{20}|AKIA[0-9A-Z]{16}|-----BEGIN [A-Z ]*KEY|ghp_[A-Za-z0-9]{20}|github_pat_[A-Za-z0-9_]{20}|xox[bp]-[0-9A-Za-z-]{10}|postgres(ql)?://[^ ]+@" design/v2/final/canvas-export.html
  true
}
check "key patterns" patterns

# 5. Privacy and model names (text files, plus the deck's speaker notes inside the .pptx)
emails() {
  { grep -rIohE "[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+\.[A-Za-z.]{2,}" --exclude=canvas-export.html --exclude=pnpm-lock.yaml --exclude=uv.lock .
    unzip -p docs/submission/stockbridge-deck.pptx 'ppt/*' 'docProps/*' | grep -aoE "[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+\.[A-Za-z]{2,}"; } \
    | grep -vE "^this@" | grep -vxE "noreply@anthropic\.com|info@indiantypefoundry\.com" | sort -u; }
models() { grep -rnIiE "gpt-[0-9]|claude-(opus|sonnet|haiku)|(opus|sonnet|haiku) [0-9]|gemini-[0-9]|gemini [0-9.]+ (pro|flash|ultra|neon)" --exclude=pnpm-lock.yaml --exclude=canvas-export.html .; true; }
check "email addresses" emails; check "AI model version names" models
echo "note: $(grep -rlI '/Users/' docs/reviews | wc -l | tr -d ' ') review files hold personal machine paths (not a blocker)"

# 6. No placeholder left in the README or the deck source; no link to the Homingo repo
placeholders() { grep -nE "<(YOUTUBE_URL|LIVE_DASHBOARD_URL|SHOP_APK_URL|DELIVERY_APK_URL|PUBLIC_REPO_LINK)>|&lt;(YOUTUBE_URL|SHOP_APK_URL|DELIVERY_APK_URL|PUBLIC_REPO_LINK)&gt;" README.md docs/submission/deck/deck.html; true; }
homingo() { grep -nE "github\.com/DaivikChawla/stockbridge([^-a-z]|$)" README.md docs/submission/*.md docs/submission/deck/deck.html; true; }
if [ "$DRY" = 1 ]; then echo "dry run: placeholders left: $(placeholders | wc -l | tr -d ' ')"; else check "placeholders" placeholders; fi
check "links to the Homingo repo" homingo

[ "$fail" = 0 ] || die "checks failed: fix them in the private repo, merge, and run block 0 and block A again"

# 7. One fresh local commit as Team Terra with a GitHub noreply address
GH_ID=$(gh api user --jq '.id') && GH_LOGIN=$(gh api user --jq '.login') && [ -n "$GH_ID" ] && [ -n "$GH_LOGIN" ] || die "gh is not signed in"
NOREPLY="${GH_ID}+${GH_LOGIN}@users.noreply.github.com"
git init -q -b main || die "git init"
git add -A || die "git add"
git -c user.name="Team Terra" -c user.email="$NOREPLY" commit -q \
  -m "Stockbridge: prototype-round submission, Tech4Bharat GAVS Hackathon 2026 (from private main $SHA)" || die "commit"

# 8. The commit is exactly what was checked: one commit, the right identity, the same files and bytes as on disk
[ "$(git rev-list --count HEAD)" = 1 ] || die "more than one commit"
[ "$(git log -1 --format='%an <%ae>|%cn <%ce>')" = "Team Terra <$NOREPLY>|Team Terra <$NOREPLY>" ] || die "wrong commit identity"
[ -z "$(git remote)" ] || die "the stage already has a remote"
on_disk() { find . -type f ! -path './.git/*' | sed 's|^\./||' | sort; }
check "commit holds exactly the staged files" diff <(on_disk) <(git ls-files | sort)
check "files match the commit byte for byte" git status --porcelain --ignored
git log --format='author: %an <%ae>, committer: %cn <%ce>, %h %s'
echo "files: $(git ls-files | wc -l | tr -d ' '); folder $(du -sh . | cut -f1) with .git; .git $(du -sh .git | cut -f1)"
[ "$fail" = 0 ] || die "do not run block B"
if [ "$DRY" = 1 ]; then echo "DRY RUN PASSED: a rehearsal; block B refuses this stage."; exit 0; fi
git rev-parse HEAD > .git/APPROVED_STAGE
echo "READY: look through $OUT, then run block B."
BLOCK_A
```

**Block B: create the public repo and push.** Only after block A printed READY and Daivik has looked through the folder. It refuses to run anywhere but the stage that block A made.
```bash
bash <<'BLOCK_B'
set -euo pipefail
OUT=${OUT:-$HOME/stockbridge-public}
cd "$OUT"
[ "$(git rev-parse --show-toplevel)" = "$(cd "$OUT" && pwd -P)" ] || { echo "STOP: $OUT is not the stage"; exit 1; }
[ -f .git/APPROVED_STAGE ] && [ "$(cat .git/APPROVED_STAGE)" = "$(git rev-parse HEAD)" ] || { echo "STOP: not the commit block A approved"; exit 1; }
[ "$(git rev-list --count HEAD)" = 1 ] && [ -z "$(git remote)" ] || { echo "STOP: the stage has history or a remote"; exit 1; }
gh repo create DaivikChawla/stockbridge-tech4bharat --public \
  --description "Stockbridge: an AI agent that tracks kirana stock just by listening at the counter, and moves stock that would expire unsold to a nearby shop that can sell it in time. Tech4Bharat GAVS Hackathon 2026, problem statement 5.1 (Agentic AI). Team Terra, Thapar Institute." \
  --homepage https://stockbridge-three.vercel.app \
  --source . --remote origin --push
gh repo edit DaivikChawla/stockbridge-tech4bharat --add-topic agentic-ai,kirana,fmcg,or-tools,jetpack-compose,fastapi,nextjs,tech4bharat
BLOCK_B
```

Block A's step 6 runs **after** the placeholders are filled in the private repo and merged, so the copy carries the real links. The public repo's own link is the one placeholder that can only be filled once it exists: fill `<PUBLIC_REPO_LINK>` in the private README and deck first with the planned URL (`https://github.com/DaivikChawla/stockbridge-tech4bharat`), since the name is fixed above.

## Dry run (14 Dec, task 33p; nothing created or pushed)
Block A with `DRY_RUN=1`, from the `p33p-public-prep` branch head, into a scratch folder outside the repo, pasted into an interactive zsh:
- every check ok: the deck PDF and PPTX current with deck.html; env, key, local and credential files; media and tool folders; gitleaks 8.30 ("no leaks found"); the key patterns; email addresses; AI model version names; Homingo links; `uv sync --locked` and ruff on a copy of `backend/`;
- the commit holds exactly the staged files, byte for byte: one commit, author and committer "Team Terra" with the GitHub noreply address, no remote;
- 1,829 files, about 155 MB of tracked content (the deck, the design canvas export and screenshots are most of it), `.git` 134 MB;
- 7 placeholders left, as expected before the final day: 4 in `README.md` and 3 in `docs/submission/deck/deck.html` (video, apps, code); fill both before the real run;
- 41 review transcripts hold personal machine paths (`/Users/<name>/...`); the optional line in step 1 shortens them;
- block B on the rehearsal stage refused ("not the commit block A approved") before calling `gh`; with an approval written by hand and `gh` replaced by a stub, it called `gh repo create` and `gh repo edit` with the description, homepage, source, push and topics above;
- negative tests: a planted NIM key, a Postgres URL with a password (also inside a CI file next to the allowed test URL), a Supabase secret key, a Gmail address, a model version name, `backend/.env` and `google-services.json` each stopped block A.

## After the push
- Open the public repo signed out (a private window): the README renders, the deck PDF opens, the links work.
- Paste its URL in field 9 of the form.
- The public copy is a snapshot. Later work happens in the private repo; refresh the copy only with the same steps (a new fresh commit), never by pushing the private history.
- Add the URL and the source commit (`$SHA`) to `PROGRESS.md`.
