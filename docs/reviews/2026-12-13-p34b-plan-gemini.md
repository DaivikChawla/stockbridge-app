# Gemini review: p34b-plan (2026-12-13 06:10)

**Question:** Do not run any tools or commands; answer only from the plan text piped in. Review this plan for calibrating a synthetic inventory backtest. Is the calibration honest, is the denominator for expired as % of distributor sales right, what could mislead judges? Max 8 points.

### Direct answers to your three questions
1. **Is the calibration honest?** Mostly in process (tuning on the no-agent baseline only, logging all candidates, keeping `legacy` intact), **not yet in structure**: which levers you turn to hit 2% expiry directly controls how easy the world is for inter-shop redistribution to solve, and calibrating to a single vendor marketing claim (`docs/research/MARKET.md:70`, ShelfLifePro) makes downstream ROI numbers circular.
2. **Is the denominator for expired as % of distributor sales right?** **Not as specified.** Using raw `units delivered on restocks × unit cost` over a 365-day run without a warm-up period leaks Day-0 opening stock into the numerator, right-censors late-year restocks in the denominator, and shifts the denominator between the no-agent and agent runs.
3. **What could mislead judges?** Comparing 100% of simulated shop-shelf expiry saved directly against a ₹3.6 lakh/year fee (ignoring logistics cost, brand claims, and who actually absorbs kirana expiry), presenting a vendor-calibrated synthetic world as ROI evidence, and potentially hiding CP-SAT timeout degradation or stale JSON outputs.

---

### Ranked review (8 points, from the plan text and `AGENTS.md`)

#### 1. [HIGH] Denominator & boundary bias in "expired as % of distributor sales" (Plan §3, §4)
* **Issue:** `Distributor sales = units delivered on restocks × unit cost` has three accounting flaws:
  1. **No warm-up / right-censoring:** Opening stock (Day 0) can expire into the numerator without ever entering the restock denominator, while restocks delivered late in the 365-day window inflate the denominator without having time to expire. For FMCG items with 90–180+ day shelf lives, a large fraction of the year is transient.
  2. **Shifting denominator across control vs. treatment:** Agent actions change restock quantities (and if transfers are accidentally logged as restocks, they double-count distributor sales), so `expired_with_agent / sales_with_agent` is not on the same base as baseline.
  3. **Price basis ambiguity:** If `unit cost` is the distributor's purchase cost rather than retailer landing price (PTR), `restocks × unit cost` understates distributor revenue.
* **Change:** Add a burn-in/warm-up window (at least 1× max shelf life, e.g., 90–180 days) before starting the 365-day measurement window. Confirm `unit cost` is PTR and explicitly exclude inter-shop transfers from `restocks`. Report both `expired / sell-in` and flow-consistent `expired / (sell-through + expired)`, and compute the agent's % cut on a consistent basis.

#### 2. [HIGH] Circular ROI and cost/beneficiary flaws in `net saved vs ₹3.6 lakh fee` (Plan Goal, §4, §7; `AGENTS.md` §5)
* **Issue:** Three things here will draw immediate fire from Entrepreneurial & Technical judges:
  1. **Circular ROI:** Dialing a synthetic world up to a single vendor's claim (1.5–3% at `docs/research/MARKET.md:70`) and then comparing simulated savings to the ₹3.6L fee turns an assumption into a headline ROI.
  2. **Wrong loss owner & missing costs:** Kirana shelf expiry is split in practice across shopkeepers, distributors, and brand damage claims—the distributor does not absorb 100% as cash loss. Meanwhile `net saved = expiry avoided - markdown` omits reverse-logistics/delivery cost and the margin impact of any extra stock-outs.
  3. **Negative markdown bug:** In Plan §4, `units moved on clearance × (cost - clearance price)` turns **negative** whenever `clearance price > unit cost` (common if discounting 10% off MRP on a 15–20% margin item), which would *add* to `net saved` and overstate savings above 100% of avoided expiry.
* **Change:** Clamp clearance markdown at `max(0, cost - clearance_price)` (or deduct foregone full-price margin explicitly). Run at least two baseline scenarios—a conservative ~0.8–1.0% world alongside the ~2% vendor-claim world—so the table isn't anchored to one marketing stat. Relabel the comparison in `REPORT.md` as *"total channel expiry value avoided (gross of logistics/brand claims)"* rather than distributor net profit, and state who pays the ₹150/shop/month fee.

#### 3. [HIGH] "No-agent calibration" still allows lever-induced favourability to the agent (Plan §5, Risks)
* **Issue:** Holding the agent out during parameter tuning prevents obvious overfitting, but **not all 2%-expiry worlds are equally recoverable**. Hitting 2% via high cross-shop selling-rate variance (`lognormal sigma`) and independent per-shop quarterly shifts ensures almost every slow SKU at Shop A has a fast receiver at Shop B—maximally flattering Stockbridge's transfer planner. Real kirana expiry includes *route-wide* dead SKUs, correlated seasonal drops, and short arrival freshness that transfers cannot rescue.
* **Change:** Include correlated route-wide demand shocks and universally slow long-tail SKUs among the calibration levers (not just i.i.d. shop variance). In `REPORT.md`, decompose savings by mechanism (**inter-shop transfer vs. clearance vs. brand-claim refusal**) and include one low-dispersion sensitivity run so judges can see how much of the cut relies on cross-shop variance.

#### 4. [HIGH] Process-pool contention with CP-SAT's 1.2 s wall-clock limit (Plan §2, §8)
* **Issue:** Plan §2 runs 6 routes in a process pool while Plan §3 scales up the catalogue significantly, increasing CP-SAT problem size per route. If CP-SAT uses multiple solver threads per process, CPU oversubscription will push solves into the 1.2 s wall-clock limit far more often than in single-route production—causing both **non-reproducible results** and artificially degraded agent plans.
* **Change:** Pin CP-SAT to deterministic single-threaded search (`num_search_workers = 1`) in the backtest, or enforce `jobs × workers <= physical cores`. Record timeout count and optimality gap per route-day in `backtest_calibrated.json`, and fail/flag the run if timeouts exceed a strict threshold (e.g., >1% of solves) instead of publishing degraded numbers.

#### 5. [MEDIUM] Backtest-only indexed `RouteTwin` subclass risks silent drift and masks a product bottleneck (Plan §6, §9)
* **Issue:** Indexing lots in a backtest-only subclass of `RouteTwin` is fragile: any lot mutation inside `RouteTwin` (transfers, splits, expiries, clearance) that bypasses an overridden method silently desyncs the index and corrupts results. Plan §9 has no equivalence test checking the subclass against `RouteTwin`. Furthermore, if 34 shops × realistic SKU count is already slow in `RouteTwin`, that is a scalability issue in the product twin itself.
* **Change:** Add a mandatory equivalence test in Plan §9 asserting identical FEFO lot states and outputs between the indexed subclass and `RouteTwin` over a multi-day run with sales, restocks, transfers, clearance, and expiry (or move the index into `RouteTwin` itself in a clean follow-up).

#### 6. [MEDIUM] Cloned 17-SKU catalogue, unstated operational ceilings, and invalid linear scaling fallback (Plan §3, §5, Risks)
* **Issue:**
  * Cloning 17 non-bakery SKUs with identical prices/costs/case sizes and spreading shelf lives risks achieving 2% expiry through unrealistically short synthetic shelf lives rather than true long-tail SKU assortment (and silently excludes bakery without explaining why).
  * Scaling shop turnover ~17× (₹120/day → ₹2,050/day) tests receiver capacity/budgets (Risks), but omits whether **owner offer fatigue / acceptance rate** and **delivery van capacity** are modelled at 17× volume.
  * Plan §5's fallback—applying the simulated `%` linearly to ₹15 Cr if shop turnover falls short of ₹7.5L/year—is mathematically misleading because higher-velocity shops turn cases faster and structurally expire *less* as a % of sales.
* **Change:** Document why bakery is excluded; keep synthetic shelf lives within documented FMCG category bounds; explicitly list owner-acceptance and delivery-capacity assumptions in `REPORT.md`; and do not linearly extrapolate expiry `%` from a low-turnover world to ₹15 Cr without flagging the velocity-turnover relationship.

#### 7. [MEDIUM] Committed `backtest_calibrated.json` can silently drift out of sync with code (Plan §7; `AGENTS.md` §5)
* **Issue:** Because `report.collect` reads a committed `backtest_calibrated.json` rather than re-running it, any later change to `agent/`, `planner/`, or `twin/` before the Dec 12 freeze will leave `REPORT.md` showing fresh legacy metrics alongside stale calibrated metrics.
* **Change:** Record provenance fields in `backtest_calibrated.json` (`git_sha`, timestamp, `World` config, seed list, CP-SAT timeout count) and have `report.py` render the provenance in `REPORT.md` and warn if `agent/`, `planner/`, or `twin/` has commits newer than `git_sha`.

#### 8. [LOW] Numerical & statistical hygiene: Poisson approximation and seed variance (Plan §1, §6, §8)
* **Issue:** (a) A normal approximation for `lambda > 30` must be rounded and clamped (`>= 0`) and kept strictly out of `legacy` so seed-1 byte-identity never breaks (exact Poisson via `numpy.random.Generator.poisson` avoids approximation altogether if available). (b) With ≥5 seeds, reporting only point averages hides dispersion across seeds and quarterly demand shocks.
* **Change:** Guard any Poisson speedup so `legacy` is untouched (or use exact vectorized Poisson), and report **mean ± SD (or min–max across seeds)** for every headline metric in `REPORT.md`.
