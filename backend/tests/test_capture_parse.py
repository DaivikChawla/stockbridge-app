"""Pure capture tests (no database, no network): parsing in Latin and Devanagari script, cancellations, guardrails, the
constrained LLM call (with a fake HTTP transport), optional lines in the checksum, keyterms, UPI notifications."""
from __future__ import annotations

import json
from types import SimpleNamespace

import httpx
import pytest

from app.seed.catalogue import ITEMS
from app.seed.catalogue_extra import EXTRA_ITEMS, LOCAL_NAMES
from capture import capture, checksum, upi
from capture.capture import Line
from capture.catalogue import from_rows, tokens
from speech import keyterms, llm


def db_catalogue():
    """The demo distributor's 44 items as the API sees them (paise, local names), without a database."""
    rows = [SimpleNamespace(id=it.id, name=it.name, pack=it.pack, mrp_paise=it.price * 100, aliases=list(it.aliases),
                            local_names={"en": [f"{it.name} {it.pack}"], **LOCAL_NAMES[it.id]}, active=True)
            for it in ITEMS]
    rows += [SimpleNamespace(id=it.id, name=it.name, pack=it.pack, mrp_paise=it.mrp_paise, aliases=list(it.aliases),
                             local_names={"en": [f"{it.name} {it.pack}"], **LOCAL_NAMES[it.id]}, active=True)
             for it in EXTRA_ITEMS]
    return from_rows(rows)


CAT = db_catalogue()


def got(lines):
    return {tuple(ln.candidates): ln.qty for ln in lines}


# ---------------------------------------------------------------- parsing


def test_tokens_keep_devanagari_words_whole():
    assert tokens("भैया, दो सर्फ़ एक्सेल देना।") == ["भैया", "दो", "सर्फ", "एक्सेल", "देना"]


def test_codemix_transcript_with_devanagari_numbers():
    # What Sarvam's codemix mode writes: Hindi in Devanagari, brand names in Latin script.
    lines = capture.rule_parse("भैया तीन parle g और एक tata namak देना", CAT)
    assert got(lines) == {("parle_g_10", "parle_g_50"): 3, ("tata_salt_1kg",): 1}


def test_local_names_map_namak_and_double_roti():
    assert got(capture.rule_parse("ek namak do double roti", CAT)) == {("tata_salt_1kg",): 1, ("bread_400",): 2}
    assert got(capture.rule_parse("दो नमक", CAT)) == {("tata_salt_1kg",): 2}


def test_english_and_hindi_numbers_mix():
    assert got(capture.rule_parse("दो maggi and one colgate", CAT))[("colgate_100",)] == 1


def test_cancel_takes_back_the_last_item():
    lines = capture.rule_parse("do maggi ek lays, nahi rehne do, ek kurkure", CAT)
    assert ("lays_10",) not in got(lines)
    assert got(lines)[("kurkure_10",)] == 1


def test_quantity_is_capped_and_heard_drops_digit_runs():
    lines = capture.rule_parse("99 lays", CAT)
    assert lines[0].qty <= 50
    assert capture.clean_heard("lays 9876543210 wala") == "lays  wala"


def test_seed_catalogue_unchanged_for_the_evals():
    res = checksum.reconcile(capture.rule_parse("bhaiya teen parle g ek surf dena"), 50)
    assert res.status == "match" and "₹" not in res.note


# ---------------------------------------------------------------- LLM (fake transport, never the live API)


@pytest.fixture
def fake_llm(monkeypatch):
    calls = []

    def install(reply: dict | str | Exception):
        def handler(request: httpx.Request) -> httpx.Response:
            calls.append(json.loads(request.content))
            if isinstance(reply, Exception):
                raise reply
            content = reply if isinstance(reply, str) else json.dumps(reply)
            return httpx.Response(200, json={"choices": [{"message": {"content": content}}]})
        monkeypatch.setattr(llm, "transport", httpx.MockTransport(handler))
        monkeypatch.setattr(llm, "_cfg", lambda: ("test-key", "test-model", "http://nim.test/v1/chat/completions"))
        return calls
    return install


def test_llm_request_is_constrained_to_the_catalogue(fake_llm):
    calls = fake_llm({"lines": [{"op": "add", "qty": 2, "candidates": ["maggi_14", "maggi_56"], "heard": "maggi"}]})
    lines, parser = capture.parse("do maggi", catalogue=CAT)
    # The rules found the same line, so it is theirs; the model is still asked, constrained to this catalogue.
    assert parser == "rules" and got(lines) == {("maggi_14", "maggi_56"): 2} and len(calls) == 1
    schema = calls[0]["response_format"]["json_schema"]["schema"]
    enum = schema["properties"]["lines"]["items"]["properties"]["candidates"]["items"]["enum"]
    assert set(enum) == set(CAT.ids)


def test_llm_guardrails_drop_unknown_items_bad_qty_and_removed_lines(fake_llm):
    fake_llm({"lines": [
        {"op": "add", "qty": 1, "candidates": ["iphone_15"], "heard": "phone"},
        {"op": "add", "qty": 500, "candidates": ["lays_10"], "heard": "lays"},
        {"op": "add", "qty": 1, "candidates": ["kurkure_10"], "heard": "kurkure"},
        {"op": "add", "qty": 1, "candidates": ["colgate_100"], "heard": "colgate"},
        {"op": "remove", "qty": 1, "candidates": ["kurkure_10"], "heard": "kurkure"},
    ]})
    lines, parser = capture.parse("…", catalogue=CAT)
    assert parser == "llm" and got(lines) == {("colgate_100",): 1}


@pytest.mark.parametrize("reply", [httpx.ReadTimeout("slow"), "not json", {"lines": "x"}])
def test_llm_failure_falls_back_to_rules(fake_llm, reply):
    fake_llm(reply)
    lines, parser = capture.parse("ek namak", catalogue=CAT)
    assert parser == "rules" and got(lines) == {("tata_salt_1kg",): 1}


# ---------------------------------------------------------------- spoken quantities (task 34a, found on the S24)


@pytest.mark.parametrize("words, qty", [
    ("5 lays ke packet", 5), ("paanch lays", 5), ("पाँच लेज़", 5), ("पांच लेज़ का पैकेट", 5), ("5 Lay's", 5),
    ("छे lays", 6), ("छः lays", 6), ("gyarah lays", 11), ("barah lays", 12), ("pandrah lays", 15),
    ("पन्द्रह lays", 15), ("bees lays", 20), ("बीस lays", 20), ("unnis lays", 19),
])
def test_spoken_quantity_is_read(words, qty):
    assert got(capture.rule_parse(words, CAT)) == {("lays_10",): qty}


def test_do_before_an_item_is_two():
    assert got(capture.rule_parse("do maggi", CAT)) == {("maggi_14", "maggi_56"): 2}


def test_apostrophe_joins_the_word():
    assert tokens("Lay's chips") == ["lays", "chips"] and tokens("Lay’s") == ["lays"]


def test_words_that_are_not_numbers_stay_out():
    for w in ("tera", "bara", "sola", "no"):
        assert w not in capture.NUMBER_WORDS


def test_rules_keep_the_quantity_the_model_dropped(fake_llm):
    fake_llm({"lines": [{"op": "add", "qty": 1, "candidates": ["lays_10"], "heard": "lays"}]})
    lines, parser, answered = capture.parse_answered("5 lays ke packet", catalogue=CAT)
    assert got(lines) == {("lays_10",): 5} and parser == "rules" and answered
    assert [ln.source for ln in lines] == ["rules"]


def test_the_model_adds_an_item_the_rules_missed(fake_llm):
    fake_llm({"lines": [{"op": "add", "qty": 1, "candidates": ["lays_10"], "heard": "lays"},
                        {"op": "add", "qty": 2, "candidates": ["colgate_100"], "heard": "dant manjan"}]})
    lines, parser = capture.parse("5 lays aur do dant manjan", catalogue=CAT)
    assert got(lines) == {("lays_10",): 5, ("colgate_100",): 2} and parser == "rules"
    assert {tuple(ln.candidates): ln.source for ln in lines} == {("lays_10",): "rules", ("colgate_100",): "llm"}


def test_a_narrower_pack_from_the_model_is_not_counted_twice(fake_llm):
    fake_llm({"lines": [{"op": "add", "qty": 1, "candidates": ["maggi_14"], "heard": "maggi"}]})
    assert got(capture.parse("do maggi", catalogue=CAT)[0]) == {("maggi_14", "maggi_56"): 2}


def test_the_model_cannot_bring_back_an_item_taken_back(fake_llm):
    fake_llm({"lines": [{"op": "add", "qty": 2, "candidates": ["maggi_14", "maggi_56"], "heard": "maggi"},
                        {"op": "add", "qty": 1, "candidates": ["lays_10"], "heard": "lays"}]})
    assert got(capture.parse("do maggi ek lays, nahi rehne do", catalogue=CAT)[0]) == {("maggi_14", "maggi_56"): 2}


def test_taking_back_the_only_item_leaves_nothing_even_if_the_model_kept_it(fake_llm):
    fake_llm({"lines": [{"op": "add", "qty": 1, "candidates": ["lays_10"], "heard": "lays"}]})
    assert capture.parse_answered("ek lays, nahi rehne do", catalogue=CAT) == ([], "rules", True)


def test_a_count_the_rules_did_not_tie_to_the_item_comes_from_the_model(fake_llm):
    # Since task 36 the rules read "maggi, four packets" themselves.
    fake_llm({"lines": [{"op": "add", "qty": 4, "candidates": ["maggi_14"], "heard": "maggi four"}]})
    lines, parser = capture.parse("maggi, four packets", catalogue=CAT)
    assert got(lines) == {("maggi_14", "maggi_56"): 4} and parser == "rules" and lines[0].source == "rules"
    # Here the count is too far from the item for the rules: they took 1. The model heard four.
    lines, parser = capture.parse("maggi, I said four", catalogue=CAT)
    assert got(lines) == {("maggi_14", "maggi_56"): 4} and parser == "llm" and lines[0].source == "llm"
    # A number the rules did hear is never replaced.
    fake_llm({"lines": [{"op": "add", "qty": 4, "candidates": ["maggi_14"], "heard": "maggi"}]})
    assert got(capture.parse("ek maggi", catalogue=CAT)[0]) == {("maggi_14", "maggi_56"): 1}


def test_a_cancel_far_from_the_last_heard_item_does_not_take_it_back(fake_llm):
    # The rules don't know "dant manjan": "rehne do" is about it, not the maggi said three words earlier.
    fake_llm({"lines": [{"op": "add", "qty": 2, "candidates": ["maggi_14", "maggi_56"], "heard": "maggi"}]})
    assert got(capture.parse("do maggi, ek dant manjan, nahi rehne do", catalogue=CAT)[0]) == {
        ("maggi_14", "maggi_56"): 2}


@pytest.mark.parametrize("words", ["bees rupaye ka parle g", "das ka lays", "20 wala lays"])
def test_a_price_is_not_a_quantity(words):
    assert set(got(capture.rule_parse(words, CAT)).values()) == {1}
    assert not capture.rule_parse(words, CAT)[0].qty_said  # so the model may still give the count


def test_bill_label_is_rules_if_the_rules_decided_any_line():
    from app.capture_flow import pool_parser

    rows = [SimpleNamespace(parser="llm"), SimpleNamespace(parser="rules"), SimpleNamespace(parser="llm")]
    assert pool_parser(rows) == "rules" and pool_parser(rows[:1]) == "llm"


def test_a_count_between_two_items_is_not_used_twice(fake_llm):
    # "two" follows Surf and comes three words before Good Day: the rules can't tell whose it is, the model can.
    fake_llm({"lines": [{"op": "add", "qty": 2, "candidates": ["surf_20"], "heard": "surf two packets"},
                        {"op": "add", "qty": 1, "candidates": ["goodday_20"], "heard": "good day bada"}]})
    lines, _ = capture.parse("surf, two packets and good day bada", catalogue=CAT)
    assert got(lines) == {("surf_10", "surf_20"): 2, ("goodday_20",): 1}


def test_two_model_lines_for_packs_of_one_item_both_stay():
    lines = [Line(1, ["surf_10", "surf_20"], "washing powder", source="llm"), Line(1, ["surf_10"], "sachet", "llm")]
    with pytest.MonkeyPatch.context() as mp:
        mp.setattr(capture, "llm_parse", lambda *a, **k: lines)
        got_lines, parser = capture.parse("washing powder and one detergent sachet", catalogue=CAT)
    assert len(got_lines) == 2 and parser == "llm"


def test_a_later_order_in_other_words_survives_a_cancel(fake_llm):
    fake_llm({"lines": [{"op": "add", "qty": 1, "candidates": ["surf_20"], "heard": "large detergent pack"},
                        {"op": "add", "qty": 2, "candidates": ["goodday_10", "goodday_20"], "heard": "two good day"}]})
    lines, _ = capture.parse("ek surf, nahi chahiye. actually one large detergent pack and two good day", catalogue=CAT)
    assert got(lines) == {("goodday_10", "goodday_20"): 2, ("surf_20",): 1}


def test_only_the_model_found_items_then_its_lines_are_used(fake_llm):
    fake_llm({"lines": [{"op": "add", "qty": 2, "candidates": ["colgate_100"], "heard": "dant manjan"}]})
    lines, parser = capture.parse("do dant manjan", catalogue=CAT)
    assert got(lines) == {("colgate_100",): 2} and parser == "llm" and lines[0].source == "llm"


# ---------------------------------------------------------------- optional lines (noisy counter)


def test_extra_line_from_the_tv_becomes_a_confirm_question():
    # Customer: 3 Parle-G small + Surf ₹20 = ₹50. The TV advert adds Dettol.
    lines = [Line(3, ["parle_g_10", "parle_g_50"], "parle g"), Line(1, ["dettol_75"], "dettol"),
             Line(1, ["surf_10", "surf_20"], "surf")]
    res = checksum.reconcile_pool(lines, 5000, catalogue=CAT)
    assert res.status == "ask" and res.question["kind"] == "confirm"
    assert res.used == [0, 2]
    assert {b["item_id"] for b in res.bill} == {"parle_g_10", "surf_20"}
    assert res.question["left_out"] == [{"heard": "dettol", "qty": 1}]


def test_whole_set_that_fits_is_a_plain_match():
    lines = [Line(3, ["parle_g_10", "parle_g_50"], "parle g"), Line(1, ["surf_10", "surf_20"], "surf")]
    res = checksum.reconcile_pool(lines, 5000, catalogue=CAT)
    assert res.status == "match" and res.used is None


def test_too_many_pack_choices_is_never_a_match():
    lines = [Line(1, ["parle_g_10", "parle_g_50"], "parle")] * 8  # 256 choices
    assert checksum.reconcile(lines, 8000, catalogue=CAT).status == "match"
    assert checksum.reconcile(lines, 8000, max_combos=100, catalogue=CAT).status == "ask"


def test_two_ways_to_leave_lines_out_is_a_basket_choice():
    lines = [Line(1, ["lays_10"], "lays"), Line(1, ["kurkure_10"], "kurkure"), Line(1, ["tata_salt_1kg"], "namak")]
    res = checksum.reconcile_pool(lines, 1000, catalogue=CAT)
    assert res.status == "ask" and res.question["kind"] == "split" and len(res.question["baskets"]) == 2


def test_too_many_ways_stays_flagged():
    # Five single Rs 10 items for Rs 20: ten ways. Too many baskets to show, so the bill is flagged for the owner.
    ids = ["lays_10", "kurkure_10", "parle_g_10", "dairymilk_10", "goodday_10"]
    lines = [Line(1, [i], i) for i in ids]
    assert checksum.reconcile_pool(lines, 2000, catalogue=CAT).status == "mismatch"


# ---------------------------------------------------------------- keyterms


def test_keyterms_best_sellers_first_round_robin_and_limits():
    items = [("a", ["Amul Butter", "makhan"]), ("b", ["Parle-G", "parle", "x" * 70]), ("c", ["parle-g", "Lays"])]
    terms = keyterms.build(items)
    assert terms[:2] == ["Amul Butter", "Parle-G"]  # first names first; "parle-g" is a duplicate
    assert "x" * 70 not in terms and len(terms) <= 50
    many = [(str(i), [f"item {i}", f"alias {i}"]) for i in range(80)]
    assert len(keyterms.build(many)) == 50 and keyterms.build(many)[-1] == "item 49"


# ---------------------------------------------------------------- UPI notifications
# Synthetic fixtures: written from the public formats of each app; no real customer notification is used.
# Replace with real samples when the team collects them (prompt 20).

CREDITS = [
    ("com.phonepe.app", "Received ₹50", "₹50 received from RAHUL K", 5000, "phonepe"),
    ("com.phonepe.app.business", "", "आपको ₹120 प्राप्त हुए", 12000, "phonepe"),
    ("com.google.android.apps.nbu.paisa.user", "Rahul K paid you ₹38.00", "UPI Ref No 432112345678", 3800, "gpay"),
    ("com.google.android.apps.nbu.paisa.user", "", "Rahul K ने आपको ₹1,250 भेजे", 125000, "gpay"),
    ("net.one97.paytm", "", "Received ₹28 from Rahul in your Paytm account", 2800, "paytm"),
    ("com.paytm.business", "Paytm for Business", "₹45 प्राप्त हुए", 4500, "paytm"),
    ("in.org.npci.upiapp", "", "You have received Rs. 56.00 from rahul@okaxis. Ref: 432198765432", 5600, "bhim"),
    (None, "BHIM", "Rs 10 credited to your account", 1000, "bhim"),
    (None, "", "Rs 50 paid to you on GPay", 5000, "gpay"),
    ("net.one97.paytm", "Paytm", "Payment received: 240 INR. Available balance: ₹1,240", 24000, "paytm"),
]
NOT_CREDITS = [
    ("com.phonepe.app", "", "Paid ₹50 to Sri Sai Super Mart"),
    ("com.google.android.apps.nbu.paisa.user", "", "You paid ₹38 to Rahul"),
    ("com.google.android.apps.nbu.paisa.user", "", "Rahul requested ₹200 from you"),
    ("net.one97.paytm", "", "Cashback of ₹10 received"),
    ("net.one97.paytm", "", "Refund of ₹45 received"),
    ("com.phonepe.app", "", "₹50 का भुगतान किया गया"),
    ("in.org.npci.upiapp", "", "Rs 56 debited from your account"),
    ("com.whatsapp", "", "Received ₹50 lol"),
    ("com.phonepe.app", "", "Balance Rs 1,240 after Rs 50 received"),
    ("com.phonepe.app", "", "Payment received, ₹1,240 available balance"),
    ("com.phonepe.app", "", "Received ₹240, credited ₹300"),
    ("com.google.android.apps.nbu.paisa.user", "", "Rs 50 paid to your friend and received"),
]


@pytest.mark.parametrize(("package", "title", "text", "paise", "app"), CREDITS)
def test_upi_credits(package, title, text, paise, app):
    got_ = upi.parse(text, package, title)
    assert got_ is not None and (got_.amount_paise, got_.upi_app) == (paise, app)


@pytest.mark.parametrize(("package", "title", "text"), NOT_CREDITS)
def test_upi_non_credits_never_close_a_bill(package, title, text):
    assert upi.parse(text, package, title) is None


def test_upi_reference_is_read():
    assert upi.parse("Rahul K paid you ₹38.00 UPI Ref No 432112345678",
                     "com.google.android.apps.nbu.paisa.user").ref == "432112345678"


def test_chatter_the_model_reads_as_no_items_is_not_a_fallback(fake_llm):
    fake_llm({"lines": []})
    assert capture.parse("no typing the payment is the checksum", catalogue=CAT) == ([], "llm")
    # The rules still catch an order the model missed.
    lines, parser = capture.parse("ek namak", catalogue=CAT)
    assert parser == "rules" and got(lines) == {("tata_salt_1kg",): 1}


async def test_an_order_the_model_missed_is_not_recorded_as_a_fallback(fake_llm, monkeypatch):
    """The rules' lines are used and named as theirs, but the model did answer: no "language model didn't answer"."""
    from app import capture_flow as cf

    monkeypatch.setattr(cf.llm, "available", lambda: True)
    fake_llm({"lines": []})
    parsed = await cf.parse_text("ek namak", CAT)
    assert got(parsed.lines) == {("tata_salt_1kg",): 1}
    assert parsed.parser == "rules" and parsed.fallback is None
    fake_llm(httpx.ReadTimeout("slow"))
    parsed = await cf.parse_text("ek namak", CAT)
    assert parsed.parser == "rules" and parsed.fallback == "rules"


# ---------------------------------------------------------------- English at the counter (task 36, the finale is in English)

MAGGI, PARLE, GOODDAY = ("maggi_14", "maggi_56"), ("parle_g_10", "parle_g_50"), ("goodday_10", "goodday_20")


@pytest.mark.parametrize("words, want", [
    # articles and amounts
    ("a packet of Lays", {("lays_10",): 1}),
    ("a Maggi", {MAGGI: 1}),
    ("an Amul butter", {("amul_butter_100",): 1}),
    ("a couple of Maggi", {MAGGI: 2}),
    ("couple of Lays", {("lays_10",): 2}),
    ("half a dozen Lays", {("lays_10",): 6}),
    ("a dozen Kurkure", {("kurkure_10",): 12}),
    ("a few Lays", {("lays_10",): 1}),
    # the count after the item
    ("Lays, five packets", {("lays_10",): 5}),
    ("Maggi two", {MAGGI: 2}),
    ("Parle-G times three", {PARLE: 3}),
    ("Maggi x 3", {MAGGI: 3}),
    ("Maggi two and Lays three", {MAGGI: 2, ("lays_10",): 3}),
    ("Lays five please", {("lays_10",): 5}),
    # several items
    ("two Maggi and three Parle-G", {MAGGI: 2, PARLE: 3}),
    ("two packets of Lays and one Tata salt", {("lays_10",): 2, ("tata_salt_1kg",): 1}),
    ("2 Maggi 3 Parle G", {MAGGI: 2, PARLE: 3}),
    ("can I get a Maggi and two Lays", {MAGGI: 1, ("lays_10",): 2}),
    ("Maggi two Lays", {MAGGI: 1, ("lays_10",): 2}),
    # homophones are not counts; only a digit is
    ("I want to buy Maggi", {MAGGI: 1}),
    ("that's for Parle-G", {PARLE: 1}),
    ("one for me, and a Lays", {("lays_10",): 1}),
    ("Lays too", {("lays_10",): 1}),
    ("do you have Maggi", {MAGGI: 1}),
    ("do you have Maggi? two please", {MAGGI: 2}),
    ("a tin of Bournvita", {("bournvita_500",): 1}),
    # a price is the pack, not a count
    ("ten rupees Lays", {("lays_10",): 1}),
    ("Rs 10 Lays", {("lays_10",): 1}),
    ("Rs. 20 Good Day", {("goodday_20",): 1}),
    ("₹20 Good Day", {("goodday_20",): 1}),
    ("₹ 20 Good Day", {("goodday_20",): 1}),
    ("10rs Good Day", {("goodday_10",): 1}),
    ("Good Day, the 10 rupee pack", {("goodday_10",): 1}),
    ("Good Day 20", {("goodday_20",): 1}),
    ("two 10 rupee Good Day", {("goodday_10",): 2}),
    ("Parle-G 20/-", {PARLE: 1}),
    # names as speech engines write them
    ("lay", {("lays_10",): 1}),
    ("three Lay's", {("lays_10",): 3}),
    ("two Maggis", {MAGGI: 2}),
    ("parleg", {PARLE: 1}),
    ("Parle G", {PARLE: 1}),
    ("goodday", {GOODDAY: 1}),
    ("Good day", {GOODDAY: 1}),
    ("two Maggi noodles", {MAGGI: 2}),
    ("kit kat", {("kitkat_10",): 1}),
])
def test_english_counter_orders(words, want):
    assert got(capture.rule_parse(words, CAT)) == want


@pytest.mark.parametrize("words, want", [
    ("do maggi", {MAGGI: 2}),  # Hindi "do" before an item is two
    ("maggi do", {MAGGI: 1}),  # after it, "give"
    ("ek maggi de do", {MAGGI: 1}),
    ("do packet maggi", {MAGGI: 2}),
    ("teen parle g aur do lays dena", {PARLE: 3, ("lays_10",): 2}),
    ("bhaiya ek horlicks aur do lays dena", {("horlicks_500",): 1, ("lays_10",): 2}),
    ("das wala lays", {("lays_10",): 1}),
    ("ek das wala good day", {("goodday_10",): 1}),
])
def test_hindi_orders_still_read_the_same(words, want):
    assert got(capture.rule_parse(words, CAT)) == want


def test_a_count_said_after_the_item_is_the_rules_own():
    line = capture.rule_parse("Lays, five packets", CAT)[0]
    assert line.qty == 5 and line.qty_said


def test_english_take_back():
    assert got(capture.rule_parse("two Maggi and a Lays, no leave it", CAT)) == {MAGGI: 2}


def test_a_price_narrows_the_seed_catalogue_in_rupees_too():
    assert got(capture.rule_parse("20 rupees good day")) == {("goodday_20",): 1}


def test_the_model_cannot_turn_a_price_into_a_count(fake_llm):
    fake_llm({"lines": [{"op": "add", "qty": 20, "candidates": ["goodday_20"], "heard": "20 good day"}]})
    assert got(capture.parse("₹20 Good Day", catalogue=CAT)[0]) == {("goodday_20",): 1}


@pytest.mark.parametrize("words, want", [
    ("born vita", {("bournvita_500",): 1}),
    ("two parley g", {PARLE: 2}),
    ("Parlay G times two", {PARLE: 2}),
])
def test_names_as_english_speech_engines_write_them(words, want):
    assert got(capture.rule_parse(words, CAT)) == want


@pytest.mark.parametrize("words, want", [
    ("Surf, Rs 20 Good Day", {("surf_10", "surf_20"): 1, ("goodday_20",): 1}),  # the price is Good Day's
    ("Surf, teen packet Maggi", {("surf_10", "surf_20"): 1, MAGGI: 3}),
    ("Maggi, two packets of Lay's", {MAGGI: 1, ("lays_10",): 2}),
    ("one Lay's and 0 Maggi", {("lays_10",): 1, MAGGI: 1}),
])
def test_a_count_or_price_before_the_next_item_is_that_items(words, want):
    lines = capture.rule_parse(words, CAT)
    assert got(lines) == want and all(ln.qty >= 1 for ln in lines)


@pytest.mark.parametrize("words, model_qty, item, want", [
    ("I want to buy Maggi", 2, "maggi_14", 1),
    ("Do you have Maggi", 2, "maggi_14", 1),
    ("that's for Parle-G", 4, "parle_g_10", 1),
    ("Lays too", 2, "lays_10", 1),
    ("maggi, I said four", 4, "maggi_14", 4),  # a count was said: the model may tie it to the item
])
def test_the_model_cannot_read_a_homophone_as_a_count(fake_llm, words, model_qty, item, want):
    fake_llm({"lines": [{"op": "add", "qty": model_qty, "candidates": [item], "heard": words}]})
    lines, _ = capture.parse(words, catalogue=CAT)
    assert [ln.qty for ln in lines] == [want]


def _model(*lines: tuple[list[str], int]) -> dict:
    return {"lines": [{"op": "add", "qty": q, "candidates": c, "heard": ""} for c, q in lines]}


M_IDS, P_IDS = ["maggi_14", "maggi_56"], ["parle_g_10", "parle_g_50"]


def test_maggi_two_parle_three_stays_two_and_three_whatever_the_model_says(fake_llm):
    # The hand probe from the 14 Dec comparison: main billed two Parle-G.
    for reply in (_model((M_IDS, 2), (P_IDS, 3)), _model((M_IDS, 2), (P_IDS, 2)), _model((M_IDS, 3), (P_IDS, 2))):
        fake_llm(reply)
        lines, _ = capture.parse("Maggi two, Parle-G three", catalogue=CAT)
        assert got(lines) == {tuple(M_IDS): 2, tuple(P_IDS): 3}, reply


@pytest.mark.parametrize("words, qty", [("Maggi three, sorry four", 4), ("Maggi three no four", 4)])
def test_the_model_corrects_a_count_said_after_the_item(fake_llm, words, qty):
    fake_llm(_model((M_IDS, qty)))
    lines, _ = capture.parse(words, catalogue=CAT)
    assert got(lines) == {tuple(M_IDS): qty} and lines[0].source == "llm"


def test_a_count_said_before_the_item_is_never_the_models(fake_llm):
    fake_llm(_model((M_IDS, 4)))
    lines, _ = capture.parse("three Maggi, sorry four", catalogue=CAT)
    assert got(lines)[tuple(M_IDS)] == 3


def test_one_second_is_a_wait_and_rs_10_is_a_price_not_counts_for_the_model(fake_llm):
    fake_llm(_model((M_IDS, 1)))
    lines, _ = capture.parse("Maggi four please, one second", catalogue=CAT)
    assert got(lines) == {tuple(M_IDS): 4}
    fake_llm(_model((["lays_10"], 10)))
    lines, _ = capture.parse("Rs 10 Lays", catalogue=CAT)
    assert got(lines) == {("lays_10",): 1}


def test_de_do_is_give_not_two(fake_llm):
    fake_llm(_model((["parle_g_10"], 1), (["lays_10"], 2)))
    lines, _ = capture.parse("ek parleji fir chips de do", catalogue=CAT)
    assert got(lines).get(("lays_10",)) == 1


def test_a_model_line_with_no_name_is_dropped(fake_llm):
    fake_llm({"lines": [{"op": "add", "qty": 1, "candidates": ["lays_10"], "heard": "one packets"},
                        {"op": "add", "qty": 1, "candidates": ["goodday_10"], "heard": "one second"}]})
    lines, _ = capture.parse("give me Surf times 3, one packets, one second", catalogue=CAT)
    assert set(got(lines)) == {("surf_10", "surf_20")}


def test_a_changed_count_does_not_free_it_for_the_next_line(fake_llm):
    # Rules: Maggi 3 (after), Parle-G 4 (after). The model moves Maggi to 4 is blocked (Parle-G's), and Parle-G to 3
    # is blocked (Maggi's, as said), whatever order they are checked in.
    fake_llm(_model((M_IDS, 4), (P_IDS, 3)))
    lines, _ = capture.parse("Maggi three, Parle-G four", catalogue=CAT)
    assert got(lines) == {tuple(M_IDS): 3, tuple(P_IDS): 4}


@pytest.mark.parametrize("words, ids", [("surf 1 chhota", ("surf_10",)), ("ek chhota surf", ("surf_10",)),
                                        ("do bada maggi", ("maggi_56",)), ("maggi 2 bada", ("maggi_56",))])
def test_a_size_word_before_the_item_or_after_its_count_picks_the_pack(words, ids):
    assert set(got(capture.rule_parse(words, CAT))) == {ids}


@pytest.mark.parametrize(("words", "qty"), [
    ("ek chips dedo", 1), ("do chips dedo", 2), ("एक चिप्स दे दो", 1), ("एक चिपस देदो", 1),
])
def test_generic_chips_works_without_stored_alias(words, qty):
    catalogue = from_rows([SimpleNamespace(id="lays_10", name="Lay's", pack="₹10", mrp_paise=1000,
                                           aliases=["lays"], local_names={}, active=True)])
    assert got(capture.rule_parse(words, catalogue)) == {("lays_10",): qty}


def test_chips_keep_pack_choices_and_respect_brand_and_price():
    catalogue = from_rows([
        SimpleNamespace(id=item_id, name=name, pack=str(price), mrp_paise=price, category="snacks",
                        aliases=aliases, local_names={}, active=True)
        for item_id, name, price, aliases in [
            ("lays_10", "Lay's", 1000, ["lays"]),
            ("other_20", "Other Potato Chips", 2000, ["other"]),
        ]
    ])
    assert got(capture.rule_parse("ek chips dedo", catalogue)) == {("lays_10", "other_20"): 1}
    assert got(capture.rule_parse("ek lays chips dedo", catalogue)) == {("lays_10",): 1}
    assert got(capture.rule_parse("ek chips lays dedo", catalogue)) == {("lays_10",): 1}
    assert got(capture.rule_parse("ek das rupaye wali chips", catalogue)) == {("lays_10",): 1}
    assert capture.rule_parse("chip repair", catalogue) == []
    lines, removals, _, _ = capture.parse_with_removals("chips rehne do", False, catalogue)
    assert lines == [] and got(removals) == {("lays_10", "other_20"): 1}


@pytest.mark.parametrize(("transcript", "expected"), [
    ("एक गुड डे और दो मैगी दे दो", {("goodday_10", "goodday_20"): 1, MAGGI: 2}),
    ("दो पारले जी और एक कुरकुरे", {PARLE: 2, ("kurkure_10",): 1}),
    ("दो मैगी और एक लेज़, नहीं लेज़ रहने दो", {MAGGI: 2}),
])
def test_generic_hindi_names_keep_the_same_pack_choices_as_romanized_names(transcript, expected):
    assert got(capture.rule_parse(transcript, CAT)) == expected


@pytest.mark.parametrize(("transcript", "sku"), [
    ("एक मैगी चार वाला", "maggi_56"),
    ("एक पारले जी फैमिली पैक", "parle_g_50"),
    ("एक 14 रुपये वाली मैगी", "maggi_14"),
    ("एक 50 रुपये वाला पारले जी", "parle_g_50"),
])
def test_explicit_hindi_pack_names_and_prices_still_narrow(transcript, sku):
    assert got(capture.rule_parse(transcript, CAT)) == {(sku,): 1}
