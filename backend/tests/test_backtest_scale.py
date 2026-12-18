"""The backtest's size options and the calibrated world (evals/backtest.py). Small and fast: no Postgres."""
from __future__ import annotations

import pytest

from evals import backtest as bt
from evals import report


def test_defaults_keep_the_legacy_run():
    a = bt.parse_args([])
    assert (a.world, a.shops, a.days, a.seeds, a.jobs, a.baseline_only) == ("legacy", 40, 90, 5, 1, False)
    a = bt.parse_args(["--world", "calibrated", "--shops", "200", "--days", "365", "--seeds", "8", "--jobs", "6"])
    assert (a.world, a.shops, a.days, a.seeds, a.jobs) == ("calibrated", 200, 365, 8, 6)
    with pytest.raises(SystemExit):
        bt.parse_args(["--shops", "0"])
    with pytest.raises(SystemExit):
        bt.parse_args(["--set", "rate_sigma=1.5"])  # only with --baseline-only


def test_legacy_seed_1_baseline_is_unchanged():
    out = bt.run(1, False)  # the numbers in results/backtest.json before the calibrated world was added
    assert (out["expired_value"], out["sold_units"], out["lost_value"]) == (2168, 37090, 17354)


def test_routes_are_near_equal_and_capped():
    assert bt.route_sizes(200, 34) == [34, 34, 33, 33, 33, 33]
    assert bt.route_sizes(40, 40) == [40]
    assert sum(bt.route_sizes(7, 3)) == 7 and max(bt.route_sizes(7, 3)) <= 3


def test_overrides_change_only_the_named_parameter():
    w = bt.with_overrides(bt.CALIBRATED, ["rate_sigma=1.5", "fresh=[0.4,0.8]"])
    assert (w.rate_sigma, w.fresh, w.variants) == (1.5, (0.4, 0.8), bt.CALIBRATED.variants)
    with pytest.raises(SystemExit):
        bt.with_overrides(bt.CALIBRATED, ["nope=1"])


def test_tiny_calibrated_distributor_reports_a_year(tmp_path):
    w = bt.with_overrides(bt.CALIBRATED, ["variants=2", "burn_in=14"])
    res = bt.main(1, shops=4, days=21, world=w, route_shops=2)
    y = res["summary"]["distributor_year"]
    assert res["routes"] == [2, 2] and res["source"] == "synthetic"
    assert y["fee"] == 4 * 150 * 12 and y["sales_value"] > 0
    assert y["net_saved"] == round(y["expired_value_baseline"] - y["expired_value_agent"] - y["markdown_value"]) or \
        abs(y["net_saved"] - (y["expired_value_baseline"] - y["expired_value_agent"] - y["markdown_value"])) <= 1
    assert res["runs"][0]["stockbridge"]["left_pending"] == 0
    text = "\n".join(report.calibrated_section(res))
    assert "Calibrated distributor backtest" in text and "synthetic simulation" in text
    base = bt.baseline_only(w, 2, 21, 1)
    assert base["expired_pct"] >= 0 and base["sales_per_shop"] > 0


def test_indexed_twin_answers_like_the_product_twin():
    from twin.twin import Lot, RouteTwin, Shop

    def make(cls):
        shops = {s: Shop(s, s, 0, 0, 5000) for s in ("a", "b")}
        lots = [Lot("L1", "a", "maggi_14", "B1", 5, 30), Lot("L2", "a", "maggi_14", "B2", 3, 10),
                Lot("L3", "b", "maggi_14", "B3", 4, 20), Lot("L4", "a", "surf_10", "B4", 2, 50)]
        return cls("r", (0, 0), shops, lots, {("a", "maggi_14"): 0.1, ("b", "maggi_14"): 2.0})

    plain, fast = make(RouteTwin), make(bt.IndexedTwin)
    steps = [lambda t: t.record_sale("a", "maggi_14", 4),  # FEFO: takes L2 first
             lambda t: t.move_units("L1", "b", 2),
             lambda t: t.lots.append(Lot("R1", "b", "surf_10", "N1", 6, 40)),
             lambda t: t.lots.append(Lot("R2", "b", "maggi_14", "N2", 1, 20)),  # same expiry as L3: keeps list order
             lambda t: setattr(t, "lots", [lot for lot in t.lots if lot.qty > 0])]
    for step in steps:  # compare after every mutation the backtest makes
        step(plain)
        step(fast)
        for key in (("a", "maggi_14"), ("b", "maggi_14"), ("b", "surf_10"), ("a", "surf_10")):
            assert fast.stock(*key) == plain.stock(*key)
            assert [lot.id for lot in fast.shop_lots(*key)] == [lot.id for lot in plain.shop_lots(*key)]
        assert fast.at_risk() == plain.at_risk()


def test_compare_runs_every_policy_on_the_same_world():
    w = bt.with_overrides(bt.CALIBRATED, ["variants=2", "burn_in=14"])
    res = bt.compare(1, world=w, shops=3, days=21)
    assert list(res["policies"]) == ["baseline", "simple", "no_memory", "stockbridge", "always_yes"]
    assert res["label"].startswith("SYNTHETIC") and res["world"].startswith("calibrated")
    base = res["policies"]["baseline"]
    assert base["moves"] == 0 and base["owner_requests"] == 0
    with pytest.raises(ValueError):
        bt.run(1, "nope")
