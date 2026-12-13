# p34b PR decision: calibrated distributor backtest

Reviewers:
- Codex on the diff: `2026-12-13-p34b-pr-codex.md`.
- Gemini on the plan, after its quota reset: `2026-12-13-p34b-plan-gemini.md`. Its first try could not run tools headless, so the second try was given the plan text only.

## Fixed
- **Codex 5, the bases of the ratios.** Both arms' expiry percentages now use the no-agent sales as the base. The row says "both on the no-agent sales". Sales are labelled "at the distributor's unit cost" (landed cost, not invoice price).
- **Codex 6, invisible solver fallback.** The solver shim now counts every solve that ends in a status other than OPTIMAL (FEASIBLE, or UNKNOWN, which makes the planner fall back to greedy). Caveat: the headline run started before this change, so its count covers FEASIBLE only. UNKNOWN is unlikely there, because every solve starts from a feasible greedy hint.
- **Codex 7, a smoke run could overwrite the headline file.** Only the documented 200 x 365 runs write `backtest_<world>.json`. Any other size writes `backtest_<world>_<shops>x<days>.json`. `--route-shops` must now be at least 1.
- **Codex 8, owner workload.** The row is relabelled "answered or timed out". Asks cancelled after a holder says no are not counted, so the real number is a little higher.
- **Codex 9, the parity test.** The indexed twin is now compared with the product twin after every mutation the backtest makes: sale, move, append, equal-expiry append and list replacement.
- **Gemini 5, the parity test,** is covered by the same change.
- **Gemini 7, provenance.** Calibrated results now carry the git SHA, the generation time, the world parameters and the CPU minutes.
- **Advisor: opening stock inflates year one.** A "without the opening stock" row now gives the every-year figure: expired share, the cut, net saved and the fee multiple. `--resummarise` recomputes it from the saved per-seed rows without running the simulation again.
- **Advisor: per-move break-even.** "Net saved per move" is now reported. That is the handling cost per move at which the saving disappears.
- **Advisor: displaced deliveries.** The margin they cost (3.5-5%) is stated in the caveats.

## Labelled, not fixed (need a new simulation design or a product change)
- **Codex 1, who bears the loss.** "Net saved" is channel-wide (shops and distributor together). REPORT says so and gives the fee next to it, not as proven distributor payback. A distributor-only ledger (its share of write-offs, claim recoveries, handling) is a follow-up.
- **Codex 2, Gemini 1, the window boundary.** Mitigations so far:
  - a 91-day burn-in;
  - the every-year row without the opening stock;
  - stock left at the end that the twin expects to expire later, shown for both arms. The agent's figure is lower, so the agent is not pushing waste past the last day.
  A full receipt-cohort ledger is a follow-up.
- **Codex 3, transfers arrive before the van.** The backtest puts approved stock on the receiver's shelf the same day. The planner already requires at least 7 days of selling time after a 2-day lead. REPORT calls this ideal execution.
- **Codex 4, re-planning can count a holder's yes twice (in-memory `agent/agent.py`).** This is a real bug in the prototype agent; the database service counts actual answers. Fixing it is outside this task, which only touches backtest files. It can only let the agent move more stock than a holder agreed to, inside one cycle, so the backtest may slightly overstate the moves. Follow-up for the parent.
- **Codex 10, a hand-calculated accounting fixture and a `jobs=1` vs `jobs=2` comparison.** Not added. The legacy pin and the parity test cover the paths that changed.
- **Gemini 3, cross-shop spread flatters the agent.** The low-expiry sensitivity world shows how the result changes when expiry is low. Correlated route-wide shocks are not modelled; this is a stated limitation.
- **Gemini 2, negative markdown.** Not possible here: the clearance price is always 60% of cost.
