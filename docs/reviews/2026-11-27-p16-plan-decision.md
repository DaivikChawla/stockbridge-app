# p16 plan: second-opinion decision

Reviewers: Codex ✗ (usage limit until 26 Dec), agy ✓ (`2026-11-27-p16-plan-gemini.md`, second try with the
context inline; the first try was blocked from reading files), a fresh read-only reviewer subagent ✓ (10 points,
summarised here).

## Both raised (accepted)
1. **Prompt injection through `question` and `history`.** History becomes *earlier questions only* (≤ 4
   strings, ≤ 300 chars each); answers are never sent back, so a caller can't forge an assistant turn. The
   grounding sits in the system message; the question is wrapped and labelled as data. Lyzr gets a fresh
   `session_id` per call, so it holds no stale state; grounding is rebuilt from the row every time.
2. **The output check.** Other shops' names are loaded only inside the validator, never into a prompt, log or
   trace. Numbers: Devanagari and Gurmukhi digits are mapped to ASCII and digit-group commas removed before
   comparing with the numbers that appear in the grounding (which includes the policy text and formatted
   rupee values).
3. **TTS cache and credits.** `locale` is validated (`en|hi|pa`, else 422); the cache key hashes a
   NUL-delimited tuple; a per-key `asyncio.Lock` (single flight) so repeated Listen taps make one Sarvam call;
   a text-length cap; the Sarvam key never logged (status code only).
4. **Template filling.** One `re.sub` pass with a callback (a value holding `{qty}` is never re-expanded);
   Unicode categories `Cc`/`Cf` (control, bidi, zero-width) stripped; truncation on a grapheme-safe boundary
   (no trailing combining mark); money rules: whole rupees with Indian grouping, paise shown only when
   non-zero.
5. **Regenerate `openapi.json` and the clients.** Added to the gates.

## One reviewer only (judged)
- *Trace concurrency* (subagent): the worker already writes each step under the route lock, so the explain
  line is written through `route_write` and the cycle is re-read `FOR UPDATE` with `populate_existing`.
  Accepted. Using `audit()` instead of the trace (subagent): rejected, the prompt asks for the trace; we write
  both (trace line for the dashboard, audit row for the log).
- *Blocking calls* (subagent): `speech/llm.py` is sync. Accepted: Lyzr, NIM and Sarvam run in
  `asyncio.to_thread`, no DB transaction is open during them, and the chain has a total budget (Lyzr 6 s, NIM
  8 s).
- *Rate limit* (subagent): accepted, in-process per user: 10 questions a minute; live TTS misses 6 a minute.
- *Access* (subagent): `/message`, `/ask`, `/audio` follow the inbox rule: the shop's owner and counter
  helpers, plus the admin (for the dashboard). Accountant and driver get 404. `/sales/{id}/audio` follows the
  bill rule (`reads_bill_lines` and `sees_shop`). Accepted.
- *`tts_available` flag on `/message`* (agy): accepted, so the app need not make a failing call.
- *Vernacular keywords for the template fallback* (both, in effect): accepted; Hindi, Punjabi and romanised.
- *Em-dash test on templates* (agy): accepted (AGENTS.md §6).
- *WhatsApp log line holds the text* (subagent): accepted, the log holds key, locale and length; the audit row
  keeps the text. The simulated sender does no I/O, so calling it inside the worker's transaction is fine; a
  real sender must queue after commit (written in its docstring).
- *Hooks for `request.changed` / `request.expired`* (subagent): `/message` renders by status (pending → the
  ask, expired → `request.expired`, cancelled → `request.changed`), so they have a real use. No extra pushes.
- *Re-fetch the request before writing the trace* (agy): accepted; if the request moved on meanwhile the trace
  line still records the question was answered (it happened), which is the honest record.
- *A test that keys never reach logs or error bodies* (subagent): accepted for the Lyzr and Sarvam error paths.
- *Verify the Lyzr endpoint* (subagent): checked against Lyzr's docs today (`POST
  https://agent-prod.studio.lyzr.ai/v3/inference/chat/`, `x-api-key`, body `user_id`, `agent_id`,
  `session_id`, `message`, reply `{"response": ...}`); base URL is a setting.
