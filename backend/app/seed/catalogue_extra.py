"""The rest of the demo distributor's catalogue (database seed only), plus local names for every item.

The 18 items in catalogue.py stay the capture evals' fixed catalogue, so their published numbers hold.
These 26 are real Indian products a Patiala kirana stocks. MRPs are **indicative**: printed prices change,
and they are rounded to what the packs carried in 2026. All money here is in paise.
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
    SeedItem("amul_butter_100", "Amul Butter", "100 g", 6200, "dairy", 180, 5600, ("amul butter", "makhan", "butter")),
    SeedItem("amul_taaza_500", "Amul Taaza milk", "500 ml", 2700, "dairy", 2, 2500, ("doodh", "amul doodh", "taaza")),
    SeedItem("md_dahi_400", "Mother Dairy Dahi", "400 g", 5000, "dairy", 7, 4400, ("dahi", "curd")),
    SeedItem("aashirvaad_atta_5kg", "Aashirvaad Atta", "5 kg", 28500, "staples", 90, 26200,
             ("atta", "aashirvaad", "ashirwad atta")),
    SeedItem("fortune_soya_1l", "Fortune Soyabean Oil", "1 L pouch", 15500, "staples", 270, 14300,
             ("fortune", "fortune tel", "soyabean tel", "tel")),
    SeedItem("tata_sampann_toor_1kg", "Tata Sampann Toor Dal", "1 kg", 18500, "staples", 270, 16800,
             ("toor dal", "arhar dal", "dal")),
    SeedItem("india_gate_basmati_1kg", "India Gate Basmati Rice", "1 kg", 13000, "staples", 540, 11700,
             ("chawal", "basmati", "india gate")),
    SeedItem("madhur_sugar_1kg", "Madhur Sugar", "1 kg", 5500, "staples", 730, 5000, ("cheeni", "sugar", "madhur")),
    SeedItem("everest_garam_masala_100", "Everest Garam Masala", "100 g", 9200, "spices", 365, 8000,
             ("garam masala", "everest")),
    SeedItem("mdh_chana_masala_100", "MDH Chana Masala", "100 g", 8200, "spices", 365, 7200, ("chana masala", "mdh")),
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
    SeedItem("parachute_100", "Parachute coconut oil", "100 ml", 5200, "personal care", 540, 4500,
             ("parachute", "nariyal tel")),
    SeedItem("vim_bar_10", "Vim bar", "₹10", 1000, "home care", 730, 800, ("vim", "vim bar", "bartan sabun")),
    SeedItem("rin_bar_10", "Rin bar", "₹10", 1000, "home care", 730, 800, ("rin", "rin sabun")),
    SeedItem("harpic_500", "Harpic", "500 ml", 11000, "home care", 730, 9700, ("harpic", "toilet cleaner")),
    SeedItem("good_knight_refill", "Good Knight Gold Flash refill", "45 ml", 8500, "home care", 1095, 7400,
             ("good knight", "machhar", "refill")),
]

# Local names: how the item is written in Hindi (Devanagari) and Punjabi (Gurmukhi). Display text and
# speech keyterms (prompt 14). English uses the pack label.
LOCAL_NAMES: dict[str, dict[str, list[str]]] = {
    "parle_g_10": {"hi": ["पारले जी", "छोटा पारले"], "pa": ["ਪਾਰਲੇ ਜੀ", "ਛੋਟਾ ਪਾਰਲੇ"]},
    "parle_g_50": {"hi": ["पारले जी फैमिली पैक", "बड़ा पारले"], "pa": ["ਪਾਰਲੇ ਜੀ ਫੈਮਿਲੀ ਪੈਕ", "ਵੱਡਾ ਪਾਰਲੇ"]},
    "goodday_10": {"hi": ["गुड डे", "छोटा गुड डे"], "pa": ["ਗੁੱਡ ਡੇ", "ਛੋਟਾ ਗੁੱਡ ਡੇ"]},
    "goodday_20": {"hi": ["गुड डे", "बड़ा गुड डे"], "pa": ["ਗੁੱਡ ਡੇ", "ਵੱਡਾ ਗੁੱਡ ਡੇ"]},
    "surf_10": {"hi": ["सर्फ़ एक्सेल", "छोटा सर्फ़"], "pa": ["ਸਰਫ਼ ਐਕਸਲ", "ਛੋਟਾ ਸਰਫ਼"]},
    "surf_20": {"hi": ["सर्फ़ एक्सेल", "बड़ा सर्फ़"], "pa": ["ਸਰਫ਼ ਐਕਸਲ", "ਵੱਡਾ ਸਰਫ਼"]},
    "maggi_14": {"hi": ["मैगी"], "pa": ["ਮੈਗੀ"]},
    "maggi_56": {"hi": ["मैगी चार वाला"], "pa": ["ਮੈਗੀ ਚਾਰ ਵਾਲਾ"]},
    "horlicks_500": {"hi": ["हॉर्लिक्स"], "pa": ["ਹਾਰਲਿਕਸ"]},
    "bournvita_500": {"hi": ["बॉर्नविटा"], "pa": ["ਬੋਰਨਵੀਟਾ"]},
    "bread_400": {"hi": ["ब्रेड", "डबल रोटी"], "pa": ["ਬ੍ਰੈੱਡ", "ਡਬਲ ਰੋਟੀ"]},
    "tata_salt_1kg": {"hi": ["टाटा नमक", "नमक"], "pa": ["ਟਾਟਾ ਨਮਕ", "ਨਮਕ", "ਲੂਣ"]},
    "dettol_75": {"hi": ["डेटॉल साबुन"], "pa": ["ਡੇਟੋਲ ਸਾਬਣ"]},
    "colgate_100": {"hi": ["कोलगेट", "पेस्ट"], "pa": ["ਕੋਲਗੇਟ", "ਪੇਸਟ"]},
    "lays_10": {"hi": ["लेज़", "चिप्स"], "pa": ["ਲੇਅਜ਼", "ਚਿਪਸ"]},
    "kurkure_10": {"hi": ["कुरकुरे"], "pa": ["ਕੁਰਕੁਰੇ"]},
    "dairymilk_10": {"hi": ["डेयरी मिल्क"], "pa": ["ਡੇਅਰੀ ਮਿਲਕ"]},
    "kissan_jam_200": {"hi": ["किसान जैम"], "pa": ["ਕਿਸਾਨ ਜੈਮ"]},
    "amul_butter_100": {"hi": ["अमूल मक्खन"], "pa": ["ਅਮੂਲ ਮੱਖਣ"]},
    "amul_taaza_500": {"hi": ["अमूल ताज़ा दूध"], "pa": ["ਅਮੂਲ ਤਾਜ਼ਾ ਦੁੱਧ"]},
    "md_dahi_400": {"hi": ["मदर डेयरी दही"], "pa": ["ਮਦਰ ਡੇਅਰੀ ਦਹੀਂ"]},
    "aashirvaad_atta_5kg": {"hi": ["आशीर्वाद आटा"], "pa": ["ਆਸ਼ੀਰਵਾਦ ਆਟਾ"]},
    "fortune_soya_1l": {"hi": ["फॉर्च्यून सोयाबीन तेल"], "pa": ["ਫਾਰਚਿਊਨ ਸੋਇਆਬੀਨ ਤੇਲ"]},
    "tata_sampann_toor_1kg": {"hi": ["तूर दाल", "अरहर दाल"], "pa": ["ਅਰਹਰ ਦਾਲ"]},
    "india_gate_basmati_1kg": {"hi": ["इंडिया गेट बासमती चावल"], "pa": ["ਇੰਡੀਆ ਗੇਟ ਬਾਸਮਤੀ ਚੌਲ"]},
    "madhur_sugar_1kg": {"hi": ["मधुर चीनी"], "pa": ["ਮਧੁਰ ਖੰਡ"]},
    "everest_garam_masala_100": {"hi": ["एवरेस्ट गरम मसाला"], "pa": ["ਐਵਰੈਸਟ ਗਰਮ ਮਸਾਲਾ"]},
    "mdh_chana_masala_100": {"hi": ["एमडीएच चना मसाला"], "pa": ["ਐਮਡੀਐਚ ਛੋਲੇ ਮਸਾਲਾ"]},
    "tata_tea_premium_250": {"hi": ["टाटा चाय"], "pa": ["ਟਾਟਾ ਚਾਹ"]},
    "frooti_10": {"hi": ["फ्रूटी"], "pa": ["ਫਰੂਟੀ"]},
    "thums_up_250": {"hi": ["थम्स अप"], "pa": ["ਥਮਜ਼ ਅੱਪ"]},
    "bisleri_1l": {"hi": ["बिसलेरी पानी"], "pa": ["ਬਿਸਲੇਰੀ ਪਾਣੀ"]},
    "haldiram_bhujia_200": {"hi": ["हल्दीराम भुजिया"], "pa": ["ਹਲਦੀਰਾਮ ਭੁਜੀਆ"]},
    "marie_gold_10": {"hi": ["मैरी गोल्ड"], "pa": ["ਮੈਰੀ ਗੋਲਡ"]},
    "hide_seek_30": {"hi": ["हाइड एंड सीक"], "pa": ["ਹਾਈਡ ਐਂਡ ਸੀਕ"]},
    "kitkat_10": {"hi": ["किटकैट"], "pa": ["ਕਿਟਕੈਟ"]},
    "clinic_plus_2": {"hi": ["क्लिनिक प्लस शैम्पू"], "pa": ["ਕਲੀਨਿਕ ਪਲੱਸ ਸ਼ੈਂਪੂ"]},
    "lifebuoy_10": {"hi": ["लाइफबॉय साबुन"], "pa": ["ਲਾਈਫਬੁਆਏ ਸਾਬਣ"]},
    "boroplus_40": {"hi": ["बोरोप्लस क्रीम"], "pa": ["ਬੋਰੋਪਲੱਸ ਕਰੀਮ"]},
    "parachute_100": {"hi": ["पैराशूट नारियल तेल"], "pa": ["ਪੈਰਾਸ਼ੂਟ ਨਾਰੀਅਲ ਤੇਲ"]},
    "vim_bar_10": {"hi": ["विम बार"], "pa": ["ਵਿਮ ਬਾਰ"]},
    "rin_bar_10": {"hi": ["रिन साबुन"], "pa": ["ਰਿਨ ਸਾਬਣ"]},
    "harpic_500": {"hi": ["हार्पिक"], "pa": ["ਹਾਰਪਿਕ"]},
    "good_knight_refill": {"hi": ["गुड नाइट रिफिल"], "pa": ["ਗੁੱਡ ਨਾਈਟ ਰੀਫਿਲ"]},
}
