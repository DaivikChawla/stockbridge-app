"""p70: the live demo catalogue: 18 fixed items plus 13 at checked real MRPs, and their spoken names stay apart."""
from __future__ import annotations

from types import SimpleNamespace

import pytest

from app.seed.catalogue import ITEMS
from app.seed.catalogue_extra import EXTRA_ITEMS, LIVE_EXTRAS, LOCAL_NAMES
from capture import capture
from capture.catalogue import from_rows


def _live():
    rows = [SimpleNamespace(id=i.id, name=i.name, pack=i.pack, mrp_paise=i.price * 100, aliases=list(i.aliases),
                            local_names={"en": [f"{i.name} {i.pack}"], **LOCAL_NAMES[i.id]}, active=True)
            for i in ITEMS]
    rows += [SimpleNamespace(id=i.id, name=i.name, pack=i.pack, mrp_paise=i.mrp_paise, aliases=list(i.aliases),
                             local_names={"en": [f"{i.name} {i.pack}"], **LOCAL_NAMES[i.id]},
                             active=i.id in LIVE_EXTRAS) for i in EXTRA_ITEMS]
    return from_rows(rows)


CAT = _live()


def test_the_live_catalogue_has_31_items():
    assert len(CAT.by_id) == 31


@pytest.mark.parametrize(("said", "item"), [
    ("ek parachute tel", "parachute_100"), ("ek fortune tel", "fortune_soya_1l"), ("ek garam masala",
    "everest_garam_masala_100"), ("ek chana masala", "mdh_chana_masala_100"), ("ek toor dal", "tata_sampann_toor_1kg"),
    ("ek atta", "aashirvaad_atta_5kg"), ("ek vim", "vim_bar_10"), ("ek harpic", "harpic_500"),
    ("ek bhujia", "haldiram_bhujia_200"), ("ek dahi", "md_dahi_400"), ("ek doodh", "amul_taaza_500"),
    ("ek amul butter", "amul_butter_100"), ("ek chawal", "india_gate_basmati_1kg"),
])
def test_each_new_item_is_heard_as_itself_and_nothing_else(said, item):
    lines, *_ = capture.parse_with_removals(said, use_llm=False, catalogue=CAT)
    assert [ln.candidates for ln in lines] == [[item]]


def test_the_old_phrases_still_parse_the_same():
    lines, *_ = capture.parse_with_removals("do lays ek kurkure", use_llm=False, catalogue=CAT)
    assert [(ln.qty, ln.candidates) for ln in lines] == [(2, ["lays_10"]), (1, ["kurkure_10"])]
