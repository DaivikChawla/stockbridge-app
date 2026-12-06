# PR decision: p25 delivery route (6 Dec)

Two review rounds, as the brief allows. Round 1 reviewed `git diff main...HEAD`, leaving out the generated files (`openapi.json`, `schema.d.ts`, `ApiModels.kt`), the screenshots and the Hindi strings. Round 2 reviewed only the round-1 fix commit. Reviewers: Codex (`-codex.md`, `-r2-codex.md`) and Gemini through agy (`-gemini.md`, `-r2-gemini.md`).

## Found before review (emulator and rebase)
- **Fixed.** The next-stop kraft slip was light text on light paper in the dark theme. Kraft is the same paper in both themes, so the slip now draws with the light ink.
- **Fixed.** List separators lost their space (`7 stops,3 pick-ups`), because a bare `", "` resource is trimmed. A `%1$s, %2$s` join resource replaces it.
- **Fixed.** The rebase brought in ADR-031 (c4): a day can hold a failed leg and an open leg for the same shop and action. The visit key `shop:action` would then repeat, and a repeated LazyColumn key crashes. Keys are now unique (`RouteOrder.keys`), with a test.
- **Fixed.** The backend suite failed by run order: an earlier test's wrong codes locked a shared phone in the in-process OTP limiter. An autouse fixture in `tests/conftest.py` clears the limiter before each test.

## Round 1
| Finding | Decision | Why |
|---|---|---|
| Codex P0: a live event whose re-read fails still moves the stream cursor | **Fixed** | `apply()` throws when the read fails, so the stream keeps its cursor and replays the event. Test `aLiveEventWhoseReadFailsThrowsSoTheStreamReplaysIt`. |
| Codex P0: a late read can land in a new login | **Fixed** | A login change takes the same lock as reads, and reads persist under the key they started with. |
| Codex P0: a NoAccess close leaves the plan on screen | **Fixed** | The view model drops the day and the phone's copy, voids in-flight reads (round 2), then reads again. The server answers 404 unless the route is still the driver's. |
| Codex P0: plan and papers are read in two statements | **Not fixed (P1)** | Under READ COMMITTED a re-plan between the two reads could pair old stops with new papers for one answer. The re-plan also publishes `route.updated`, and the app re-reads, so it corrects itself within a second. A repeatable-read session is a wider change; noted for task 26. |
| Codex P1: a pick-up and a drop at one shop share a pin | **Open (P1)** | Rare on one van day. The list shows both. A chooser for co-located pins is noted for task 26. |
| Codex P1: a pin tap scrolls the sheet past Navigate and Open stop | **Fixed** | A pin tap now scrolls the sheet to the focus card. |
| Gemini P1: `openapi.json` not regenerated | **Rejected** | It was left out of the review diff on purpose. It is regenerated and committed, and `scripts/gen-api-clients.sh` reports it up to date after the rebase. |
| Gemini P1: snapshot before the cache read skips a refresh | **Rejected** | The login collector always calls `refresh()` after it sets the held day, so nothing is lost. |
| Gemini P1: location card and OSM credit drawn without a map | **Fixed** | Both appear only when there is a day to draw. |
| Gemini P2s: toast address, TalkBack on the struck count, `day` recomputed, one-pixel pin hit test | **Fixed** | The toast names the tapped visit; the struck number says "was N"; `day` is computed lazily once per state; pins are hit-tested in a touch-target square. |

## Round 2
| Finding | Decision | Why |
|---|---|---|
| Gemini: no P0 or P1 | n/a | |
| Codex P0: NoAccess, then a failing read, keeps the revoked day | **Fixed** | `forgetDay()` clears the day and the cache first and voids in-flight reads; the read after it can only bring the day back if the server allows it. |
| Codex P0: a pending leg added next to a lone retry leg takes over the plain key | **Downgraded to P1, task 26** | Rare, and the stop screen is read-only. It would show the same shop's other real leg, not another party's data. Stable leg identity (for example by move ids) belongs with task 26's failed-stop actions. |
| Codex P0: the same driver signing back in, with an old read still in flight | **Downgraded to P2** | It is the same user's own route, and the read the new login starts replaces it. |
| Codex P1: the larger hit box can pick the wrong pin | **Fixed** | The pin nearest the finger wins. Co-located pins are the open P1 above. |

## Parent's Codex check (one bounded round)
| Finding | Decision | Why |
|---|---|---|
| P0: accountants and any driver scoped to the route can read the plan | **Fixed** | Only a distributor admin or the selected plan's `driver_user_id` may read it. Following `app/authz.py`, the accountant (route visible, role not allowed) gets 403, and a second driver scoped to the same route gets 404, as if there were no plan. Tests cover admin and assigned driver allowed, accountant 403, second driver on the same route 404, another route's driver 404, and shop owner 404. |
| P0: a superseded route stays actionable while its re-read retries | **Fixed** | `route.updated` marks the held day `Updating` at once. Only a read started after the event makes it `Fresh`; a failed read leaves it `OutOfDate`. Today, the map sheet and the stop screen show a slip (string resources, warning-container tokens, polite live region) with Try again once the read has failed. Navigate and the Today main button are disabled until the day is fresh. Test `aRouteUpdateMarksTheDayOutOfDateUntilTheNewOneIsRead`; previews for both states. |
| P0: same driver signing back in with an old read in flight | **Stays P2, for task 26** | As recorded in round 2: it is the same user's own route. |

Re-check of the two fix commits (`2026-12-06-p25-parent-recheck-codex.md`): no P0. Two P1s are left for task 26, with no further round, as the parent asked:
- The event marks the day stale under the same lock a refresh holds during its Room write, so there is a short window where actions still work on the old plan. Record staleness without the lock and check freshness again in the action handlers.
- A read started before the event that answers 404 can still clear the day; if the read after the event then fails, Today shows the empty state without the slip or Try again. Drop pre-event results before they change state, and show the slip on the empty state too.
