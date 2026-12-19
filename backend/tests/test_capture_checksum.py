from capture import capture, checksum


def parse(t):
    return capture.parse(t, use_llm=False)[0]


def test_number_words_and_items():
    lines = parse("bhaiya teen parle g ek surf dena")
    got = {tuple(l.candidates): l.qty for l in lines}
    assert len(lines) == 2
    assert any(q == 3 for q in got.values()) and any(q == 1 for q in got.values())


def test_multiword_alias_counts_once():
    lines = parse("ek dairy milk chocolate")
    assert len(lines) == 1 and lines[0].qty == 1


def test_amount_resolves_pack_size():
    res = checksum.reconcile(parse("bhaiya teen parle g ek surf dena"), 50)
    assert res.status == "match"
    assert sum(b["price"] * b["qty"] for b in res.bill) == 50


def test_ambiguous_amount_asks_one_question():
    res = checksum.reconcile(parse("ek good day ek surf de do"), 30)
    assert res.status == "ask"
    assert len(res.question["options"]) >= 2


def test_answer_then_match():
    lines = parse("ek good day ek surf de do")
    res = checksum.reconcile(lines, 30)
    q = res.question
    pick = q["options"][0]["item_id"]
    res2 = checksum.reconcile(checksum.apply_answer(lines, q["line"], pick), 30)
    assert res2.status == "match"


def test_mismatch_never_saves():
    res = checksum.reconcile(parse("do maggi aur ek lays"), 999)
    assert res.status == "mismatch"


def test_cash_needs_confirmation():
    res = checksum.reconcile(parse("tata namak ek packet"), None)
    assert res.status == "cash_confirm"


def test_nothing_heard():
    assert checksum.reconcile(parse("haan ji kitne hue"), 20).status == "empty"


# ---- p66: this shop's stock puts the likely basket first; the owner still picks ----

def _again(paid):
    return lambda narrowed: checksum.reconcile(narrowed, paid)


def _ids(res):
    return [o["item_id"] for o in res.question["options"]]


def test_stock_puts_the_basket_that_fits_the_shelf_first_but_still_asks():
    lines = parse("ek good day ek surf de do")  # ₹30: Good Day 10 + Surf 20, or Good Day 20 + Surf 10
    res = checksum.reconcile(lines, 30)
    assert res.status == "ask"
    q_item = lines[res.question["line"]].candidates
    in_stock = {"goodday_20", "surf_10", "surf_20"}  # no ₹10 Good Day on the shelf
    got = checksum.with_stock(res, lines, in_stock, _again(30))
    assert got.status == "ask" and got.question["kind"] == "pack" and got.note == checksum.STOCK_NOTE
    likely = "goodday_20" if "goodday_20" in q_item else "surf_10"
    assert _ids(got)[0] == likely and sorted(_ids(got)) == sorted(_ids(res))


def test_stock_never_changes_a_bill_that_already_fits_one_way_or_none():
    lines = parse("bhaiya teen parle g ek surf dena")
    one = checksum.reconcile(lines, 50)
    assert checksum.with_stock(one, lines, {"parle_g_50"}, _again(50)) is one
    none = checksum.reconcile(lines, 999)
    assert checksum.with_stock(none, lines, {"parle_g_10"}, _again(999)) is none


def test_no_stock_records_or_every_pack_in_stock_changes_nothing():
    lines = parse("ek good day ek surf de do")
    res = checksum.reconcile(lines, 30)
    assert checksum.with_stock(res, lines, None, _again(30)) is res
    assert checksum.with_stock(res, lines, {"goodday_10", "goodday_20", "surf_10", "surf_20"}, _again(30)) is res


def test_a_line_with_no_pack_in_stock_keeps_all_its_packs():
    lines = parse("ek good day ek surf de do")
    narrowed = checksum.narrow_to_stock(lines, {"surf_20"})
    assert narrowed is not None
    gd = next(n for n in narrowed if any(c.startswith("goodday") for c in n.candidates))
    assert set(gd.candidates) == {"goodday_10", "goodday_20"}  # records may be behind a delivery
    sf = next(n for n in narrowed if any(c.startswith("surf") for c in n.candidates))
    assert sf.candidates == ["surf_20"]


def test_stock_that_leaves_no_fit_keeps_the_question():
    lines = parse("ek good day ek surf de do")
    res = checksum.reconcile(lines, 30)
    got = checksum.with_stock(res, lines, {"goodday_10", "surf_10"}, _again(30))  # 10 + 10 = 20, not 30
    assert got is res


def test_a_shop_with_both_pack_sizes_still_gets_the_one_tap_basket_choice():
    lines = parse("ek good day ek surf de do")
    res = checksum.reconcile(lines, 30)
    got = checksum.with_stock(res, lines, {"goodday_10", "goodday_20", "surf_10", "surf_20", "maggi_14"}, _again(30))
    assert got.status == "ask" and got.question["kind"] == "pack" and len(got.question["options"]) == 2
