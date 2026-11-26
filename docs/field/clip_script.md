# Clip script: 30 counter orders for the speech eval

These are the 30 orders the three of us record for the real-speech eval (PRD §4, T2; prompt 17).
Every result from these clips is labelled **"team-recorded, not real shop counters"**.
How to record them: [`recording_protocol.md`](recording_protocol.md). Ground truth for the eval: [`clips_truth.csv`](clips_truth.csv).

## Who reads what

| Speaker | Clips | Noisy | Quiet |
|---|---|---|---|
| Parv (P) | c01 to c10 | odd ids | even ids |
| Daivik (D) | c11 to c20 | odd ids | even ids |
| Amogh (A) | c21 to c30 | odd ids | even ids |

Mix: 12 Hindi, 8 Punjabi, 10 Hindi-English. Each speaker has all three, in both conditions.

## How to read a line
- Read the **Say** line the way you would order at a counter. If the script is hard, read the **Reading** line under it; it says the same thing.
- Speak at normal speed. A small pause, an "umm" or a "haan" is fine; keep it in.
- Don't add or drop items, and don't change quantities. If you slip, stop and record the clip again.
- Never read the **Truth** line aloud. It is the answer the eval checks against.
- Corrections (c04, c16) are on purpose: say the first quantity, then correct it.

## What the lines cover
- Items, prices and spoken names come only from `backend/app/seed/catalogue.py` (the aliases owners use: "double roti", "tata namak", "maggi chaar wala", "parle chhota", "surf bada").
- Four clips name an item with no pack size ("maggi", "surf", "good day", "parle"). The amount paid is the only thing that tells the packs apart, which is what the checksum is for. Each of these totals fits only one pack.
- Totals are the catalogue retail prices times quantity, checked by script against `backend/app/seed/catalogue.py`.
- Left out on purpose: "char maggi" (4 × ₹14 = ₹56, the same as the 4-pack price), because then not even the amount could settle the truth.

## The orders


### c01 · Parv (P) · noisy · Hindi

- **Say:** भैया, दो मैगी दे दो... और एक डबल रोटी।
- **Reading:** Bhaiya, do maggi de do... aur ek double roti.
- **Truth:** Maggi 70 g × 2 = ₹28; Bread 400 g × 1 = ₹40. **Total ₹68**
- **CSV:** `maggi_14:2;bread_400:1`
- **Note:** "maggi" with no pack: the amount resolves it (₹68 only fits the 70 g).

### c02 · Parv (P) · quiet · Hindi

- **Say:** एक सर्फ़ बड़ा देना, और दो पारले छोटा।
- **Reading:** Ek surf bada dena, aur do parle chhota.
- **Truth:** Surf Excel ₹20 pack × 1 = ₹20; Parle-G small × 2 = ₹20. **Total ₹40**
- **CSV:** `surf_20:1;parle_g_10:2`

### c03 · Parv (P) · noisy · Hindi

- **Say:** अंकल, एक टाटा नमक और एक कोलगेट पेस्ट।
- **Reading:** Uncle, ek tata namak aur ek colgate paste.
- **Truth:** Tata Salt 1 kg × 1 = ₹28; Colgate 100 g × 1 = ₹55. **Total ₹83**
- **CSV:** `tata_salt_1kg:1;colgate_100:1`

### c04 · Parv (P) · quiet · Hindi

- **Say:** एक गुड डे छोटा... नहीं, दो। दो गुड डे छोटा। और एक कुरकुरे भी।
- **Reading:** Ek good day chhota... nahi, do. Do good day chhota. Aur ek kurkure bhi.
- **Truth:** Good Day ₹10 pack × 2 = ₹20; Kurkure ₹10 × 1 = ₹10. **Total ₹30**
- **CSV:** `goodday_10:2;kurkure_10:1`
- **Note:** Correction: one becomes two. Truth is the final order, 2 Good Day.

### c05 · Parv (P) · noisy · Punjabi

- **Say:** ਵੀਰਜੀ, ਤਿੰਨ ਲੇਅਜ਼ ਦੇ ਦਿਓ ਤੇ ਦੋ ਡੇਅਰੀ ਮਿਲਕ।
- **Reading:** Veerji, tin lays de dyo te do dairy milk.
- **Truth:** Lay's ₹10 × 3 = ₹30; Dairy Milk ₹10 × 2 = ₹20. **Total ₹50**
- **CSV:** `lays_10:3;dairymilk_10:2`

### c06 · Parv (P) · quiet · Punjabi

- **Say:** ਦੋ ਡੈਟੋਲ ਸਾਬਣ ਤੇ ਇੱਕ ਟਾਟਾ ਨਮਕ ਦੇਣਾ ਜੀ।
- **Reading:** Do dettol sabun te ik tata namak dena ji.
- **Truth:** Dettol soap 75 g × 2 = ₹90; Tata Salt 1 kg × 1 = ₹28. **Total ₹118**
- **CSV:** `dettol_75:2;tata_salt_1kg:1`

### c07 · Parv (P) · noisy · Punjabi

- **Say:** ਇੱਕ ਮੈਗੀ ਚਾਰ ਵਾਲਾ ਤੇ ਇੱਕ ਕਿਸਾਨ ਜੈਮ ਦੇ ਦਿਓ ਜੀ।
- **Reading:** Ik maggi chaar wala te ik kissan jam de dyo ji.
- **Truth:** Maggi 4-pack × 1 = ₹56; Kissan jam 200 g × 1 = ₹95. **Total ₹151**
- **CSV:** `maggi_56:1;kissan_jam_200:1`

### c08 · Parv (P) · quiet · Hindi-English mix

- **Say:** Bhaiya, one Horlicks 500 gram and ek parle family pack, jaldi please.
- **Truth:** Horlicks 500 g × 1 = ₹250; Parle-G family pack × 1 = ₹50. **Total ₹300**
- **CSV:** `horlicks_500:1;parle_g_50:1`

### c09 · Parv (P) · noisy · Hindi-English mix

- **Say:** Five surf sachet de do, that's it.
- **Truth:** Surf Excel ₹10 sachet × 5 = ₹50. **Total ₹50**
- **CSV:** `surf_10:5`

### c10 · Parv (P) · quiet · Hindi-English mix

- **Say:** Ek Bournvita, ek bread, and two Dairy Milk. Kitne hue?
- **Truth:** Bournvita 500 g × 1 = ₹245; Bread 400 g × 1 = ₹40; Dairy Milk ₹10 × 2 = ₹20. **Total ₹305**
- **CSV:** `bournvita_500:1;bread_400:1;dairymilk_10:2`

### c11 · Daivik (D) · noisy · Hindi

- **Say:** दो डबल रोटी और एक किसान जैम देना।
- **Reading:** Do double roti aur ek kissan jam dena.
- **Truth:** Bread 400 g × 2 = ₹80; Kissan jam 200 g × 1 = ₹95. **Total ₹175**
- **CSV:** `bread_400:2;kissan_jam_200:1`

### c12 · Daivik (D) · quiet · Hindi

- **Say:** हाँ... एक मैगी बड़ा वाला, और दो कुरकुरे।
- **Reading:** Haan... ek maggi bada wala, aur do kurkure.
- **Truth:** Maggi 4-pack × 1 = ₹56; Kurkure ₹10 × 2 = ₹20. **Total ₹76**
- **CSV:** `maggi_56:1;kurkure_10:2`

### c13 · Daivik (D) · noisy · Hindi

- **Say:** भाई साहब, एक कोलगेट और तीन डेटॉल साबुन।
- **Reading:** Bhai sahab, ek colgate aur teen dettol sabun.
- **Truth:** Colgate 100 g × 1 = ₹55; Dettol soap 75 g × 3 = ₹135. **Total ₹190**
- **CSV:** `colgate_100:1;dettol_75:3`

### c14 · Daivik (D) · quiet · Hindi

- **Say:** चार पारले छोटा, एक गुड डे बड़ा, दो चिप्स और एक नमक।
- **Reading:** Char parle chhota, ek good day bada, do chips aur ek namak.
- **Truth:** Parle-G small × 4 = ₹40; Good Day ₹20 pack × 1 = ₹20; Lay's ₹10 × 2 = ₹20; Tata Salt 1 kg × 1 = ₹28. **Total ₹108**
- **CSV:** `parle_g_10:4;goodday_20:1;lays_10:2;tata_salt_1kg:1`
- **Note:** "chips" means Lay's in this catalogue.

### c15 · Daivik (D) · noisy · Punjabi

- **Say:** ਦੋ ਸਰਫ਼ ਦੇ ਦਿਓ ਤੇ ਇੱਕ ਡੈਟੋਲ।
- **Reading:** Do surf de dyo te ik dettol.
- **Truth:** Surf Excel ₹10 sachet × 2 = ₹20; Dettol soap 75 g × 1 = ₹45. **Total ₹65**
- **CSV:** `surf_10:2;dettol_75:1`
- **Note:** "surf" with no pack: the amount resolves it (₹65 only fits the ₹10 sachet).

### c16 · Daivik (D) · quiet · Punjabi

- **Say:** ਤਿੰਨ ਮੈਗੀ... ਨਹੀਂ ਨਹੀਂ, ਦੋ ਮੈਗੀ ਛੋਟਾ। ਤੇ ਇੱਕ ਲੇਅਜ਼।
- **Reading:** Tin maggi... nahi nahi, do maggi chhota. Te ik lays.
- **Truth:** Maggi 70 g × 2 = ₹28; Lay's ₹10 × 1 = ₹10. **Total ₹38**
- **CSV:** `maggi_14:2;lays_10:1`
- **Note:** Correction: three becomes two. Truth is the final order, 2 Maggi.

### c17 · Daivik (D) · noisy · Punjabi

- **Say:** ਇੱਕ ਬੋਰਨਵੀਟਾ ਤੇ ਇੱਕ ਪਾਰਲੇ ਫੈਮਿਲੀ ਪੈਕ, ਵੀਰਜੀ।
- **Reading:** Ik bournvita te ik parle family pack, veerji.
- **Truth:** Bournvita 500 g × 1 = ₹245; Parle-G family pack × 1 = ₹50. **Total ₹295**
- **CSV:** `bournvita_500:1;parle_g_50:1`

### c18 · Daivik (D) · quiet · Hindi-English mix

- **Say:** Ek Horlicks dena and one colgate paste. Card nahi, UPI karunga.
- **Truth:** Horlicks 500 g × 1 = ₹250; Colgate 100 g × 1 = ₹55. **Total ₹305**
- **CSV:** `horlicks_500:1;colgate_100:1`

### c19 · Daivik (D) · noisy · Hindi-English mix

- **Say:** Teen good day, teen kurkure, quickly bhaiya.
- **Truth:** Good Day ₹10 pack × 3 = ₹30; Kurkure ₹10 × 3 = ₹30. **Total ₹60**
- **CSV:** `goodday_10:3;kurkure_10:3`
- **Note:** "good day" with no pack: the amount resolves it (₹60 only fits the ₹10 pack).

### c20 · Daivik (D) · quiet · Hindi-English mix

- **Say:** Do tata salt, two surf packet, aur ek maggi chhota.
- **Truth:** Tata Salt 1 kg × 2 = ₹56; Surf Excel ₹20 pack × 2 = ₹40; Maggi 70 g × 1 = ₹14. **Total ₹110**
- **CSV:** `tata_salt_1kg:2;surf_20:2;maggi_14:1`

### c21 · Amogh (A) · noisy · Hindi

- **Say:** एक बॉर्नविटा और एक डबल रोटी देना।
- **Reading:** Ek bornvita aur ek double roti dena.
- **Truth:** Bournvita 500 g × 1 = ₹245; Bread 400 g × 1 = ₹40. **Total ₹285**
- **CSV:** `bournvita_500:1;bread_400:1`

### c22 · Amogh (A) · quiet · Hindi

- **Say:** पाँच डेयरी मिल्क दे दो, बच्चों के लिए।
- **Reading:** Paanch dairy milk de do, bachchon ke liye.
- **Truth:** Dairy Milk ₹10 × 5 = ₹50. **Total ₹50**
- **CSV:** `dairymilk_10:5`

### c23 · Amogh (A) · noisy · Hindi

- **Say:** एक पारले और एक मैगी चार वाला।
- **Reading:** Ek parle aur ek maggi chaar wala.
- **Truth:** Parle-G family pack × 1 = ₹50; Maggi 4-pack × 1 = ₹56. **Total ₹106**
- **CSV:** `parle_g_50:1;maggi_56:1`
- **Note:** "parle" with no pack: the amount resolves it (₹106 only fits the family pack).

### c24 · Amogh (A) · quiet · Hindi

- **Say:** एक जैम, एक डबल रोटी, और एक टाटा नमक।
- **Reading:** Ek jam, ek double roti, aur ek tata namak.
- **Truth:** Kissan jam 200 g × 1 = ₹95; Bread 400 g × 1 = ₹40; Tata Salt 1 kg × 1 = ₹28. **Total ₹163**
- **CSV:** `kissan_jam_200:1;bread_400:1;tata_salt_1kg:1`

### c25 · Amogh (A) · noisy · Punjabi

- **Say:** ਇੱਕ ਹੌਰਲਿਕਸ ਤੇ ਇੱਕ ਚਾਕਲੇਟ ਦੇ ਦਿਓ।
- **Reading:** Ik horlicks te ik chocolate de dyo.
- **Truth:** Horlicks 500 g × 1 = ₹250; Dairy Milk ₹10 × 1 = ₹10. **Total ₹260**
- **CSV:** `horlicks_500:1;dairymilk_10:1`
- **Note:** "chocolate" means Dairy Milk ₹10 in this catalogue.

### c26 · Amogh (A) · quiet · Punjabi

- **Say:** ਦੋ ਕੁਰਕੁਰੇ, ਦੋ ਲੇਅਜ਼ ਤੇ ਇੱਕ ਪਾਰਲੇ ਛੋਟਾ।
- **Reading:** Do kurkure, do lays te ik parle chhota.
- **Truth:** Kurkure ₹10 × 2 = ₹20; Lay's ₹10 × 2 = ₹20; Parle-G small × 1 = ₹10. **Total ₹50**
- **CSV:** `kurkure_10:2;lays_10:2;parle_g_10:1`

### c27 · Amogh (A) · noisy · Hindi-English mix

- **Say:** Two colgate and do dettol soap, please.
- **Truth:** Colgate 100 g × 2 = ₹110; Dettol soap 75 g × 2 = ₹90. **Total ₹200**
- **CSV:** `colgate_100:2;dettol_75:2`

### c28 · Amogh (A) · quiet · Hindi-English mix

- **Say:** Teen surf bada and one tata salt.
- **Truth:** Surf Excel ₹20 pack × 3 = ₹60; Tata Salt 1 kg × 1 = ₹28. **Total ₹88**
- **CSV:** `surf_20:3;tata_salt_1kg:1`

### c29 · Amogh (A) · noisy · Hindi-English mix

- **Say:** Teen maggi chhota and ek good day bada, jaldi.
- **Truth:** Maggi 70 g × 3 = ₹42; Good Day ₹20 pack × 1 = ₹20. **Total ₹62**
- **CSV:** `maggi_14:3;goodday_20:1`

### c30 · Amogh (A) · quiet · Hindi-English mix

- **Say:** Ek Horlicks, ek Bournvita, one kissan jam and ek colgate. Total kitna?
- **Truth:** Horlicks 500 g × 1 = ₹250; Bournvita 500 g × 1 = ₹245; Kissan jam 200 g × 1 = ₹95; Colgate 100 g × 1 = ₹55. **Total ₹645**
- **CSV:** `horlicks_500:1;bournvita_500:1;kissan_jam_200:1;colgate_100:1`
