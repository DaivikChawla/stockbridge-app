# p34b plan decision: calibrated distributor backtest

Reviewers: Codex (`2026-12-13-p34b-plan-codex.md`). Gemini (agy) was out of quota ("Individual quota reached, resets in 37m"), so the plan review is Codex only. The task named Codex as the required reviewer.

## Taken
1. **Denominator label (Codex 1).** We have no distributor invoice price, only landed cost (`unit_cost`). The ratio is labelled "expired at cost ÷ deliveries to shops at cost" ("sales to shops, at the distributor's unit cost"). Distributor margins are 3.5-5% (MARKET.md), so at invoice prices the share would be about 4% lower; noted, not adjusted.
2. **Opening stock (Codex 2).** Confirmed: in the legacy world nearly all expired stock is opening stock (seeds 1-5: ₹2,168, ₹2,401, ₹5,246, ₹3,336 of ₹3,408, ₹3,013). The calibrated world has a 91-day burn-in (not counted), and its opening stock is one ordinary order as fresh as a restock. REPORT shows the share of expiry from opening stock, and the stock left at the end that the twin expects to expire later (both arms), so deferring waste past the last day can't pass for saving it. The legacy numbers stay unchanged; REPORT says what they mostly measure.
3. **Vendor target stays conditional (Codex 3).** REPORT says "if expiry is about this share of sales, the agent cuts it by this much in our simulation". The parameters were picked on no-agent runs with seeds 1-4 of one route. The calibration log is in REPORT and can be re-run (`--calibration-log`). No ₹15 Cr extrapolation: the world's own sales per shop come out near the ₹7.5 lakh benchmark, so the rupees are the simulation's own.
4. **Who saves (Codex 4).** REPORT shows gross expiry avoided, the clearance markdown and the net, then the fee next to it. Handling cost of a move is not counted, and that is stated. Brand claim recoveries are not modelled (both arms).
5. **Fulfilment (Codex 5).** Labelled as ideal execution: moves arrive on the next van day and no drop fails.
6. **Silent truncation (Codex 6).** `RouteAgent.auto_answer` stops after 200 answers. The backtest's `CycleAgent` answers every request and counts any left pending (`left_pending`, 0 in the legacy run; the legacy summary is unchanged).
7. **Reproducibility (Codex 8).** Seeds are a fixed list 1..N. Plan rounds slower than the 1.2 s CP-SAT limit are counted (`slow_plan_rounds`), since a solve stopped by the clock is not reproducible.

## Not taken
- **Codex 7, a simple incumbent policy (expiry alerts or returns only)** as a second comparator. It would strengthen T2, but it is a new policy to design and defend. Left as a follow-up.
- **Codex 1, normalise against a common baseline denominator.** Each arm's own deliveries are reported. They differ by under 1%, because moved stock displaces some restocks. REPORT also gives the agent's expiry as a share of no-agent sales.
- **Codex 3, sensitivity on lower expiry and shared demand shifts.** The calibration log shows the range of the no-agent baseline (0.5% to 3.7%) as inputs change. The agent was run only on the chosen world, to save time before the 15 Dec deadline.
