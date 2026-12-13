# p34b plan: a bigger, calibrated agent backtest

**Goal:** the deck needs to say how much expired stock a realistic distributor saves per year. Today's backtest (40 shops, 90 days, 5 seeds) gives ₹3,247 expired without the agent and ₹116 with it (-96%). That is about ₹81 per shop per quarter. The industry estimate (docs/research/MARKET.md line 70, ShelfLifePro, a vendor claim) is 1.5-3% of a distributor's sales, ₹22-45 lakh a year for a ₹15 Cr distributor with 200 shops. Our simulated world is too small in two ways:
- **Rate:** the legacy world expires about 0.5-0.8% of sales at cost (seed 1: ₹2,168 expired on about 37k units sold).
- **Scale:** sales are about ₹120 per shop per day at cost; ₹15 Cr / 200 shops is about ₹2,050 per shop per day (₹7.5 lakh a year).

## What changes (backend/evals only, plus report wiring)

1. **World profiles.** `backtest.py` gets a `World` parameter object with two profiles:
   - `legacy`: today's values, byte-identical results (regression test pins seed 1 baseline: expired ₹2,168, 37,090 units sold).
   - `calibrated`: realistic parameters (below).
   CLI: `--world legacy|calibrated`, `--shops`, `--days`, `--seeds`, `--route-shops` (max shops per route), `--jobs` (process pool), `--out`. Defaults stay `legacy 40 x 90 x 5`, so `python -m evals.backtest` and `report.collect` give today's numbers.

2. **Routes.** A distributor of N shops is split into ceil(N / route_shops) routes of near-equal size (200 shops, 34 max: six routes of 33-34). Each route is its own twin and agent, as in the product (the planner works per route). Each route's world is seeded from (seed, route). Routes run in a process pool; results are summed per distributor.

3. **Catalogue through the world.** Sales, expiry, restock and opening stock read the world's catalogue, not `BY_ID`. The calibrated catalogue = the 17 real non-bakery items plus synthetic stand-in SKUs of the same category (same price, cost and case size; shelf life spread around the real item's), labelled synthetic. They stand in for the rest of a distributor's range (a real distributor carries hundreds of SKUs; a kirana buys dozens from one distributor). The twin gets `items=` so the planner and agent see them.

4. **Measures added.** Distributor sales = units delivered on restocks x unit cost (sell-in, the basis of "% of sales"); also sell-through at cost and at retail. Expired at cost as % of sales. Clearance markdown (units moved on clearance x (cost - clearance price)), so "net saved" = expiry avoided - markdown. Per distributor per year when days = 365.

5. **Calibration, done on the no-agent baseline only.** Candidate levers, each documented with the reason:
   - catalogue breadth per shop (more SKUs, demand split across them: the long tail of slow SKUs);
   - spread of selling rates (lognormal sigma), i.e. the share of slow shop-items;
   - restock policy: reorder point and cover in days, always whole cases (a salesman's order);
   - shelf life spread on synthetic SKUs and freshness on arrival;
   - demand shifts through the year (re-drawn every quarter, not only on day 30).
   Every candidate tried and its baseline expiry % goes in the docstring and REPORT. Target: baseline 1.5-3% of sales (aim near 2%). Then run the agent once with the chosen parameters; no tuning toward the agent's number.
   Shop size: aim near ₹7.5 lakh per shop-year so the rupee figures are the simulation's own; if it cannot reach that, report savings as % of sales and a clearly labelled "if the same % held at ₹15 Cr" line, never raw simulated rupees against the fee.

6. **Speed.** `RouteTwin.stock()` and `shop_lots()` scan every lot. The backtest uses a subclass that indexes lots by (shop, item) with the same FEFO results (no change to the product twin). Poisson for large means uses a normal approximation only where lambda > 30. Measure one 34-shop route x 365 days before sizing the run.

7. **Report.** `report.py`: keep the legacy "Agent backtest" section untouched; add a section "Calibrated distributor backtest" built from a committed `backtest_calibrated.json` (not re-run inside `collect`: it takes ~30 min). Add `--only backtest` to rebuild REPORT.md from saved JSON without re-running capture or speech (34a owns those). Table per distributor per year: sales, expired without and with the agent (₹ and % of sales), the cut %, stock-outs and lost sales, markdown, net saved, net saved vs the ₹3.6 lakh fee (200 x ₹150 x 12). Everything labelled Synthetic. Leave `dashboard_json`'s existing backtest section as it is.

8. **Run.** 200 shops, 365 days, as many seeds as fit in about 30 minutes (at least 5); report runtime and whether CP-SAT hit its 1.2 s limit (a limit hit makes a run non-reproducible).

9. **Tests.** A fast test for the CLI options (parse + a tiny 2-route run: 6 shops, 21 days, 1 seed, both worlds), the route split, and the legacy regression.

## Out of scope
docs/submission/ (the deck), the capture section of REPORT.md (34a), the product twin, planner and agent logic.

## Risks
- The calibrated world is still synthetic; the % is set to match a vendor claim, so the result says "if expiry is 2% of sales, the agent cuts it by X% in our simulation", not that real distributors lose 2%.
- The cut may be smaller than -96% at scale (less spare capacity in receivers, budget caps). Report what comes out.
