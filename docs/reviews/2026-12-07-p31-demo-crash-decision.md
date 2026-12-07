# p31a demo-crash review decision

Question: "What could crash or embarrass us during a live 5-minute demo?" Codex answered
(`2026-12-07-p31-demo-crash-codex.md`); Gemini (agy) returned an empty answer again. Policy: consent, money and
minimal-data problems and demo crashes are fixed now; the rest is listed.

| # | Finding | Decision |
|---|---|---|
| 1 | Readiness passes while migrations 0006–0010 are missing | **Fixed.** `/v1/readyz` is 503 unless `alembic_version` equals the code's head (`schema_current`); `demo-reset.sh` checks it first; DEPLOY.md §1 applies the migrations. Tests in `test_api.py`. |
| 2 | Open mic puts a judge's words on screen (consent) | **Fixed in the script.** Auto starts paused; the customer says yes before Auto resumes; paused again before the judges talk (DEMO_SCRIPT "Before the judges arrive", 0:12, checklist). No code change: the app's consent gates are unchanged. |
| 3 | The 5 s fallback mixes with a late real alert (money) | **Fixed in the script.** The fallback is the server demo line ("Send as a Simulated bill", ADR-037), which carries no payment reference; a late real alert stays a separate payment, left until after the demo. |
| 4 | No shop picker for New Hira | **Fixed in the script.** New Hira answers on the dashboard's Simulated sheet (said out loud), or on a fourth phone. The picker is not built (a feature, not a fix). |
| 5 | F8 helper lands on "Already done": every seeded shop is onboarded | **Listed** (HUMAN/follow-up): needs a new seeded, un-onboarded shop, which moves seed counts and the helper's scope. Before the finale. |
| 6 | A missed answer stalls the re-plan; "under a second" not measured | **Fixed in the script.** Round 1 lists who answers what; the re-plan line says "at once (the trace shows the solve time)". |
| 7 | The driver enters one count per move, not one 9 | **Fixed in the script** (tick the batch, 3, 3 and 3). |
| 8 | The selling rate won't tick on a sale today | **Fixed in the script** (point at the Twin's sale line and batch count). |
| 9 | Manual keeps "Waiting to send" after the outbox sends | **Listed** (Android follow-up, not money: the server has one bill). Script cues the sync from the dashboard and Recoveries. |
| 10 | The close can oversell evidence | Script already labels the market line "our estimate" and the speech results as pending; no change. |
