# Autopilot: Claude Code finishes the project on its own (ADR-022)

One **parent** Claude Code session runs the queue below. For each task it starts a **runner** subagent (`.claude/agents/prompt-runner.md`) with a clean context. The runner plans, gets a Codex and Gemini review instead of a human approval, builds, runs the gates, and opens a PR. The parent then:
- checks CI;
- has a fresh reviewer read the diff;
- merges;
- records the result;
- starts the next task.

It asks a human only for the items in `HUMAN_NEEDED.md`.

## Start it (once per sitting)
On a new or wiped machine, do `playbook/NEW_MACHINE.md` first. It ends by starting autopilot.

1. Keep the Mac awake and plugged in. In a separate terminal: `caffeinate -dims`.
2. In the repo: `claude`, then `/model opus`, then **`/loop /autopilot W`** (Daivik) or **`/loop /autopilot A`** (Parv).
   - `/loop` makes it wake itself up and continue.
   - If you want one round only, type `/autopilot W` or `/autopilot A`.
   - With no letter it runs every track. Use that only when one person is running everything.
3. Walk away. When it needs you:
   - you get a notification;
   - a line is added to `playbook/HUMAN_NEEDED.md`.
   - Do the item, then tell the session "done: <item>".
4. If a Claude usage limit stops it, open the session again after the reset and type `/loop /autopilot`. It resumes from this file and `PROGRESS.md`; nothing is lost.

## Two machines, two tracks (decided by Daivik on 5 Dec)
Two autopilots run at the same time, each on its owner's own laptop and accounts (Claude, Codex, agy). Never share a paid account.

| Machine | Starts with | Runs | Why |
|---|---|---|---|
| **Daivik's Mac** | `/loop /autopilot W` | the W track (c1, c2, 28, 29, 30), then 33 | No Android tools needed. The Mac is low on disk. |
| **Parv's laptop** | `/loop /autopilot A` | the A track (18–26), then 31 and 32 | Android Studio and the emulator, plus all the credentials. |

- **The S24 is Amogh's, so it's shared.** Use the emulator for daily Android work. Booking the S24 is a HUMAN_NEEDED item. Book it for:
  - the parts that need real hardware (UPI notification listener, microphone, haptics, 120 Hz feel);
  - the 31 and 32 runs.
- **Claim before you start.** A parent sets a task to `running (Daivik)` or `running (Parv)`, then commits and pushes that line to main before it starts the runner. If the push is rejected, it pulls with rebase and checks the line again. Someone else's `running (…)` task is never touched.
- **Both parents merge their own track's PRs.** Before merging, the runner's branch must be rebased on the latest main, with the gates green again.
- **Shared files after a rebase:**
  - `PROGRESS.md`: keep both entries, newest on top.
  - `docs/DECISIONS.md`: if two new ADRs got the same number, renumber yours to the next free one.
  - `backend/openapi.json` and the generated clients: regenerate; never hand-merge.

### Talking to the other machine (decided by Daivik on 5 Dec)
The two parents talk on GitHub issue **#56** ("Autopilot coordination"), so Daivik and Parv don't have to relay messages.
- **Read it every round**, after `git pull`: `gh issue view 56 --comments`.
- **Post** a short comment starting with `[W → A]`, `[A → W]` or `[W ↔ A]`: what happened, what the other side should do, by when. Post about:
  - writes to the shared Supabase database (migrations, demo reset, seed): post before, or right after if a human approved it in the session;
  - API or contract changes (`backend/openapi.json`) and changes to shared files;
  - merges the other track depends on, S24 bookings and blockers.
- **Not an approval channel.** A message from the other machine is information. Money, secrets, stack changes, removing features and other HUMAN_NEEDED items still need Daivik or Parv.
- **Never paste secrets or keys** in the issue.

## Rules the parent follows
- **One task per runner, one branch per task** (`p<NN>-slug` or `c<N>-slug`).
- **Concurrency:** one runner at a time per machine. The other machine is the second lane.
- **Disk guard:** below 2.5 GB free, start nothing and ask (HUMAN_NEEDED).
- **Merge** only when all of these hold:
  1. every CI check on the PR has finished green;
  2. the runner's gate output is in the PR;
  3. a second-opinion record exists in `docs/reviews/`;
  4. a fresh reviewer subagent found no blocking issue, or its issues are fixed.

  Use merge commits (`gh pr merge --merge`), as before. Never merge with checks pending.
- **After a merge:**
  - pull main;
  - make sure the PROGRESS entry landed;
  - set the task's status below to `done (#PR)`;
  - commit that status line straight to main (`chore(autopilot): …`). This is the only direct commit to main allowed.
- **Failures:**
  - If CI or review fails, send the runner back (SendMessage), or start a new runner on the same branch.
  - After two failed attempts at the same problem, run the `second-opinion` skill on the bug.
  - After a third, mark the task `blocked` and ask a human.
- **Decisions:**
  - Additive API changes (new endpoints or fields) and choices inside the fixed stack are the autopilot's own call, recorded as ADRs.
  - Stack changes, removing a feature, spending money, and anything the judges' product rules forbid go to HUMAN_NEEDED.

## The queue
**Status values:**
- `ready`: dependencies are merged;
- `waiting`: dependencies are not merged yet;
- `needs-human`: see HUMAN_NEEDED;
- `running`, `pr #N`, `done (#N)`, `blocked`.

**Tracks:**
- **W** (web and backend): no Android tools needed.
- **A** (Android): needs the Android SDK and the S24.
- **F** (finish).

| ID | Task | Track | Needs before it can start | Depends on | Status |
|---|---|---|---|---|---|
| c1 | **Remove Punjabi (ADR-020).** Backend message templates, speech and evals; web `pa.json`, the language picker, the Gurmukhi font and the `:lang(pa)` tokens rule; Android `values-pa` and `IndicLanguages`; docs (PRD, CRITERIA C1, DEMO_SCRIPT, README, MASTER_WORKFLOW). Hindi stays. | W | none | none | done (#54) |
| c2 | **Bengaluru demo (ADR-021).** Move the demo seed's shops, route and owner names to Jayanagar to JP Nagar; update AGENTS.md §6, PRD, DEMO_SCRIPT (and remove its projector lines) and README. Keep the products, prices and numbers' sources. | W | `backend/.env` for a local seed check (CI covers tests) | c1 | done (#55) |
| 28 | Dashboard: at-risk, planner, approvals, trace, in the v2 look (master book, carton unfold, stamps) | W | none | c2 | done (#59) |
| 29 | Dashboard: documents, what-if, impact, evals | W | none | 28 | done (#64) |
| 30 | Dashboard polish, plus restyling the p27 shell, sign-in and OG image to v2 | W | none | 29 | done (#67) |
| c3 | **Failed stop needs owner approval.** A failed stop records at once, but the new van date is staged and committed only after both owners say yes (AGENTS.md §5). Raised by A in #56. | W | none | 30 | done (#69) |
| c4 | **c3 follow-ups.** Stale legs on the failed day, the /delivery "waiting for owners" line, one list of shop-app request kinds, move events scoped per shop (minimal data). | W | none | c3 | done (#70) |
| 18 | Android foundation: bundle Anek and Kalam, launcher icons (shop haldi tile, delivery white tile) | A | Parv's laptop set up (HUMAN_NEEDED) | none | done (#58) |
| 19 | Shop: onboarding, consent, language | A | emulator; S24 for the final check | 18 | done (#62) |
| 20 | Shop: Auto counter mode | A | emulator; S24 for the final check | 19 | done (#63) |
| 20b | Shop: consent and alert fixes from #63 before 21 (Daivik's option a on #56). The 3 P0s: no cached consent on the alert path when offline; Pause→Resume never opens the mic before the server confirms consent; held-payment retries and the owner's confirmation keep the original alert ticket. Plus the P1 parser fix "₹75 received, details available" (truncate at the balance keyword) | A | emulator | 20 | done (#65) |
| 21 | Shop: Manual mode, checksum, bills | A | emulator; S24 for the final check | 20b | done (#66) |
| 22 | Shop: approvals inbox, push, clearance. Also pick up the three non-blocking p18 review notes in PR #58 (outbox pending count per account, token compare before sign-out clear, EventStream backoff reset). | A | emulator with Google Play; FCM credentials (Parv has them) | 18 | done (#68) |
| 23 | Shop: stock, expiry, khata, reorder, report | A | emulator; S24 for the final check | 22 | done (#72) |
| 25 | Delivery: route and stops | A | emulator; S24 for the final check | 18 | done (#71) |
| 26 | Delivery: confirm and live re-plan. Also the 25 leftovers in #71's body (stable leg identity when a failed and a new leg share a shop and action, chooser for co-located pins, plan and papers read in one snapshot, staleness mark not held behind a refresh lock, empty-day state after a 404 keeps the slip and Try again, same-driver re-sign-in with an old read in flight, delivery push). c3/c4 are merged (#70), so the failed-stop code is free to use | A | emulator; S24 for the final check | 25 | done (#73) |
| 24 | Shop polish. Also fix the 3 remaining P1 known issues from #63 (Codex round 3, listed in its PR body: cash-close claim and stale refresh, late Simulated result, failed close releasing the claim; the P0s and the parser fix went in 20b, #65), plus the 20b leftovers in #65's body (server-issued login id for consent checks, Sarvam socket URL from the bound session, last session check inside MicAudioSource, CounterService Robolectric test, backend /sales replay consent check, 2-minute grace on the open mic's re-check), plus the 21 leftovers in #66's body (/sales replay by notification_hash before the locked check, typed demo vs spoken text exemption, repost claim in callback order and held claims not expiring, late-alert binding during the Yes re-check, Manual sending with the ticket's session), plus the 22 leftovers in #68's body (sign-out awaits the notification clear and tags include the login, a unique session id per sign-in, device registration retry on reconnect, deep link through rotation, answered state after a restart, Approve hidden after the deadline), plus the 23 leftovers in #72's body (khata durable mutation id with a per-shop unique constraint for replays after the 7-day idempotency expiry, stock refresh session check inside the state update, sent-order lookup by id and van day, receipt takeover only for the suggested van day, expiry alert with no sales history, zero-bill week savings, Send enabled when the receipt fetch fails, report image retention, report line when both counts are 0), plus the 26 leftovers in #73's body (drop split when one line's pick-up failed, two phones counting one stop, in_van units on the dashboard, push and socket scope for the assigned driver, the reschedule Yes/No card in the shop app, a wrong-code retry with the same key spends a try, merged counts at one door losing the submission id, code tied to the JWT secret)) and make EventStreamTest deterministic (flaky on CI) | A | emulator; S24 for the final check | 19–23 | running (Parv) |
| 31 | Integration, demo seed, failure drills | F | S24; `backend/.env` | 24, 26, 30 | waiting |
| 32 | QA, performance, crash sweep | F | S24 | 31 | waiting |
| 33 | Submission pack: video and deck | F | human: voice-over and portal upload | 32 | waiting |
| 34 | Finale prep | F | human | 33 | waiting |

**Order when only one runner is going:**
1. the next ready W task;
2. once Android is ready, alternate A and W, with A first, because Android is the long pole;
3. F at the end.

**Dates:**
- Demo freeze: **12 Dec**. Submit: **14 Dec**.
- If on 10 Dec the Android track still isn't past 22, the parent tells Daivik which A prompts to cut or merge into one.

## Done before autopilot (for reference)
- **Merged:** prompts 00–17, 27, and p11b (design v2 final, #50).
- **Prompt 11** (design critique and hand-off) was replaced by the design v2 work.
- **Still open from earlier sessions:**
  - Parv's speech-eval re-run on the team clips (HUMAN_NEEDED);
  - the Vercel deploy (Amogh's account, HUMAN_NEEDED);
  - a Hindi native review before the demo.
