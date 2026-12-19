"""Inactive demo products retained for stock and sales history, plus local names for every item.

The 18 items in catalogue.py stay the capture evals' fixed catalogue, so their published numbers hold.
These 26 are real Indian products a Bengaluru kirana stocks. MRPs of the 13 in `LIVE_EXTRAS` were read from store
listings on 19 Dec 2026 (docs/catalogue-mrp.md); the rest are **indicative**. All money here is in paise.
"""
from __future__ import annotations

from dataclasses import dataclass, field


@dataclass(frozen=True)
class SeedItem:
    id: str
    name: str
    pack: str
    mrp_paise: int
    category: str
    shelf_life_days: int
    unit_cost_paise: int
    aliases: tuple[str, ...] = field(default_factory=tuple)


EXTRA_ITEMS: list[SeedItem] = [
    SeedItem("amul_butter_100", "Amul Butter", "100 g", 6600, "dairy", 180, 5960, ("amul butter", "makhan", "butter")),
    SeedItem("amul_taaza_500", "Amul Taaza milk", "500 ml", 2700, "dairy", 2, 2500, ("doodh", "amul doodh", "taaza")),
    SeedItem("md_dahi_400", "Mother Dairy Dahi", "400 g", 5000, "dairy", 7, 4400, ("dahi", "curd")),
    SeedItem("aashirvaad_atta_5kg", "Aashirvaad Atta", "5 kg", 30600, "staples", 90, 28130,
             ("atta", "aashirvaad", "ashirwad atta")),
    # p70: no bare "tel", or "parachute tel" would add a Fortune too.
    SeedItem("fortune_soya_1l", "Fortune Soyabean Oil", "1 L pouch", 19000, "staples", 270, 17530,
             ("fortune", "fortune tel", "soyabean tel", "refined tel")),
    SeedItem("tata_sampann_toor_1kg", "Tata Sampann Toor Dal", "1 kg", 19900, "staples", 270, 18070,
             ("toor dal", "arhar dal", "dal")),
    SeedItem("india_gate_basmati_1kg", "India Gate Basmati Rice", "1 kg", 16700, "staples", 540, 15030,
             ("chawal", "basmati", "india gate")),
    SeedItem("madhur_sugar_1kg", "Madhur Sugar", "1 kg", 5500, "staples", 730, 5000, ("cheeni", "sugar", "madhur")),
    SeedItem("everest_garam_masala_100", "Everest Garam Masala", "100 g", 11500, "spices", 365, 10000,
             ("garam masala", "everest")),
    SeedItem("mdh_chana_masala_100", "MDH Chana Masala", "100 g", 9200, "spices", 365, 8080, ("chana masala", "mdh")),
    SeedItem("tata_tea_premium_250", "Tata Tea Premium", "250 g", 14000, "beverages", 365, 12600,
             ("tata chai", "chai patti", "tata tea")),
    SeedItem("frooti_10", "Frooti", "₹10 pack", 1000, "beverages", 180, 800, ("frooti", "mango drink")),
    SeedItem("thums_up_250", "Thums Up", "250 ml", 2000, "beverages", 180, 1700, ("thums up", "thumsup", "cold drink")),
    SeedItem("bisleri_1l", "Bisleri water", "1 L", 2000, "beverages", 365, 1500, ("bisleri", "paani", "water bottle")),
    SeedItem("haldiram_bhujia_200", "Haldiram's Bhujia", "200 g", 6000, "snacks", 180, 5100,
             ("bhujia", "haldiram", "haldiram bhujia")),
    SeedItem("marie_gold_10", "Britannia Marie Gold", "₹10 pack", 1000, "biscuits", 180, 800,
             ("marie", "marie gold", "britannia marie")),
    SeedItem("hide_seek_30", "Parle Hide & Seek", "100 g", 3000, "biscuits", 180, 2600, ("hide and seek", "hide seek")),
    SeedItem("kitkat_10", "KitKat", "₹10", 1000, "chocolates", 270, 800, ("kitkat", "kit kat")),
    SeedItem("clinic_plus_2", "Clinic Plus shampoo", "₹2 sachet", 200, "personal care", 730, 160,
             ("clinic plus", "shampoo", "shampoo pouch")),
    SeedItem("lifebuoy_10", "Lifebuoy soap", "₹10", 1000, "personal care", 900, 800, ("lifebuoy", "lifebuoy sabun")),
    SeedItem("boroplus_40", "Boroplus cream", "₹40 tube", 4000, "personal care", 1095, 3400,
             ("boroplus", "boro plus", "cream")),
    SeedItem("parachute_100", "Parachute coconut oil", "100 ml", 3600, "personal care", 540, 3120,
             ("parachute", "parachute tel", "nariyal tel")),
    SeedItem("vim_bar_10", "Vim bar", "₹10", 1000, "home care", 730, 800, ("vim", "vim bar", "bartan sabun")),
    SeedItem("rin_bar_10", "Rin bar", "₹10", 1000, "home care", 730, 800, ("rin", "rin sabun")),
    SeedItem("harpic_500", "Harpic", "500 ml", 12000, "home care", 730, 10580, ("harpic", "toilet cleaner")),
    SeedItem("good_knight_refill", "Good Knight Gold Flash refill", "45 ml", 8500, "home care", 1095, 7400,
             ("good knight", "machhar", "refill")),
]

# Local names: how the item is written in Hindi (Devanagari). Display text and
# speech keyterms (prompt 14). English uses the pack label.
LOCAL_NAMES: dict[str, dict[str, list[str]]] = {
    "parle_g_10": {"hi": ["पारले जी", "छोटा पारले"]},
    "parle_g_50": {"hi": ["पारले जी फैमिली पैक", "बड़ा पारले"]},
    "goodday_10": {"hi": ["गुड डे", "छोटा गुड डे"]},
    "goodday_20": {"hi": ["गुड डे", "बड़ा गुड डे"]},
    "surf_10": {"hi": ["सर्फ़ एक्सेल", "छोटा सर्फ़"]},
    "surf_20": {"hi": ["सर्फ़ एक्सेल", "बड़ा सर्फ़"]},
    "maggi_14": {"hi": ["मैगी"]},
    "maggi_56": {"hi": ["मैगी चार वाला"]},
    "horlicks_500": {"hi": ["हॉर्लिक्स"]},
    "bournvita_500": {"hi": ["बॉर्नविटा"]},
    "bread_400": {"hi": ["ब्रेड", "डबल रोटी"]},
    "tata_salt_1kg": {"hi": ["टाटा नमक", "नमक"]},
    "dettol_75": {"hi": ["डेटॉल साबुन"]},
    "colgate_100": {"hi": ["कोलगेट", "पेस्ट"]},
    "lays_10": {"hi": ["लेज़", "चिप्स"]},
    "kurkure_10": {"hi": ["कुरकुरे"]},
    "dairymilk_10": {"hi": ["डेयरी मिल्क"]},
    "kissan_jam_200": {"hi": ["किसान जैम"]},
    "amul_butter_100": {"hi": ["अमूल मक्खन"]},
    "amul_taaza_500": {"hi": ["अमूल ताज़ा दूध"]},
    "md_dahi_400": {"hi": ["मदर डेयरी दही"]},
    "aashirvaad_atta_5kg": {"hi": ["आशीर्वाद आटा"]},
    "fortune_soya_1l": {"hi": ["फॉर्च्यून सोयाबीन तेल"]},
    "tata_sampann_toor_1kg": {"hi": ["तूर दाल", "अरहर दाल"]},
    "india_gate_basmati_1kg": {"hi": ["इंडिया गेट बासमती चावल"]},
    "madhur_sugar_1kg": {"hi": ["मधुर चीनी"]},
    "everest_garam_masala_100": {"hi": ["एवरेस्ट गरम मसाला"]},
    "mdh_chana_masala_100": {"hi": ["एमडीएच चना मसाला"]},
    "tata_tea_premium_250": {"hi": ["टाटा चाय"]},
    "frooti_10": {"hi": ["फ्रूटी"]},
    "thums_up_250": {"hi": ["थम्स अप"]},
    "bisleri_1l": {"hi": ["बिसलेरी पानी"]},
    "haldiram_bhujia_200": {"hi": ["हल्दीराम भुजिया"]},
    "marie_gold_10": {"hi": ["मैरी गोल्ड"]},
    "hide_seek_30": {"hi": ["हाइड एंड सीक"]},
    "kitkat_10": {"hi": ["किटकैट"]},
    "clinic_plus_2": {"hi": ["क्लिनिक प्लस शैम्पू"]},
    "lifebuoy_10": {"hi": ["लाइफबॉय साबुन"]},
    "boroplus_40": {"hi": ["बोरोप्लस क्रीम"]},
    "parachute_100": {"hi": ["पैराशूट नारियल तेल"]},
    "vim_bar_10": {"hi": ["विम बार"]},
    "rin_bar_10": {"hi": ["रिन साबुन"]},
    "harpic_500": {"hi": ["हार्पिक"]},
    "good_knight_refill": {"hi": ["गुड नाइट रिफिल"]},
}

# p70: extra items live in the demo catalogue, MRPs checked on 19 Dec 2026 (docs/catalogue-mrp.md). Prices that
# rarely add up the same keep two customers' items apart; see evals/catalogue_clash.py.
LIVE_EXTRAS = frozenset({
    "amul_butter_100", "amul_taaza_500", "md_dahi_400", "aashirvaad_atta_5kg", "fortune_soya_1l",
    "tata_sampann_toor_1kg", "india_gate_basmati_1kg", "everest_garam_masala_100", "mdh_chana_masala_100",
    "haldiram_bhujia_200", "parachute_100", "vim_bar_10", "harpic_500",
})

# p70: the live demo's MRPs for the 18 fixed items, where a store listing shows a different printed price. The
# capture evals keep catalogue.py's prices, so their published numbers hold.
LIVE_MRP_PAISE = {
    "maggi_14": 1500, "maggi_56": 6000, "horlicks_500": 25900, "bread_400": 4500, "tata_salt_1kg": 3200,
    "dettol_75": 4000, "colgate_100": 7300, "kissan_jam_200": 9000,
}
