# c2 PR review decision

**Reviews:**
- `2026-12-05-c2-pr-codex.md` (Codex, `CODEX_MODEL=gpt-6.2-sol`);
- `2026-12-05-c2-pr-gemini.md` (Gemini via agy).

Both reviewed `git diff main...HEAD` without the generated contract, the eval JSON, the screenshots and the review files.

## Fixed
**1. Explainer privacy guard: the real regression the rename caused (Codex P1).**
- `messaging/explain.check` blocks answers that name another shop. It matches each name's distinctive words of 4 or more letters.
- The giver is now "Sri Sai Super Mart". Its only distinctive word, "sai", has 3 letters, so a model reply that named it would have passed.
- `name_tokens` now keeps words of 3 or more letters. New test: `test_other_shop_check_catches_the_bengaluru_seed_names`.

**2. Privacy assertions covered one giver only (both).**
- The `take` payload and message checks now look for every seed giver: Sri Sai, Sri Lakshmi and Basava.
- Files: `test_agent_cycle.py` and `test_messages_api.py`.

**3. The reset test started from Bengaluru shop data (both).**
- Before the reset it now restores the old shop name, address and coordinates, the depot and the admin's name.
- After the reset it checks that each one is replaced under the same id.

**4. YAML split the route example into two (both).** Quoted in `openapi.draft.yaml`.

**5. Rows that didn't add up (both).** Three LLM UPI bills were saved correct after one tap but appeared in no row, so the rows summed to 221 of 224.
- `report.py` has a new row for them.
- README shows it, plus "nothing heard" for cash sales (64 / 10 / 2 and 49 / 27 / 0).
- `REPORT.md` was re-rendered from the cached answers. The numbers are unchanged; only the commit and the time moved.

**6. The demo promised speech results that don't exist yet (Codex).**
- The ₹30 line and F9 now say real-clip results appear once the clips are measured.
- F9 shows the script-text result, the synthetic capture result and the backtest.

**7. Leftover names (both).** All updated:
- prompt 31 ("The Patiala route");
- the backend README seed comment;
- the DATA_MODEL café example;
- the legacy demo page heading;
- the kitchen-sink Hindi preview (राघवेंद्र स्टोर्स);
- "Surf ₹10 ya ₹20?" in PRD and CRITERIA, now in English.

## Rejected or deferred
- **"openapi.json not regenerated" (Gemini).** Not true. It was left out of the review diff on purpose, and `scripts/gen-api-clients.sh` reports it up to date. Codex checked this too.
- **The live re-plan stall and the 7 + 2 vs 6 + 3 Horlicks split (Codex P1).**
  - c2 doesn't change this: keys, positions, rates, lots and budgets are untouched.
  - It is prompt 31's job ("every demo moment on cue") and is recorded in PROGRESS.
- **Checking the allowed fields of every receiver payload, and that `weekly_sales` belongs to the receiver (Codex P2, broader part).** Already covered by the existing projection and privacy suites. A field-by-field audit is outside a rename PR.
- **"Bedi Provision Store" in Jayanagar test fixtures (Gemini).** It's a test-only name for a newly created shop, and a plausible one. Left.

## Not run here
- The 137 Postgres tests: no Postgres on this Mac. CI runs them, including the new reset test.
- Android lint and build: no SDK here; CI runs them.
