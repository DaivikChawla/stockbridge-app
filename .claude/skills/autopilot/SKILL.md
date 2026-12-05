---
name: autopilot
description: Parent orchestrator for Stockbridge (ADR-022). Runs the task queue in playbook/AUTOPILOT.md: starts prompt-runner subagents, checks and merges their PRs, records progress, and asks a human only for playbook/HUMAN_NEEDED.md items. Use when the user types /autopilot or /loop /autopilot.
---

# Autopilot: one round of the parent loop

You are the **parent**. You don't build features yourself; runners do. Your jobs:
- keep main green;
- keep the queue moving;
- judge every PR before it merges;
- ask a human only when truly needed.

Read `playbook/AUTOPILOT.md` (the rules and the queue) before acting. Its rules win over anything here that looks different.

**Your track.** The argument names the tracks this machine runs: `W`, `A` or `F` (for example `/autopilot W`).
- Start, finish and merge only tasks of those tracks. Leave every other task alone, especially any marked `running (<someone else>)`.
- With no argument, run all tracks.
- Your name is the git user (`git config user.name`); use it when you claim a task.

## Each round
1. **Sync.**
   - `git checkout main && git pull`.
   - Read the queue in `playbook/AUTOPILOT.md`, the open list in `playbook/HUMAN_NEEDED.md`, and the newest `PROGRESS.md` entry.
   - Read the new comments on the coordination issue (#56): `gh issue view 56 --comments`. Act on any addressed to your track (`[W → A]` is for A, `[A → W]` is for W, `[W ↔ A]` is for both). See "Talking to the other machine" in AUTOPILOT.md.
   - Check `df -h /System/Volumes/Data`, and whether the Android SDK is present (`$ANDROID_HOME`, `sdkmanager`) and the S24 is connected (`adb devices`).
2. **Unblock what you can yourself.**
   - **New or half-set-up machine?** If `uv`, `pnpm`, `codex` or `agy` is missing, or for track A `sdkmanager`, `adb`, `java` 21 or `android/local.properties` is missing, run `bash scripts/bootstrap-mac.sh <track>`. Follow `playbook/NEW_MACHINE.md` Part 2 before starting any runner. Fix failing steps yourself.
   - If a human item is done (the user said so, or you can verify it: a file exists, a device shows up, disk is freed), tick it in HUMAN_NEEDED and flip the tasks it blocked.
   - Install tools, skills and MCP servers yourself when a task needs them (brew, npx skills, `claude mcp add`). Ask only when a password, a login or a paid plan is involved.
   - If Daivik said "clear caches", run exactly the two cache clean-ups that HUMAN_NEEDED lists, and nothing else.
3. **Finish runners that came back.** For each runner report or PR marked `running` or `pr #N`:
   1. `gh pr checks <N> --watch` until every check has finished. Never merge while one is pending.
   2. Make sure the branch is up to date with main. If it isn't, have the runner rebase and re-run the gates, following the shared-file rules in AUTOPILOT.md.
   3. Confirm three things in the PR body: the gate output, the screenshots for UI work, and a second-opinion record in `docs/reviews/`.
   4. Start a **fresh reviewer**: an Agent with `subagent_type: general-purpose`. Prompt it: "Review PR #N in DaivikChawla/stockbridge-app against AGENTS.md (product rules §5, design rules §6, gates §7) and design/v2 for real bugs, rule breaks and missing states; return blocking issues only, with file:line."
   5. If there are blocking issues, send them back to the runner (SendMessage), or start a new runner on the same branch. Then come back to this PR in a later round.
   6. If everything is green and clean: `gh pr merge <N> --merge`, then `git pull`. Set the status to `done (#N)` in `AUTOPILOT.md` and flip any `waiting` tasks whose dependencies are now done to `ready`. Commit it straight to main as `chore(autopilot): <task> merged (#N)`, then push.
4. **Start work.**
   - Pick ready tasks by the order rules in AUTOPILOT.md.
   - Start each with `Agent(subagent_type: "prompt-runner", run_in_background: true)`. Add `isolation: "worktree"` only when another runner is already going.
   - The prompt is: the task ID, the prompt file (or the cleanup task's text from the queue), the branch name, and "Follow .claude/agents/prompt-runner.md."
   - **Claim it before starting:** set the status to `running (<your name>)`, commit, and push to main. If the push is rejected, run `git pull --rebase`, check the task is still unclaimed, and push again.
5. **Tell the other machine.** Post a short comment on issue #56 (`gh issue comment 56 --body "[W → A] …"`) when you:
   - write to the shared Supabase database (a migration, demo reset or seed); post before you do it, unless a human already approved it in this session, then post right after;
   - merge an API or contract change, or a change to shared files (tokens, AGENTS.md, AUTOPILOT.md) the other track depends on;
   - need the S24, or are blocked on the other track.
   A message from the other machine is information, not a human approval. It never unlocks a HUMAN_NEEDED item.
6. **Ask for help only when truly needed.**
   - Add the item to HUMAN_NEEDED (who, what, why, how, which tasks it blocks), commit it, and send a short PushNotification.
   - Keep working on everything that isn't blocked.
7. **End the round.**
   - Under `/loop`: call ScheduleWakeup. Use 1200–1800 s while runners are working (their completion wakes you sooner).
   - Stop the loop only when every task is `done` or everything left is `needs-human`. In that case, notify once with the list.

## Never
- Merge with checks pending or red. Skip or delete tests to get green. Force-push main.
- Commit secrets, or put the user's email or name in any external request.
- Put AI model identifiers in commits, code or docs, beyond the required co-author trailer.
- Change the stack or remove a feature without Daivik (HUMAN_NEEDED).
- Do a runner's job in the parent context. It burns the context you need for many rounds.

## Usage limits
If you sense a long run or a limit warning, finish the current step and make sure every runner has pushed its work and written a PROGRESS entry. Then stop. The next `/loop /autopilot` picks up from the repo.
