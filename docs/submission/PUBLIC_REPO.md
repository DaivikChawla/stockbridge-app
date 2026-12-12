# PUBLIC_REPO: the clean public copy for the judges

**Decision:** ADR-041 (Daivik, 12 Dec 2026). The working repository, `DaivikChawla/stockbridge-app`, stays private. Once everything is final, **a new public repository** is made from the final `main` with **a fresh history**, holding all the code and everything that helps the judges select us. Its link goes in the form (field 9 in `CHECKLIST.md`), the README and the deck as `<PUBLIC_REPO_LINK>`.
**Not this:** `DaivikChawla/stockbridge` is the frozen Homingo Hack Days submission. It is not this project and is never linked as its code.
**When:** last, after the final merge to `main`, the deploy and the video, on 14 Dec (internal target) and before 15 Dec, 11:59 PM IST. Nothing is created or pushed before then.

## The repository
| | |
|---|---|
| Name | `DaivikChawla/stockbridge-tech4bharat` |
| Visibility | Public |
| Description | Stockbridge: an AI agent that tracks kirana stock with almost no typing, and moves what won't sell in time to a nearby shop that will. Tech4Bharat GAVS Hackathon 2026, problem statement 5.1 (Agentic AI). Team Terra, Thapar Institute. |
| Topics | `agentic-ai`, `kirana`, `fmcg`, `or-tools`, `jetpack-compose`, `fastapi`, `nextjs`, `tech4bharat` |
| Licence | MIT, as in the working repo (`LICENSE`, Team Terra) |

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
| `playbook/HUMAN_NEEDED.md` | **Keep**, after the check below | Shows what needed people; holds no secrets today |
| `docs/screens/android/shop/p24c/stock-item-shared-element.mp4` | **Keep** | Our own recording of the app; small |

**Read once before pushing** (private or noisy, not secret): personal machine paths in `docs/reviews/` (for example `/Users/...`), and any team member's personal phone number or email. The seeded numbers (`9000000001` and so on) are fake and stay.

## Checks before the push
1. **Secret scan with gitleaks** on the copy (no history to scan, so `--no-git`): `brew install gitleaks` once, then `gitleaks detect --source . --no-git --redact -v`. It must report no leaks. The test databases in `.github/workflows/*.yml` and `backend/README.md` (`stockbridge:stockbridge@localhost`, `postgres:postgres@127.0.0.1`) are local throwaway credentials; allow them in a `.gitleaks.toml` only if gitleaks flags them.
2. **Pattern grep** as a second net (commands below): NIM keys (`nvapi-`), OpenAI-style (`sk-`), Google (`AIza`), private-key blocks, GitHub tokens (`ghp_`), Slack (`xox`), JWT-looking strings, and Postgres URLs with a password that is not a local test one.
3. **File check:** no env file except examples, no `google-services.json`, no key files, no media from the root.
4. **README check:** the top of `README.md` has no placeholder left (`<YOUTUBE_URL>`, `<LIVE_DASHBOARD_URL>`, `<SHOP_APK_URL>`, `<DELIVERY_APK_URL>`, `<PUBLIC_REPO_LINK>` all filled, or the row removed); every relative link resolves; the "Code" row points to this public repo; nothing points to `DaivikChawla/stockbridge`.
5. **It builds from the copy:** `cd backend && uv sync && uv run ruff check .` runs in the copy (proves nothing needed was left behind).

## The exact commands (Daivik, on the final day)
```bash
# 0. From the private working repo, on the final main
cd ~/stockbridge-app
git checkout main && git pull --ff-only
test -z "$(git status --porcelain)" || { echo "working tree not clean"; exit 1; }
SHA=$(git rev-parse --short HEAD)

# 1. Export tracked files only, into a fresh folder
OUT=~/stockbridge-public
rm -rf "$OUT" && mkdir -p "$OUT"
git archive --format=tar HEAD | tar -x -C "$OUT"
cd "$OUT"
rm -f .impeccable/config.json && rmdir .impeccable 2>/dev/null || true

# 2. File check: each must print nothing
find . \( -name '.env' -o -name '*.env' -o -name '.env.*' \) ! -name '*.example'
find . \( -name 'google-services.json' -o -name '*.jks' -o -name '*.keystore' -o -name '*.p12' -o -name '*.pem' -o -name 'settings.local.json' \)
find . -maxdepth 1 \( -iname 'WhatsApp*' -o -iname '*.tiff' -o -iname '*.mp4' \)
ls -d .claude/worktrees .agents .codex .playwright-mcp shots 2>/dev/null

# 3. Secret scan and pattern grep: gitleaks must say "no leaks found"; the grep must print only the local test URLs
gitleaks detect --source . --no-git --redact -v
grep -rInE "nvapi-[A-Za-z0-9]|sk-[A-Za-z0-9]{20}|AIza[0-9A-Za-z_-]{20}|-----BEGIN [A-Z ]*PRIVATE KEY|ghp_[A-Za-z0-9]{20}|xox[bp]-|eyJhbGciOi[A-Za-z0-9_-]{30}|postgres(ql)?://[^:@ ]+:[^@ ]{6,}@" \
  --exclude-dir=node_modules --exclude=canvas-export.html --exclude=pnpm-lock.yaml --exclude=uv.lock .
grep -rn "/Users/" docs/reviews | head        # read, then decide; not a blocker

# 4. README check: must print nothing
grep -nE "<(YOUTUBE_URL|LIVE_DASHBOARD_URL|SHOP_APK_URL|DELIVERY_APK_URL|PUBLIC_REPO_LINK)>" README.md
grep -rn "DaivikChawla/stockbridge\b" --include=*.md . | grep -v stockbridge-app

# 5. It still builds from the copy
(cd backend && uv sync && uv run ruff check .)

# 6. One fresh commit, then create the public repo and push
git init -b main
git add -A
git -c user.name="Team Terra" commit -m "Stockbridge: prototype-round submission, Tech4Bharat GAVS Hackathon 2026 (from private main $SHA)"
gh repo create DaivikChawla/stockbridge-tech4bharat --public \
  --description "Stockbridge: an AI agent that tracks kirana stock with almost no typing, and moves what won't sell in time to a nearby shop that will. Tech4Bharat GAVS Hackathon 2026, problem statement 5.1 (Agentic AI). Team Terra, Thapar Institute." \
  --source . --remote origin --push
gh repo edit DaivikChawla/stockbridge-tech4bharat --add-topic agentic-ai,kirana,fmcg,or-tools,jetpack-compose,fastapi,nextjs,tech4bharat
```

Step 4 runs **after** the placeholders are filled in the private repo and merged, so the copy carries the real links. The public repo's own link is the one placeholder that can only be filled once it exists: fill `<PUBLIC_REPO_LINK>` in the private README and deck first with the planned URL (`https://github.com/DaivikChawla/stockbridge-tech4bharat`), since the name is fixed above.

## After the push
- Open the public repo signed out (a private window): the README renders, the deck PDF opens, the links work.
- Paste its URL in field 9 of the form.
- The public copy is a snapshot. Later work happens in the private repo; refresh the copy only with the same steps (a new fresh commit), never by pushing the private history.
- Add the URL and the source commit (`$SHA`) to `PROGRESS.md`.
