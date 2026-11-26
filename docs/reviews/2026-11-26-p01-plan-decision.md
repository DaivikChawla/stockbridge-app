# Decision: p01 plan review (2026-11-26)

**Reviewed:** the first draft of the prompt 01 plan (PRD and demo script outline).
**Reviewers:** Codex CLI ([codex](2026-11-26-p01-plan-codex.md)) and Antigravity CLI ([gemini](2026-11-26-p01-plan-gemini.md)), same question:
"Does this PRD scope give the strongest possible score on playbook/CRITERIA.md within 14 days for 3 builders using AI agents? What is missing, what is over-scoped, and which demo moments are weak?"

**Tooling note:** Codex's configured default model is refused on a ChatGPT account. The first run returned nothing, so it was re-run with a supported model passed through `-m`. `scripts/ask-codex.sh` needs the same fix (see PROGRESS).

## Both agree (acted on)
| Point | Change in the PRD |
|---|---|
| MUST is too broad for 14 days with nothing Android or web built yet | New **release gate**: one vertical slice must pass 5 rehearsals before any SHOULD work starts (PRD §0). FCM, the second STT path, MapLibre, clearance UI, Tally export and dashboard languages are now SHOULD |
| 3-minute demo is overloaded | Cut to 3 acts. Airplane mode, helper mode, language switch and eval detail move to the 5-minute finale |
| E3: ₹150/shop/month fails for small distributors (MARKET.md §4) | The PRD states a tiered primary model (₹150 for distributors above ~₹10 Cr turnover), with an outcome-linked fee and brand co-pay as alternatives. All labelled ESTIMATE, validated in prompt 05 |
| T2 needs a real-speech eval with a method | 20–30 consented clips recorded at the 27–28 Nov interviews (before Parv's trial ends 5 Dec); hand-made truth set; parser vs parser + checksum; item F1, silent-wrong rate, latency; sample-size caveat |
| Live UPI is fragile | Real UPI stays the first try, with a labelled "Simulated payment" button one tap away. A recorded proof of a real listener run is kept for the video |

## Only one raised (judged on merit)
| Point | From | Decision |
|---|---|---|
| Clearance flow (f) to SHOULD | Gemini | **Accept** for the UI. The agent already plans clearance; only the dedicated give/receive UI and clearance bill are SHOULD |
| One STT path in MUST: Sarvam with keyterms | Gemini | **Accept.** T2's own wording names Sarvam with catalogue keyterms. Manual mode is the A5 fallback. On-device SpeechRecognizer is SHOULD |
| Defer Sarvam streaming | Codex | **Reject.** Conflicts with T2's wording; Gemini's single-path answer is better |
| Defer cash sales and stock lists | Codex | **Reject.** Cash is 37% of transactions (MARKET.md §3) and costs little on top of Manual mode. The stock list is needed for the C4 stock check |
| Write only 3-line notes for SHOULD journeys | Gemini | **Partly.** The prompt requires all ten journeys step by step, so f and j get short tables marked SHOULD |
| C4 needs a working weekly stock check | Codex | **Accept, minimal:** one screen (count a batch, flag the difference, update the twin) in MUST, plus the assisted-setup toggle and the simulated catalogue import (Gemini's version) |
| Approval logic hole: does School Road get stock without approving? | Codex | **Accept as a clarity fix.** We ran the seed: the re-plan sends School Road a new request, which it must approve, and Sharma is not asked again. The PRD and demo show this explicitly |
| Sale should visibly cause something on the dashboard | Codex | **Accept.** Sharma's selling rate ticks on the dashboard when the sale saves |
| Refusal needs a visible card, not a trace line | Gemini | **Accept.** Distinct refusal card is MUST on the dashboard |
| C3 needs a real low-end test | Gemini | **Accept.** QA item on the oldest team phone with a throttled network; claim only what it shows |
| E5: use MARKET.md §9 helper numbers now | Gemini | **Accept** (₹250 per active shop, ₹12,750/month part-time, ESTIMATE) |
| E4: per-shop cost table | Codex | **Accept**, but the speech and infra costs per shop are marked "to be measured" in prompts 14 and 17, not invented |
| Fieldwork as a release criterion for E1 | Codex | **Accept:** 10 kirana + 2 distributor interviews by 9 Dec, with at least one documented PRD change |
| USB scrcpy so airplane mode doesn't drop mirroring | Gemini | **Accept** |
| Reorder missing from the §7 cut order | Gemini | **Accept.** The PRD's full cut order slots reorder, and clearance UI, into §7 without changing §7's relative order. Daivik to copy it into MASTER_WORKFLOW §7 |

## Rejected
- Defer Sarvam streaming and cash sales (reasons above).
- Making outcome pricing the *only* model: we have no interview answers yet, so the PRD keeps tiered per-shop pricing as primary and tests both in prompt 05.
