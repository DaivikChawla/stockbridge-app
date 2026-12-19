"""Pure rules: lot allocation, the next van day, khata parsing, reorder within budget, GST maths."""
from __future__ import annotations

from datetime import date

import pytest

from agent import khata, reorder
from agent.rules import Take, allocate, ask_text, next_visit, plural, rate_words
from app.seed import demo_data
from docs_gen.gst import tax_line


def test_allocation_never_exceeds_either_yes():
    takes = [Take("r1", "m1", 7, 0.5), Take("r2", "m2", 2, 0.3), Take("r3", "m3", 4, 0.9)]
    for supply in range(0, 15):
        a = allocate(supply, takes)
        assert sum(a.values()) <= supply
        for t in takes:
            assert 0 <= a[t.move_id] <= t.accepted
    assert allocate(5, takes) == {"m3": 4, "m1": 1, "m2": 0}  # fastest seller first


def test_next_visit_uses_route_days():
    sat = date(2026, 12, 12)
    assert next_visit([2, 4], sat) == date(2026, 12, 15)  # Tue
    assert next_visit([2, 4], date(2026, 12, 15)) == date(2026, 12, 17)  # Thu
    assert next_visit([], sat, 2) == date(2026, 12, 14)


def test_take_message_quotes_only_the_receivers_own_rate():
    text, params = ask_text("take", "take_back", 6, "Horlicks 500 g", "B2307", date(2027, 1, 22), 240, 240, 3.0,
                            date(2026, 12, 15))
    assert "You sell about 3 a week" in text and "Sri Sai" not in text  # the giver (key sharma)
    assert params["weekly_sales"] == 3 and "credit_paise" not in params


@pytest.mark.parametrize(("weekly", "words"), [
    (3.0, "You sell about 3 a week."), (0.6, "You sell about 1 a week."), (0.25, "You sell about 1 every 4 weeks."),
    (0.1, "You sell about 1 every 10 weeks."), (0.0, "You have not sold any lately."),
])
def test_a_slow_sellers_rate_never_reads_zero_a_week(weekly, words):
    assert rate_words(weekly) == words
    for mode in ("take_back", "clearance"):
        text, params = ask_text("take", mode, 2, "Horlicks 500 g", "B2307", date(2027, 1, 22), 240, 120, weekly,
                                date(2026, 12, 15))
        assert words in text and "about 0 a week" not in text
        assert params["weekly_sales"] == round(weekly)  # the apps' and WhatsApp's templates still get a number


def test_a_receiver_that_already_agreed_is_asked_only_for_more():
    text, params = ask_text("take", "take_back", 5, "Horlicks 500 g", "B2307", date(2027, 1, 22), 240, 240, 2.0,
                            date(2026, 12, 15), already=3)
    assert text.startswith("5 more × Horlicks 500 g (already agreed: 3)")
    assert params["qty"] == 5 and params["already_agreed"] == 3
    text, params = ask_text("take", "take_back", 5, "Horlicks 500 g", "B2307", date(2027, 1, 22), 240, 240, 2.0,
                            date(2026, 12, 15))
    assert "more" not in text and "already_agreed" not in params


def test_counts_in_the_agent_log_are_plural_only_above_one():
    assert [plural(n, "move") for n in (0, 1, 2)] == ["0 moves", "1 move", "2 moves"]


@pytest.mark.parametrize(("said", "label", "rupees"), [
    ("Sharma ji 120 udhaar", "Sharma ji", 120),
    ("Sharma ji ne 50 diye", "Sharma ji", -50),
    ("Gupta aunty do sau udhaar likho", "Gupta Aunty", 200),
    ("Raju dedh sau", "Raju", 150),
    ("शर्मा जी 80 उधार", "शर्मा जी", 80),
    ("Pinky ne pachas wapas kiye", "Pinky", -50),
    ("Sharma ji 1,200 udhaar", "Sharma ji", 1200),
    ("Sharma ji 1, 200 udhaar", "Sharma ji", 1200),
    ("Sharma ji ne ₹1,500 diye", "Sharma ji", -1500),
    ("Sharma ji 1,25,000 udhaar", "Sharma ji", 125000),
    ("Sharma ji, 125,000 udhaar", "Sharma ji", 125000),
    ("शर्मा जी १,२०० उधार", "शर्मा जी", 1200),
])
def test_khata_parses_spoken_lines(said, label, rupees):
    line = khata.parse(said)
    assert line is not None and line.customer_label == label and line.amount_rupees == rupees


@pytest.mark.parametrize("said", ["udhaar", "120 udhaar", "Sharma ji udhaar", "Sharma ji 1,20 udhaar",
                                  "Sharma ji 2,000.50 udhaar", "Sharma ji 10,00,000 udhaar",
                                  "Sharma 120 ਵਾਪਸ"])  # unread script: never guessed as new credit
def test_khata_asks_again_when_name_or_amount_is_missing(said):
    assert khata.parse(said) is None


def test_reorder_stays_inside_the_budget_and_prefers_take_back():
    twin = demo_data.build()
    for budget in (0, 300, 1500, 6000):
        lines = reorder.suggest(twin, "school", budget, 3)
        assert sum(ln.amount for ln in lines) <= budget
    lines = reorder.suggest(twin, "school", 6000, 3)
    horlicks = [ln for ln in lines if ln.item_id == "horlicks_500"]
    if horlicks:
        assert horlicks[0].source == "take_back"  # Sharma's surplus Horlicks before fresh stock
    assert all(ln.reason for ln in lines)


def test_gst_backs_out_the_taxable_value():
    t = tax_line("biscuits", 10500)
    assert (t.hsn, t.rate, t.taxable_paise, t.cgst_paise + t.sgst_paise) == ("1905", 5.0, 10000, 500)
    assert tax_line("bakery", 4000).cgst_paise == 0
    assert tax_line("staples", 1000).hsn == "per item"
