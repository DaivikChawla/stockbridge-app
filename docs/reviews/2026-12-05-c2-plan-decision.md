# c2 plan decision (Bengaluru demo, eval re-run)

**Reviews:**
- `2026-12-05-c2-plan-codex.md` (Codex, `CODEX_MODEL=gpt-6.2-sol`);
- `2026-12-05-c2-plan-r2-gemini.md` (Gemini via agy).

The first Gemini run (`2026-12-05-c2-plan-gemini.md`) produced nothing: headless agy refused a shell tool. It was re-run with the plan and the seed excerpts inlined, and told not to run tools.

An advisor pass before the review added these points to the plan:
- keep the distributor and route id slugs;
- check the eval key without printing it;
- commit the generator change before the run;
- check for a rule-parser fallback hiding in the LLM column;
- reuse the design v2 boards' names;
- update `design/v2/README.md`.

In autopilot this file replaces the human plan approval (ADR-022).

## Both reviewers agree
**1. Privacy tests could pass vacuously.** Seeded tests assert that "Sharma" is not in a receiver's payload, message or 404 body. With the giver renamed, those checks prove nothing.
- **Taken.** The following tests now look for "Sri Sai", the giver's new name, with the key noted: `test_agent_cycle.py:82`, `test_privacy.py:70`, `test_messages_api.py` (two places) and `test_agent_rules.py:34`.
- `test_messaging.py` builds its own poison fixtures, so it is left as it is.

**2. Eval honesty.** The plan only checked that the key was present. A run can pass that check and still publish rule-parser fallbacks, or old timings, as if they were LLM results.
- **Taken.** Before committing, I check:
  - the fallback count and the latency in `capture_llm.json`;
  - that the cache held 0 entries before the run, so all 300 LLM answers are fresh calls;
  - which parser ran on the script text.
- Speech stays labelled "pending": no clips exist and `SPEECH_CLIPS_DIR` is empty.

**3. The bounding box.** Both noted that the rounded box in the plan would reject the depot (12.8985 N) and Balaji (77.6124 E).
- **Taken.** The test uses 12.89–12.945 N and 77.56–77.62 E. `latlng_from_km` uses `cos(depot latitude)`, so the projection is correct for Bengaluru.

**4. Languages.** My first draft also changed some language lists: Basava to English-first, and Ganesh without Hindi. The first language sets the owner's and the consent locale.
- **Taken.** The non-demo shops keep their original lists.
- The three demo-phone shops (Sri Sai, Manjunatha, New Hira) open in English. The script's phone-2 lines are English, and ADR-020 makes English first. A test pins this.

**5. Android preview name.** "Lakshmi Provision Store" in the plan matched no seed shop.
- **Taken.** The preview uses "Raghavendra Stores".

## Codex only
- **Reset renames in place.** Taken.
  - `load_demo` now sets the distributor's name and city on the update path as well. Before this, a reset kept "Gupta Distributors".
  - New Postgres test `test_reset_moves_an_old_patiala_seed_to_bengaluru_in_place` starts from the old labels and checks the new ones under the same ids.
  - Migration 0005 was applied to Supabase by the parent with Daivik's approval during this task. A new HUMAN_NEEDED item asks for the demo reset after c2 merges, and for a fresh sign-in on the web. Runners don't write to the shared database.
- **DEMO_SCRIPT claims must match the evidence.** Taken.
  - "Ten shops", not eight.
  - The pricing line is labelled "proposed".
  - The hook is qualitative.
  - The checksum and backtest lines quote the new `REPORT.md` and name the parser and the 40-shop synthetic backtest.
  - The projector check became a readability check on the devices.
  - The laptop row stays.
- **MASTER_WORKFLOW checklist and the draft schema's route example.** Taken.
- **GST scoped per tenant.** Rejected for now.
  - The constant was already global (Punjab) before c2, and the demo tenant is the only real one.
  - The schema has no state field per distributor.
  - Adding one is an API change with no demo value. The draft PDFs stay marked indicative for the accountant.
- **The live re-plan might stall** if round-one answers are left pending; an in-memory probe gave a 6 + 3 opening split.
  - Not c2. Keys, positions, rates and lots are unchanged, so c2 neither changes nor fixes this.
  - It is noted for prompt 31 (integration demo seed), which owns "every demo moment on cue". The Postgres test `test_db_twin_tells_the_prototype_story` still checks that the DB twin and the in-memory twin tell the same story.
- **Counter cue: the ₹30 sample asks about Good Day.** Not c2.
  - DEMO_SCRIPT's rehearsal checklist already tracks it, and `SAMPLE_SALES` stays as the task requires.
- **Run Playwright smoke against a seeded Postgres.** Not possible here: no Postgres, no Docker, about 3 GB of disk.
  - The smoke selector moved to the new name.
  - Login screenshots cover the one string that renders without a backend.
  - The PR says so.

## Gemini only
- **"The fillers are already swapped, so step 1 is a no-op."** Rejected.
  - Gemini saw my working copy, where the swap was already applied.
  - Its overfitting worry is noted. The words were chosen for being natural Bengaluru counter English ("boss", "and"), not for the score. The rule results were measured before and after the swap and are identical: the swap changes 87 of 300 sentences and only in the filler tokens, with the same truth, amounts and 224/76 split.
- **GSTIN prefixes.** No change needed: the seed's GSTIN is `None`, and `gst.py` does not compare states.
- **Keys leaking into the agent trace.** Checked.
  - The database agent and the trace use shop UUIDs and display names.
  - The bare keys appear only in the legacy prototype API (`app/legacy.py`) and in tests.
  - Accepted risk, documented in `demo_data.py`.
- **A map default stuck on Patiala.** None: the web map centres on the route's depot from the API.
- **Hinglish labelling.** `REPORT.md` still says "Romanised Hindi and English", which is accurate.

## Not changed from the plan
- Shop keys and the distributor and route id slugs stay.
- Products, MRPs, positions, budgets, lots and rates stay.
- `docs/research/` (cited Patiala field research), finished prompts, `docs/reviews/`, `design/screens/` and `docs/field/clip_script.md` stay as they are.
