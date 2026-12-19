"""Unit tests for cluster-aware pool matching, prefix/standalone cancellations, and pause clustering."""
from __future__ import annotations

import importlib.util
import unittest
from datetime import datetime, timedelta
from types import SimpleNamespace

from app.seed.catalogue import ITEMS
from app.seed.catalogue_extra import EXTRA_ITEMS, LOCAL_NAMES
from capture import capture, checksum
from capture.capture import Line
from capture.catalogue import from_rows


def _db_catalogue():
    rows = [
        SimpleNamespace(
            id=it.id,
            name=it.name,
            pack=it.pack,
            mrp_paise=it.price * 100,
            aliases=list(it.aliases),
            local_names={"en": [f"{it.name} {it.pack}"], **LOCAL_NAMES[it.id]},
            active=True,
        )
        for it in ITEMS
    ]
    rows += [
        SimpleNamespace(
            id=it.id,
            name=it.name,
            pack=it.pack,
            mrp_paise=it.mrp_paise,
            aliases=list(it.aliases),
            local_names={"en": [f"{it.name} {it.pack}"], **LOCAL_NAMES[it.id]},
            active=True,
        )
        for it in EXTRA_ITEMS
    ]
    return from_rows(rows)


CAT = _db_catalogue()


class CaptureImprovementsTest(unittest.TestCase):
    def test_contiguous_cluster_resolves_two_customer_same_price_tie(self) -> None:
        # Customer 1: 2 Lays + 1 Kurkure = Rs 30 (cluster g0).
        # Customer 2: 1 Parle-G + 1 Dairy Milk = Rs 20 (cluster g1).
        # Without cluster awareness, subset matching at paid=₹30 has multiple 3-unit subsets (2 lays + 1 parle-g, etc.).
        lines = [
            Line(2, ["lays_10"], "lays", group="g0"),
            Line(1, ["kurkure_10"], "kurkure", group="g0"),
            Line(1, ["parle_g_10"], "parle g", group="g1"),
            Line(1, ["dairymilk_10"], "dairy milk", group="g1"),
        ]
        res30 = checksum.reconcile_pool(lines, 3000, catalogue=CAT)
        self.assertEqual(res30.status, "ask")
        self.assertEqual(res30.question["kind"], "confirm")
        self.assertEqual(res30.used, [0, 1])

        res20 = checksum.reconcile_pool(lines, 2000, catalogue=CAT)
        self.assertEqual(res20.status, "ask")
        self.assertEqual(res20.question["kind"], "confirm")
        self.assertEqual(res20.used, [2, 3])

    def test_equal_amount_cluster_tie_is_a_basket_choice(self) -> None:
        # Both clusters equal Rs 20: never guess between two equal customer blocks; the owner taps one (p69).
        lines = [
            Line(2, ["lays_10"], "lays", group="g0"),
            Line(1, ["parle_g_10"], "parle g", group="g1"),
            Line(1, ["dairymilk_10"], "dairy milk", group="g1"),
        ]
        res = checksum.reconcile_pool(lines, 2000, catalogue=CAT)
        self.assertEqual(res.status, "ask")
        self.assertEqual(res.question["kind"], "split")
        self.assertEqual([b["used"] for b in res.question["baskets"]], [[0], [1, 2]])  # said first on the left

    def test_single_cluster_tv_noise_falls_through_to_subset_search(self) -> None:
        lines = [
            Line(3, ["parle_g_10", "parle_g_50"], "parle g", group="g0"),
            Line(1, ["dettol_75"], "dettol", group="g0"),
            Line(1, ["surf_10", "surf_20"], "surf", group="g0"),
        ]
        res = checksum.reconcile_pool(lines, 5000, catalogue=CAT)
        self.assertEqual(res.status, "ask")
        self.assertEqual(res.question["kind"], "confirm")
        self.assertEqual(res.used, [0, 2])

    def test_group_none_keeps_existing_subset_behavior(self) -> None:
        lines = [
            Line(1, ["lays_10"], "lays"),
            Line(1, ["kurkure_10"], "kurkure"),
            Line(1, ["tata_salt_1kg"], "namak"),
        ]
        res = checksum.reconcile_pool(lines, 1000, catalogue=CAT)
        self.assertEqual(res.question["kind"], "split")  # Lays or Kurkure: the owner taps, never a guess
        self.assertEqual([b["used"] for b in res.question["baskets"]], [[0], [1]])

    def test_prefix_cancellations_produce_removals(self) -> None:
        lines, removals, parser, _ = capture.parse_with_removals("cancel bread", use_llm=False, catalogue=CAT)
        self.assertEqual(lines, [])
        self.assertEqual(parser, "rules")
        self.assertEqual([(tuple(r.candidates), r.qty) for r in removals], [(("bread_400",), 1)])

        lines2, removals2, _, _ = capture.parse_with_removals("remove 2 lays", use_llm=False, catalogue=CAT)
        self.assertEqual(lines2, [])
        self.assertEqual([(tuple(r.candidates), r.qty) for r in removals2], [(("lays_10",), 2)])

        lines3, removals3, _, _ = capture.parse_with_removals("hata do maggi", use_llm=False, catalogue=CAT)
        self.assertEqual(lines3, [])
        self.assertEqual([(tuple(r.candidates), r.qty) for r in removals3], [(("maggi_14", "maggi_56"), 1)])

        lines4, removals4, _, _ = capture.parse_with_removals(
            "cancel maggi aur ek kurkure", use_llm=False, catalogue=CAT
        )
        self.assertEqual([(tuple(ln.candidates), ln.qty) for ln in lines4], [(("kurkure_10",), 1)])
        self.assertEqual([(tuple(r.candidates), r.qty) for r in removals4], [(("maggi_14", "maggi_56"), 1)])

    def test_standalone_suffix_cancellation_produces_removal(self) -> None:
        lines, removals, parser, _ = capture.parse_with_removals("maggi rehne do", use_llm=False, catalogue=CAT)
        self.assertEqual(lines, [])
        self.assertEqual(parser, "rules")
        self.assertEqual([(tuple(r.candidates), r.qty) for r in removals], [(("maggi_14", "maggi_56"), 1)])

        lines2, removals2, _, _ = capture.parse_with_removals("ek lays, nahi rehne do", use_llm=False, catalogue=CAT)
        self.assertEqual(lines2, [])
        self.assertEqual([(tuple(r.candidates), r.qty) for r in removals2], [(("lays_10",), 1)])
        self.assertEqual(
            capture.parse_answered("ek lays, nahi rehne do", use_llm=False, catalogue=CAT),
            ([], "rules", False),
        )

    def test_mid_utterance_self_correction_keeps_no_cross_removal(self) -> None:
        lines, removals, _, _ = capture.parse_with_removals(
            "do maggi ek lays, nahi rehne do", use_llm=False, catalogue=CAT
        )
        self.assertEqual([(tuple(ln.candidates), ln.qty) for ln in lines], [(("maggi_14", "maggi_56"), 2)])
        self.assertEqual(removals, [])

    def test_naming_an_earlier_item_again_to_cancel_it_takes_it_back(self) -> None:
        def got(text: str) -> tuple[list[tuple[tuple[str, ...], int]], list[Line]]:
            lines, removals, _, _ = capture.parse_with_removals(text, use_llm=False, catalogue=CAT)
            return [(tuple(ln.candidates), ln.qty) for ln in lines], removals

        self.assertEqual(got("ek colgate aur dairy milk, colgate cancel"), ([(("dairymilk_10",), 1)], []))
        self.assertEqual(got("ek lays, ek kurkure, kurkure hatao"), ([(("lays_10",), 1)], []))
        # Only the count said goes: "two Maggi, one Maggi cancel" leaves one.
        self.assertEqual(got("do maggi, ek maggi cancel"), ([(("maggi_14", "maggi_56"), 1)], []))
        # Taken back in the same breath: nothing to bill, and nothing to take off earlier customers' lines.
        self.assertEqual(got("ek colgate, colgate cancel"), ([], []))

    def test_model_removal_of_an_item_cancelled_in_this_utterance_is_not_a_cross_removal(self) -> None:
        original = capture._llm_parse_ops
        try:
            capture._llm_parse_ops = lambda *a, **k: (
                [Line(1, ["dairymilk_10"], "dairy milk", source="llm")],
                [Line(1, ["colgate_100"], "colgate", source="llm")],
            )
            lines, removals, _, _ = capture.parse_with_removals(
                "ek colgate aur dairy milk, colgate cancel", catalogue=CAT)
        finally:
            capture._llm_parse_ops = original
        self.assertEqual([(tuple(ln.candidates), ln.qty) for ln in lines], [(("dairymilk_10",), 1)])
        self.assertEqual(removals, [])

    @unittest.skipIf(importlib.util.find_spec("sqlmodel") is None, "sqlmodel not installed in standalone python")
    def test_as_lines_assigns_pause_clusters(self) -> None:
        from app.capture_flow import as_lines

        t0 = datetime(2026, 12, 16, 10, 0, 0)
        rows = [
            SimpleNamespace(
                qty=2,
                candidates=["lays_10"],
                heard="lays",
                parser="rules",
                utterance_id="u1",
                heard_at=t0,
            ),
            SimpleNamespace(
                qty=1,
                candidates=["kurkure_10"],
                heard="kurkure",
                parser="rules",
                utterance_id="u2",
                heard_at=t0 + timedelta(seconds=2),
            ),
            SimpleNamespace(
                qty=1,
                candidates=["parle_g_10"],
                heard="parle g",
                parser="rules",
                utterance_id="u3",
                heard_at=t0 + timedelta(seconds=8),
            ),
        ]
        out = as_lines(rows)  # type: ignore[arg-type]
        self.assertEqual([ln.group for ln in out], ["g0", "g0", "g1"])


if __name__ == "__main__":
    unittest.main()
