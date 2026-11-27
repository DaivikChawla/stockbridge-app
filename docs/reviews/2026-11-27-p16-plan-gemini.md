# Gemini review: p16-plan (2026-11-27 11:49)

**Question:** Do not use any tools or read files; everything you need is in this input. Review this backend plan: find correctness, privacy and security gaps (prompt injection into the LLM, leaking another shop's data, unsafe template filling, caching) and anything missing against the task text included. Top 8 points, brief.

Here are the top 8 issues in the `p16` backend plan, ranked by severity (referencing the plan sections and target paths provided in the prompt, as no files were read):

### 1. [Critical] Prompt injection & stale context in Lyzr/NIM (`Plan §2`, `backend/messaging/explain.py`)
* **Gap:** Passing "prompt and grounding in the message" to Lyzr (`POST {LYZR_BASE_URL}/inference/chat/`) and accepting client-supplied `history` (`≤ 6 turns`) allows a user/helper to override instructions via `question` or inject forged `assistant` turns in `history`. Additionally, using `session_id = request id + user` relies on Lyzr's stateful server-side memory, which desyncs from `history` and retains stale grounding if the request status changes.
* **Change:** Separate trusted system/grounding context from untrusted user input (use NIM's `system` role and XML/delimiter-wrapped untrusted `question`; validate `history` strictly to `{role: "user"|"assistant", content: str}` with length caps and no system roles). Use a fresh/ephemeral `session_id` per call (or omit `session_id` reuse) and rebuild grounding from the current DB row on every request.

### 2. [High] Output guardrail gaps & false positives (`Plan §2`, `backend/messaging/explain.py`)
* **Gap:** Checking whether the LLM output "names another shop on the route" requires loading other shops' names into memory and misses partial names, owner names, and Hindi/Punjabi transliterations. Meanwhile, rejecting any output that "quotes a number that is not in the grounding" will false-positive on formatted currency (`₹1,200` vs `120000` paise), Devanagari/Gurmukhi numerals (`१`, `੨`), or policy numbers ("24 hours", "both owners").
* **Change:** Keep other shops' names strictly out of the prompt/grounding and use them only in a post-check that normalizes case/whitespace and checks shop + owner names. In the numeric guardrail, normalize commas/script digits and allow pre-formatted rupee values and policy constants so valid answers don't needlessly fall back to `template`.

### 3. [High] Missing `locale` allow-list & singleflight locking on TTS cache (`Plan §3`, `backend/speech/tts.py`)
* **Gap:** `GET /v1/requests/{id}/audio?locale=` and `/sales/{id}/audio?locale=` don't specify validating `locale` before passing it to `templates` or Sarvam Bulbul, and concurrent uncached requests for the same message will trigger duplicate paid Sarvam calls (burning limited credits). Also, `sha256(model, speaker, locale, text)` without delimiters or an upper bound on cache size risks key ambiguity/unbounded disk growth.
* **Change:** Validate `locale` against `{"en", "hi", "pa"}` at the API boundary (falling back to `app_user.locale` or returning 422), hash a structured JSON/NUL-delimited tuple, and guard cache misses with an in-process per-key `asyncio.Lock` (singleflight) so concurrent requests share one Sarvam call.

### 4. [Medium-High] Missing `openapi.json` regeneration (`Plan §2, §3, §6`, `AGENTS.md §4 & §7`)
* **Gap:** The plan adds four new endpoints (`POST /v1/requests/{id}/ask`, `GET /v1/requests/{id}/audio`, `GET /v1/sales/{id}/audio`, `GET /v1/requests/{id}/message`) and mentions adding `ask` to `NO_KEY` in the contract test, but omits regenerating `backend/openapi.json`.
* **Change:** Add `backend/openapi.json` regeneration (via FastAPI) to the implementation and quality-gate checklist before running tests/opening the PR.

### 5. [Medium] Stale-state race on `route_write` trace logging (`Plan §2`, `backend/messaging/explain.py`)
* **Gap:** Running the LLM outside the transaction is right, but writing the `explain` trace line "under the route lock, after the model call" assumes the request/cycle hasn't been cancelled, superseded, or modified while the LLM call was in flight.
* **Change:** Re-fetch/verify the request and cycle state inside `route_write` before appending the `explain` trace entry, and set a tight `httpx` timeout (e.g., 5–8s) on Lyzr so a slow upstream doesn't stall the UI before NIM fallback.

### 6. [Medium] Unicode-unsafe truncation & multi-pass risk in template rendering (`Plan §1`, `backend/messaging/`)
* **Gap:** Truncating text params at 60 Python characters can split Devanagari/Gurmukhi combining marks (`matras`), producing broken text. Stripping ASCII control chars also misses Unicode format/bidi characters (e.g., `\u200b`, `\u202e`), and money formatting (`₹1,23,456` from paise) doesn't specify how non-zero paise or negative adjustments are handled.
* **Change:** Perform placeholder substitution in a single `re.sub` pass, strip all Unicode `C*` (control/format) characters, truncate on word or grapheme boundaries (not raw codepoints), and explicitly define paise rounding/decimal rules.

### 7. [Medium] Missing `tts_available` hint & `Simulated` API surfacing (`Plan §3, §4`, `AGENTS.md §5`)
* **Gap:** `Plan §3` says the app hides the Listen button when `/audio` returns `503 tts_unavailable`, which forces the app to make a failing request just to discover TTS is off. Also, `Plan §4` logs `simulated: true` internally for WhatsApp, but `GET /v1/requests/{id}/message` should clearly expose simulation/review metadata if shown in the UI.
* **Change:** Include `tts_available: bool` (e.g., whether `SARVAM_API_KEY` is configured) on `GET /v1/requests/{id}/message`, and ensure any WhatsApp status/audit payload surfaced to clients carries `simulated: true` per `AGENTS.md §5`.

### 8. [Low-Medium] Vernacular keyword gap in template fallback & `AGENTS.md §6` copy checks (`Plan §1, §2`)
* **Gap:** The `template only` fallback in `explain.py` matches English/Romanized keywords (`why / credit note or paisa / kab or when`), missing Devanagari (`क्यों`, `पैसे`, `कब`) and Gurmukhi (`ਕਿਉਂ`, `ਪੈਸੇ`, `ਕਦੋਂ`) queries. Also, `templates.json` tests don't enforce `AGENTS.md §6` copy bans (e.g., no em dashes `—`).
* **Change:** Add Devanagari and Gurmukhi keywords to the `template` fallback matcher, and add a pure unit test asserting rendered templates across `en`/`hi`/`pa` contain no em dashes (`—`) or leftover `{`/`}` characters.
