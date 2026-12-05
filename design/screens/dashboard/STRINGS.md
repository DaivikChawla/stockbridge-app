# Distributor dashboard strings

> **Out of date (5 Dec 2026).** These strings were written for the p08 to p10 mock-ups, Hindi-first with Punjabi. Punjabi was removed (ADR-020) and the product is English-first. The live strings are the app resources (`values/`, `values-hi/`) and `web/messages/en.json`; those win.

Generated from `src/strings.js` by `node design/screens/dashboard/src/strings-md.mjs`. Do not edit by hand.

**Hindi and Punjabi need native review** before they ship. Every key has all three languages (`src/check.mjs` enforces it). Keys become `web/messages/{en,hi,pa}.json` entries as `<screen>.<key>` in prompt 19.

## Shared

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `common.distributor` | Gupta Distributors | गुप्ता डिस्ट्रीब्यूटर्स | ਗੁਪਤਾ ਡਿਸਟ੍ਰੀਬਿਊਟਰਜ਼ |
| `common.route` | Route 4, Patiala | रूट 4, पटियाला | ਰੂਟ 4, ਪਟਿਆਲਾ |
| `common.today` | Tuesday, 1 Dec | मंगलवार, 1 दिसंबर | ਮੰਗਲਵਾਰ, 1 ਦਸੰਬਰ |
| `common.synthetic` | Synthetic | सिंथेटिक | ਸਿੰਥੈਟਿਕ |
| `common.synthetic_data` | Synthetic data | सिंथेटिक डेटा | ਸਿੰਥੈਟਿਕ ਡੇਟਾ |
| `common.indicative` | Indicative | अनुमानित | ਅਨੁਮਾਨਿਤ |
| `common.simulated` | Simulated | सिम्युलेटेड | ਸਿਮੂਲੇਟਿਡ |
| `common.measured` | Measured | मापा गया | ਮਾਪਿਆ ਗਿਆ |
| `common.draft` | Draft for the accountant | अकाउंटेंट के लिए ड्राफ़्ट | ਅਕਾਊਂਟੈਂਟ ਲਈ ਡਰਾਫ਼ਟ |
| `common.run_agent` | Run agent | एजेंट चलाएँ | ਏਜੰਟ ਚਲਾਓ |
| `common.days_left` | {n} days left | {n} दिन बाकी | {n} ਦਿਨ ਬਾਕੀ |
| `common.per_day` | sells {n} a day | रोज़ {n} बिकता | ਰੋਜ਼ {n} ਵਿਕਦਾ |
| `common.approved` | Approved | मंज़ूर | ਮਨਜ਼ੂਰ |
| `common.only_n` | Only {n} | सिर्फ़ {n} | ਸਿਰਫ਼ {n} |
| `common.declined` | Declined | मना किया | ਮਨ੍ਹਾ ਕੀਤਾ |
| `common.waiting` | Waiting | इंतज़ार | ਉਡੀਕ |
| `common.not_asked` | Already agreed, not asked again | पहले ही राज़ी, दोबारा नहीं पूछा | ਪਹਿਲਾਂ ਹੀ ਰਾਜ਼ੀ, ਦੁਬਾਰਾ ਨਹੀਂ ਪੁੱਛਿਆ |
| `common.not_asked_short` | Not asked again | दोबारा नहीं पूछा | ਦੁਬਾਰਾ ਨਹੀਂ ਪੁੱਛਿਆ |
| `common.live` | Live | लाइव | ਲਾਈਵ |
| `common.menu` | Menu | मेन्यू | ਮੀਨੂ |
| `common.search` | Search shops, items, lots | दुकान, सामान, लॉट खोजें | ਦੁਕਾਨ, ਸਮਾਨ, ਲਾਟ ਖੋਜੋ |

## Navigation

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `nav.overview` | Overview | सारांश | ਸਾਰ |
| `nav.twin` | Route twin | रूट ट्विन | ਰੂਟ ਟਵਿਨ |
| `nav.lots` | At-risk lots | जोखिम वाले लॉट | ਜੋਖਮ ਵਾਲੇ ਲਾਟ |
| `nav.agent` | Agent run | एजेंट रन | ਏਜੰਟ ਰਨ |
| `nav.approvals` | Approvals | मंज़ूरियाँ | ਮਨਜ਼ੂਰੀਆਂ |
| `nav.documents` | Documents | दस्तावेज़ | ਦਸਤਾਵੇਜ਼ |
| `nav.delivery` | Delivery | डिलीवरी | ਡਿਲੀਵਰੀ |
| `nav.whatif` | What-if | अगर ऐसा हो | ਜੇ ਇੰਝ ਹੋਵੇ |
| `nav.impact` | Impact and evals | असर और जाँच | ਅਸਰ ਅਤੇ ਜਾਂਚ |
| `nav.settings` | Settings | सेटिंग्स | ਸੈਟਿੰਗਾਂ |

## Shops on Route 4

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `shop.sharma` | Sharma General Store | शर्मा जनरल स्टोर | ਸ਼ਰਮਾ ਜਨਰਲ ਸਟੋਰ |
| `shop.bansal` | Bansal Kirana | बंसल किराना | ਬਾਂਸਲ ਕਿਰਾਨਾ |
| `shop.school` | School Road Store | स्कूल रोड स्टोर | ਸਕੂਲ ਰੋਡ ਸਟੋਰ |
| `shop.gill` | Gill Stores | गिल स्टोर्स | ਗਿੱਲ ਸਟੋਰਜ਼ |
| `shop.arora` | Arora Kirana | अरोड़ा किराना | ਅਰੋੜਾ ਕਿਰਾਨਾ |
| `shop.verma` | Verma Mart | वर्मा मार्ट | ਵਰਮਾ ਮਾਰਟ |
| `shop.sethi` | Sethi General Store | सेठी जनरल स्टोर | ਸੇਠੀ ਜਨਰਲ ਸਟੋਰ |
| `shop.kaur` | Kaur Provision Store | कौर प्रोविज़न स्टोर | ਕੌਰ ਪ੍ਰੋਵੀਜ਼ਨ ਸਟੋਰ |
| `shop.sharma_area` | Near Sheranwala Gate | शेरांवाला गेट के पास | ਸ਼ੇਰਾਂਵਾਲਾ ਗੇਟ ਦੇ ਕੋਲ |
| `shop.bansal_area` | Adalat Bazaar | अदालत बाज़ार | ਅਦਾਲਤ ਬਾਜ਼ਾਰ |
| `shop.school_area` | School Road, Urban Estate | स्कूल रोड, अर्बन एस्टेट | ਸਕੂਲ ਰੋਡ, ਅਰਬਨ ਅਸਟੇਟ |
| `shop.gill_area` | Bhupindra Road | भूपिंदरा रोड | ਭੂਪਿੰਦਰਾ ਰੋਡ |
| `shop.arora_area` | Leela Bhawan | लीला भवन | ਲੀਲਾ ਭਵਨ |
| `shop.verma_area` | Tripuri Market | त्रिपुरी मार्केट | ਤ੍ਰਿਪੁਰੀ ਮਾਰਕੀਟ |
| `shop.sethi_area` | Model Town | मॉडल टाउन | ਮਾਡਲ ਟਾਊਨ |
| `shop.kaur_area` | Lahori Gate | लाहौरी गेट | ਲਾਹੌਰੀ ਗੇਟ |

## Items

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `item.horlicks` | Horlicks 500 g | हॉर्लिक्स 500 ग्राम | ਹੌਰਲਿਕਸ 500 ਗ੍ਰਾਮ |
| `item.goodday` | Good Day ₹20 pack | गुड डे ₹20 पैक | ਗੁੱਡ ਡੇ ₹20 ਪੈਕ |
| `item.bread` | Bread 400 g | ब्रेड 400 ग्राम | ਬ੍ਰੈੱਡ 400 ਗ੍ਰਾਮ |
| `item.bournvita` | Bournvita 500 g | बॉर्नविटा 500 ग्राम | ਬੌਰਨਵੀਟਾ 500 ਗ੍ਰਾਮ |
| `item.dettol` | Dettol soap 75 g | डेटॉल साबुन 75 ग्राम | ਡੇਟੋਲ ਸਾਬਣ 75 ਗ੍ਰਾਮ |
| `item.parleg` | Parle-G small | पारले-जी छोटा | ਪਾਰਲੇ-ਜੀ ਛੋਟਾ |
| `item.lays` | Lay's ₹10 | लेज़ ₹10 | ਲੇਜ਼ ₹10 |
| `item.maggi` | Maggi 70 g | मैगी 70 ग्राम | ਮੈਗੀ 70 ਗ੍ਰਾਮ |

## Risk words

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `risk.refused` | Refused, brand claim | मना, ब्रांड क्लेम | ਮਨ੍ਹਾ, ਬ੍ਰਾਂਡ ਕਲੇਮ |
| `risk.at_risk` | Won't sell in time | समय पर नहीं बिकेगा | ਸਮੇਂ ਸਿਰ ਨਹੀਂ ਵਿਕੇਗਾ |
| `risk.stockout` | Running out | खत्म होने वाला | ਖ਼ਤਮ ਹੋਣ ਵਾਲਾ |
| `risk.ok` | On track | ठीक है | ਠੀਕ ਹੈ |
| `risk.legend` | A shop's colour shows its worst lot | दुकान का रंग उसका सबसे बुरा लॉट दिखाता है | ਦੁਕਾਨ ਦਾ ਰੰਗ ਉਸਦਾ ਸਭ ਤੋਂ ਮਾੜਾ ਲਾਟ ਦਿਖਾਉਂਦਾ ਹੈ |

## Refusal card

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `refusal.title` | Refused: 2 days left, would expire on the next shelf. Brand claim drafted. | मना किया: 2 दिन बाकी, अगली दुकान पर भी एक्सपायर हो जाता। ब्रांड क्लेम ड्राफ़्ट किया। | ਮਨ੍ਹਾ ਕੀਤਾ: 2 ਦਿਨ ਬਾਕੀ, ਅਗਲੀ ਦੁਕਾਨ 'ਤੇ ਵੀ ਐਕਸਪਾਇਰ ਹੋ ਜਾਂਦਾ। ਬ੍ਰਾਂਡ ਕਲੇਮ ਡਰਾਫ਼ਟ ਕੀਤਾ। |
| `refusal.detail` | Bread 400 g, lot 0712 at Sharma General Store · 8 units won't sell before 2 Dec · claim ₹272 | ब्रेड 400 ग्राम, लॉट 0712, शर्मा जनरल स्टोर · 8 पीस 2 दिसंबर से पहले नहीं बिकेंगे · क्लेम ₹272 | ਬ੍ਰੈੱਡ 400 ਗ੍ਰਾਮ, ਲਾਟ 0712, ਸ਼ਰਮਾ ਜਨਰਲ ਸਟੋਰ · 8 ਪੀਸ 2 ਦਸੰਬਰ ਤੋਂ ਪਹਿਲਾਂ ਨਹੀਂ ਵਿਕਣਗੇ · ਕਲੇਮ ₹272 |
| `refusal.why` | Moving it only moves the loss: no shop on the route can sell 8 loaves and still have 7 days to sell them. | इसे भेजने से सिर्फ़ नुकसान आगे जाता: रूट की कोई दुकान 8 ब्रेड 7 दिन रहते नहीं बेच सकती। | ਇਸਨੂੰ ਭੇਜਣ ਨਾਲ ਸਿਰਫ਼ ਨੁਕਸਾਨ ਅੱਗੇ ਜਾਂਦਾ: ਰੂਟ ਦੀ ਕੋਈ ਦੁਕਾਨ 8 ਬ੍ਰੈੱਡ 7 ਦਿਨ ਰਹਿੰਦੇ ਨਹੀਂ ਵੇਚ ਸਕਦੀ। |
| `refusal.open_claim` | Open brand claim | ब्रांड क्लेम खोलें | ਬ੍ਰਾਂਡ ਕਲੇਮ ਖੋਲ੍ਹੋ |

## 01 Overview

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `overview.title` | Overview | सारांश | ਸਾਰ |
| `overview.k_risk` | Stock at risk | जोखिम में स्टॉक | ਜੋਖਮ ਵਿੱਚ ਸਟਾਕ |
| `overview.k_risk_foot` | 5 lots won't sell before expiry | 5 लॉट एक्सपायरी से पहले नहीं बिकेंगे | 5 ਲਾਟ ਐਕਸਪਾਇਰੀ ਤੋਂ ਪਹਿਲਾਂ ਨਹੀਂ ਵਿਕਣਗੇ |
| `overview.k_moved` | Moving this week | इस हफ़्ते जा रहा | ਇਸ ਹਫ਼ਤੇ ਜਾ ਰਿਹਾ |
| `overview.units_word` | units | पीस | ਪੀਸ |
| `overview.k_moved_foot` | 5 moves on today's van, both owners said yes | आज की गाड़ी पर 5 मूव, दोनों मालिकों की हाँ | ਅੱਜ ਦੀ ਗੱਡੀ 'ਤੇ 5 ਮੂਵ, ਦੋਵੇਂ ਮਾਲਕਾਂ ਦੀ ਹਾਂ |
| `overview.k_avoided` | Expiry avoided | एक्सपायरी से बचा | ਐਕਸਪਾਇਰੀ ਤੋਂ ਬਚਿਆ |
| `overview.k_avoided_foot` | At our price; ₹4,050 if Kaur says yes | हमारे दाम पर; कौर हाँ कहें तो ₹4,050 | ਸਾਡੀ ਕੀਮਤ 'ਤੇ; ਕੌਰ ਹਾਂ ਕਹੇ ਤਾਂ ₹4,050 |
| `overview.k_pending` | Waiting for owners | मालिकों का इंतज़ार | ਮਾਲਕਾਂ ਦੀ ਉਡੀਕ |
| `overview.k_pending_foot` | Kaur Provision Store, asked Mon 10:26 | कौर प्रोविज़न स्टोर, सोम 10:26 को पूछा | ਕੌਰ ਪ੍ਰੋਵੀਜ਼ਨ ਸਟੋਰ, ਸੋਮ 10:26 ਨੂੰ ਪੁੱਛਿਆ |
| `overview.k_stockout` | Stock-outs flagged | खत्म होने की चेतावनी | ਖ਼ਤਮ ਹੋਣ ਦੀ ਚੇਤਾਵਨੀ |
| `overview.k_stockout_foot` | Bansal: Good Day, Bread | बंसल: गुड डे, ब्रेड | ਬਾਂਸਲ: ਗੁੱਡ ਡੇ, ਬ੍ਰੈੱਡ |
| `overview.k_note` | All numbers on this page come from the synthetic seed route. | इस पेज के सारे नंबर सिंथेटिक सीड रूट से हैं। | ਇਸ ਪੰਨੇ ਦੇ ਸਾਰੇ ਨੰਬਰ ਸਿੰਥੈਟਿਕ ਸੀਡ ਰੂਟ ਤੋਂ ਹਨ। |
| `overview.map_title` | The route today | आज का रूट | ਅੱਜ ਦਾ ਰੂਟ |
| `overview.map_sub` | Godown at Sanauri Adda · drawn, not to scale · dashed line is Thursday | गोदाम सनौरी अड्डा · स्केच, नाप से नहीं · डैश लाइन गुरुवार | ਗੋਦਾਮ ਸਨੌਰੀ ਅੱਡਾ · ਸਕੈੱਚ, ਨਾਪ ਨਾਲ ਨਹੀਂ · ਡੈਸ਼ ਲਾਈਨ ਵੀਰਵਾਰ |
| `overview.trace_title` | What the agent did | एजेंट ने क्या किया | ਏਜੰਟ ਨੇ ਕੀ ਕੀਤਾ |
| `overview.needs_title` | Needs you | आपके लिए | ਤੁਹਾਡੇ ਲਈ |
| `overview.need_kaur` | Kaur Provision Store has not answered: 4 Bournvita 500 g from Gill Stores for Thursday | कौर प्रोविज़न स्टोर ने जवाब नहीं दिया: गुरुवार के लिए गिल स्टोर्स से 4 बॉर्नविटा 500 ग्राम | ਕੌਰ ਪ੍ਰੋਵੀਜ਼ਨ ਸਟੋਰ ਨੇ ਜਵਾਬ ਨਹੀਂ ਦਿੱਤਾ: ਵੀਰਵਾਰ ਲਈ ਗਿੱਲ ਸਟੋਰਜ਼ ਤੋਂ 4 ਬੌਰਨਵੀਟਾ 500 ਗ੍ਰਾਮ |
| `overview.need_gill` | 3 Bournvita at Gill Stores have no taker this week | गिल स्टोर्स के 3 बॉर्नविटा इस हफ़्ते कोई नहीं ले रहा | ਗਿੱਲ ਸਟੋਰਜ਼ ਦੇ 3 ਬੌਰਨਵੀਟਾ ਇਸ ਹਫ਼ਤੇ ਕੋਈ ਨਹੀਂ ਲੈ ਰਿਹਾ |
| `overview.need_bansal` | Bansal Kirana will run out of Good Day ₹20 in 2 days | बंसल किराना में 2 दिन में गुड डे ₹20 खत्म | ਬਾਂਸਲ ਕਿਰਾਨਾ ਵਿੱਚ 2 ਦਿਨਾਂ ਵਿੱਚ ਗੁੱਡ ਡੇ ₹20 ਖ਼ਤਮ |
| `overview.remind` | Remind | याद दिलाएँ | ਯਾਦ ਕਰਾਓ |
| `overview.flag_next` | Next week | अगले हफ़्ते | ਅਗਲੇ ਹਫ਼ਤੇ |
| `overview.add_order` | Add to order | ऑर्डर में जोड़ें | ਆਰਡਰ ਵਿੱਚ ਜੋੜੋ |
| `overview.last_run` | Last run Mon 10:02 · route changed today 9:12 | पिछला रन सोम 10:02 · रूट आज 9:12 पर बदला | ਪਿਛਲਾ ਰਨ ਸੋਮ 10:02 · ਰੂਟ ਅੱਜ 9:12 ਵਜੇ ਬਦਲਿਆ |

## Agent trace steps

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `trace.detect` | Detect | पहचान | ਪਛਾਣ |
| `trace.refuse` | Refuse | मना | ਮਨ੍ਹਾ |
| `trace.plan` | Plan | योजना | ਯੋਜਨਾ |
| `trace.ask` | Ask | पूछा | ਪੁੱਛਿਆ |
| `trace.answer` | Answer | जवाब | ਜਵਾਬ |
| `trace.remember` | Remember | याद रखा | ਯਾਦ ਰੱਖਿਆ |
| `trace.replan` | Re-plan | दोबारा योजना | ਮੁੜ ਯੋਜਨਾ |
| `trace.commit` | Commit | पक्का | ਪੱਕਾ |
| `trace.route` | Route | रूट | ਰੂਟ |
| `trace.s_detect` | Found 5 lots on Route 4 that won't sell before expiry, worth ₹5,018. | रूट 4 पर 5 लॉट मिले जो एक्सपायरी से पहले नहीं बिकेंगे, कीमत ₹5,018। | ਰੂਟ 4 'ਤੇ 5 ਲਾਟ ਮਿਲੇ ਜੋ ਐਕਸਪਾਇਰੀ ਤੋਂ ਪਹਿਲਾਂ ਨਹੀਂ ਵਿਕਣਗੇ, ਕੀਮਤ ₹5,018। |
| `trace.s_refuse` | Refused to move Bread 400 g at Sharma: 2 days left, it would expire on the next shelf. Drafted a brand claim for ₹272. | शर्मा की ब्रेड 400 ग्राम भेजने से मना किया: 2 दिन बाकी, अगली दुकान पर भी एक्सपायर होती। ₹272 का ब्रांड क्लेम ड्राफ़्ट किया। | ਸ਼ਰਮਾ ਦੀ ਬ੍ਰੈੱਡ 400 ਗ੍ਰਾਮ ਭੇਜਣ ਤੋਂ ਮਨ੍ਹਾ ਕੀਤਾ: 2 ਦਿਨ ਬਾਕੀ, ਅਗਲੀ ਦੁਕਾਨ 'ਤੇ ਵੀ ਐਕਸਪਾਇਰ ਹੁੰਦੀ। ₹272 ਦਾ ਬ੍ਰਾਂਡ ਕਲੇਮ ਡਰਾਫ਼ਟ ਕੀਤਾ। |
| `trace.s_plan` | Planned 7 moves for 4 lots within each shop's weekly budget and selling speed. | हर दुकान के हफ़्ते के बजट और बिक्री की रफ़्तार में 4 लॉट के 7 मूव बनाए। | ਹਰ ਦੁਕਾਨ ਦੇ ਹਫ਼ਤੇ ਦੇ ਬਜਟ ਅਤੇ ਵਿਕਰੀ ਦੀ ਰਫ਼ਤਾਰ ਵਿੱਚ 4 ਲਾਟ ਦੇ 7 ਮੂਵ ਬਣਾਏ। |
| `trace.s_ask` | Asked 7 owners on their phones. Each receiver sees only its own selling rate. | 7 मालिकों से उनके फ़ोन पर पूछा। हर दुकान सिर्फ़ अपनी बिक्री देखती है। | 7 ਮਾਲਕਾਂ ਨੂੰ ਉਹਨਾਂ ਦੇ ਫ਼ੋਨ 'ਤੇ ਪੁੱਛਿਆ। ਹਰ ਦੁਕਾਨ ਸਿਰਫ਼ ਆਪਣੀ ਵਿਕਰੀ ਵੇਖਦੀ ਹੈ। |
| `trace.s_sharma` | Sharma General Store agreed to give 9 Horlicks 500 g and sell 13 Good Day at ₹10. Credit note ₹2,160. | शर्मा जनरल स्टोर 9 हॉर्लिक्स 500 ग्राम देने और 13 गुड डे ₹10 में बेचने को राज़ी। क्रेडिट नोट ₹2,160। | ਸ਼ਰਮਾ ਜਨਰਲ ਸਟੋਰ 9 ਹੌਰਲਿਕਸ 500 ਗ੍ਰਾਮ ਦੇਣ ਅਤੇ 13 ਗੁੱਡ ਡੇ ₹10 ਵਿੱਚ ਵੇਚਣ ਲਈ ਰਾਜ਼ੀ। ਕ੍ਰੈਡਿਟ ਨੋਟ ₹2,160। |
| `trace.s_others` | Gill Stores, Verma Mart and Sethi General Store said yes. | गिल स्टोर्स, वर्मा मार्ट और सेठी जनरल स्टोर ने हाँ कहा। | ਗਿੱਲ ਸਟੋਰਜ਼, ਵਰਮਾ ਮਾਰਟ ਅਤੇ ਸੇਠੀ ਜਨਰਲ ਸਟੋਰ ਨੇ ਹਾਂ ਕਿਹਾ। |
| `trace.s_bansal` | Bansal Kirana will take only 3 of 7 Horlicks, and all 8 Good Day. | बंसल किराना 7 में से सिर्फ़ 3 हॉर्लिक्स लेगा, और सारे 8 गुड डे। | ਬਾਂਸਲ ਕਿਰਾਨਾ 7 ਵਿੱਚੋਂ ਸਿਰਫ਼ 3 ਹੌਰਲਿਕਸ ਲਵੇਗਾ, ਅਤੇ ਸਾਰੇ 8 ਗੁੱਡ ਡੇ। |
| `trace.s_arora` | Arora Kirana declined 7 Bournvita 500 g and took 5 Good Day. | अरोड़ा किराना ने 7 बॉर्नविटा 500 ग्राम मना किए और 5 गुड डे लिए। | ਅਰੋੜਾ ਕਿਰਾਨਾ ਨੇ 7 ਬੌਰਨਵੀਟਾ 500 ਗ੍ਰਾਮ ਮਨ੍ਹਾ ਕੀਤੇ ਅਤੇ 5 ਗੁੱਡ ਡੇ ਲਏ। |
| `trace.s_remember` | Remembered: Bansal's cap is 3 Horlicks; Arora is not offered Bournvita again this week. | याद रखा: बंसल की सीमा 3 हॉर्लिक्स; अरोड़ा को इस हफ़्ते बॉर्नविटा दोबारा नहीं। | ਯਾਦ ਰੱਖਿਆ: ਬਾਂਸਲ ਦੀ ਹੱਦ 3 ਹੌਰਲਿਕਸ; ਅਰੋੜਾ ਨੂੰ ਇਸ ਹਫ਼ਤੇ ਬੌਰਨਵੀਟਾ ਦੁਬਾਰਾ ਨਹੀਂ। |
| `trace.s_replan` | Re-planned in under a second: asked School Road Store for 4 more Horlicks and Kaur Provision Store for 4 Bournvita. Sharma and Gill already agreed, so they were not asked again. | एक सेकंड से कम में दोबारा योजना: स्कूल रोड स्टोर से 4 और हॉर्लिक्स, कौर प्रोविज़न स्टोर से 4 बॉर्नविटा पूछा। शर्मा और गिल पहले ही राज़ी, दोबारा नहीं पूछा। | ਇੱਕ ਸਕਿੰਟ ਤੋਂ ਘੱਟ ਵਿੱਚ ਮੁੜ ਯੋਜਨਾ: ਸਕੂਲ ਰੋਡ ਸਟੋਰ ਤੋਂ 4 ਹੋਰ ਹੌਰਲਿਕਸ, ਕੌਰ ਪ੍ਰੋਵੀਜ਼ਨ ਸਟੋਰ ਤੋਂ 4 ਬੌਰਨਵੀਟਾ ਪੁੱਛਿਆ। ਸ਼ਰਮਾ ਅਤੇ ਗਿੱਲ ਪਹਿਲਾਂ ਹੀ ਰਾਜ਼ੀ, ਦੁਬਾਰਾ ਨਹੀਂ ਪੁੱਛਿਆ। |
| `trace.s_commit` | Committed the 5 moves both owners agreed to. Drafted 2 credit notes, 1 clearance bill and 4 invoices for the accountant. | दोनों मालिकों की हाँ वाले 5 मूव पक्के किए। अकाउंटेंट के लिए 2 क्रेडिट नोट, 1 क्लियरेंस बिल और 4 इनवॉइस ड्राफ़्ट किए। | ਦੋਵੇਂ ਮਾਲਕਾਂ ਦੀ ਹਾਂ ਵਾਲੇ 5 ਮੂਵ ਪੱਕੇ ਕੀਤੇ। ਅਕਾਊਂਟੈਂਟ ਲਈ 2 ਕ੍ਰੈਡਿਟ ਨੋਟ, 1 ਕਲੀਅਰੈਂਸ ਬਿੱਲ ਅਤੇ 4 ਇਨਵੌਇਸ ਡਰਾਫ਼ਟ ਕੀਤੇ। |
| `trace.s_route` | Sent Tuesday's route to the driver: pick-ups at Sharma and Verma first, then 4 drops. | मंगलवार का रूट ड्राइवर को भेजा: पहले शर्मा और वर्मा से उठाना, फिर 4 जगह देना। | ਮੰਗਲਵਾਰ ਦਾ ਰੂਟ ਡਰਾਈਵਰ ਨੂੰ ਭੇਜਿਆ: ਪਹਿਲਾਂ ਸ਼ਰਮਾ ਅਤੇ ਵਰਮਾ ਤੋਂ ਚੁੱਕਣਾ, ਫਿਰ 4 ਥਾਂ ਦੇਣਾ। |
| `trace.s_school` | School Road Store said yes to 4 more Horlicks, 6 in all. | स्कूल रोड स्टोर ने 4 और हॉर्लिक्स के लिए हाँ कहा, कुल 6। | ਸਕੂਲ ਰੋਡ ਸਟੋਰ ਨੇ 4 ਹੋਰ ਹੌਰਲਿਕਸ ਲਈ ਹਾਂ ਕਿਹਾ, ਕੁੱਲ 6। |
| `trace.s_routeupd` | Changed the route live while the van was on the way: Sharma pick-up 5 to 9 Horlicks, School Road drop 2 to 6. Invoice INV-2292 is now ₹1,440. | गाड़ी रास्ते में थी तब रूट लाइव बदला: शर्मा से 5 की जगह 9 हॉर्लिक्स, स्कूल रोड पर 2 की जगह 6। इनवॉइस INV-2292 अब ₹1,440। | ਗੱਡੀ ਰਸਤੇ ਵਿੱਚ ਸੀ ਤਾਂ ਰੂਟ ਲਾਈਵ ਬਦਲਿਆ: ਸ਼ਰਮਾ ਤੋਂ 5 ਦੀ ਥਾਂ 9 ਹੌਰਲਿਕਸ, ਸਕੂਲ ਰੋਡ 'ਤੇ 2 ਦੀ ਥਾਂ 6। ਇਨਵੌਇਸ INV-2292 ਹੁਣ ₹1,440। |
| `trace.s_replanning` | Re-planning with Bansal's cap and Arora's no… | बंसल की सीमा और अरोड़ा की ना के साथ दोबारा योजना… | ਬਾਂਸਲ ਦੀ ਹੱਦ ਅਤੇ ਅਰੋੜਾ ਦੀ ਨਾਂਹ ਨਾਲ ਮੁੜ ਯੋਜਨਾ… |
| `trace.s_fallback` | The CP-SAT planner didn't answer in 10 s, so the simpler greedy planner made this plan with the same rules: budgets, selling speed and 7 days to sell. | CP-SAT प्लानर ने 10 सेकंड में जवाब नहीं दिया, इसलिए आसान ग्रीडी प्लानर ने उन्हीं नियमों से योजना बनाई: बजट, बिक्री की रफ़्तार और बेचने के 7 दिन। | CP-SAT ਪਲਾਨਰ ਨੇ 10 ਸਕਿੰਟ ਵਿੱਚ ਜਵਾਬ ਨਹੀਂ ਦਿੱਤਾ, ਇਸ ਲਈ ਸੌਖੇ ਗ੍ਰੀਡੀ ਪਲਾਨਰ ਨੇ ਉਹਨਾਂ ਹੀ ਨਿਯਮਾਂ ਨਾਲ ਯੋਜਨਾ ਬਣਾਈ: ਬਜਟ, ਵਿਕਰੀ ਦੀ ਰਫ਼ਤਾਰ ਅਤੇ ਵੇਚਣ ਦੇ 7 ਦਿਨ। |
| `trace.full` | Full trace | पूरा ट्रेस | ਪੂਰਾ ਟ੍ਰੇਸ |

## 04 Agent run

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `agent.title` | Agent run | एजेंट रन | ਏਜੰਟ ਰਨ |
| `agent.sub_live` | Monday, 30 Nov, 10:26 · started 10:02 by Rakesh Gupta | सोमवार, 30 नवंबर, 10:26 · राकेश गुप्ता ने 10:02 पर शुरू किया | ਸੋਮਵਾਰ, 30 ਨਵੰਬਰ, 10:26 · ਰਾਕੇਸ਼ ਗੁਪਤਾ ਨੇ 10:02 ਵਜੇ ਸ਼ੁਰੂ ਕੀਤਾ |
| `agent.sub_done` | Tuesday, 1 Dec, 9:12 · run started Mon 10:02 by Rakesh Gupta | मंगलवार, 1 दिसंबर, 9:12 · रन सोम 10:02 पर राकेश गुप्ता ने शुरू किया | ਮੰਗਲਵਾਰ, 1 ਦਸੰਬਰ, 9:12 · ਰਨ ਸੋਮ 10:02 ਵਜੇ ਰਾਕੇਸ਼ ਗੁਪਤਾ ਨੇ ਸ਼ੁਰੂ ਕੀਤਾ |
| `agent.st_replanning` | Re-planning, round 2 | दोबारा योजना, राउंड 2 | ਮੁੜ ਯੋਜਨਾ, ਰਾਊਂਡ 2 |
| `agent.st_done` | 5 committed · 1 waiting · 1 dropped | 5 पक्के · 1 इंतज़ार · 1 हटाया | 5 ਪੱਕੇ · 1 ਉਡੀਕ · 1 ਹਟਾਇਆ |
| `agent.bar_live` | Bansal said only 3 and Arora said no. Re-planning around them without asking Sharma or Gill again. | बंसल ने सिर्फ़ 3 कहा और अरोड़ा ने ना। शर्मा या गिल से दोबारा पूछे बिना योजना बदल रहे हैं। | ਬਾਂਸਲ ਨੇ ਸਿਰਫ਼ 3 ਕਿਹਾ ਅਤੇ ਅਰੋੜਾ ਨੇ ਨਾਂਹ। ਸ਼ਰਮਾ ਜਾਂ ਗਿੱਲ ਨੂੰ ਦੁਬਾਰਾ ਪੁੱਛੇ ਬਿਨਾਂ ਯੋਜਨਾ ਬਦਲ ਰਹੇ ਹਾਂ। |
| `agent.bar_done` | School Road said yes at 9:12. The driver's route changed live: 41 units move today, 4 more on Thursday if Kaur says yes. | स्कूल रोड ने 9:12 पर हाँ कहा। ड्राइवर का रूट लाइव बदला: आज 41 पीस जाएँगे, कौर हाँ कहें तो गुरुवार को 4 और। | ਸਕੂਲ ਰੋਡ ਨੇ 9:12 ਵਜੇ ਹਾਂ ਕਿਹਾ। ਡਰਾਈਵਰ ਦਾ ਰੂਟ ਲਾਈਵ ਬਦਲਿਆ: ਅੱਜ 41 ਪੀਸ ਜਾਣਗੇ, ਕੌਰ ਹਾਂ ਕਹੇ ਤਾਂ ਵੀਰਵਾਰ ਨੂੰ 4 ਹੋਰ। |
| `agent.pause` | Pause asking | पूछना रोकें | ਪੁੱਛਣਾ ਰੋਕੋ |
| `agent.flow_title` | The plan | योजना | ਯੋਜਨਾ |
| `agent.flow_sub` | Lots on the left, receiving shops on the right. Line width is units. | बाएँ लॉट, दाएँ लेने वाली दुकानें। लाइन की मोटाई = पीस। | ਖੱਬੇ ਲਾਟ, ਸੱਜੇ ਲੈਣ ਵਾਲੀਆਂ ਦੁਕਾਨਾਂ। ਲਾਈਨ ਦੀ ਮੋਟਾਈ = ਪੀਸ। |
| `agent.give` | Lots that won't sell where they are | लॉट जो वहाँ नहीं बिकेंगे | ਲਾਟ ਜੋ ਉੱਥੇ ਨਹੀਂ ਵਿਕਣਗੇ |
| `agent.receive` | Shops that sell them | दुकानें जो इन्हें बेचती हैं | ਦੁਕਾਨਾਂ ਜੋ ਇਹਨਾਂ ਨੂੰ ਵੇਚਦੀਆਂ ਹਨ |
| `agent.clearance` | clearance ₹10 | क्लियरेंस ₹10 | ਕਲੀਅਰੈਂਸ ₹10 |
| `agent.takeback` | take back | वापसी | ਵਾਪਸੀ |
| `agent.round2` | Round 2 | राउंड 2 | ਰਾਊਂਡ 2 |
| `agent.r_bansal` | 3 Horlicks (cap) · 8 Good Day | 3 हॉर्लिक्स (सीमा) · 8 गुड डे | 3 ਹੌਰਲਿਕਸ (ਹੱਦ) · 8 ਗੁੱਡ ਡੇ |
| `agent.r_school_live` | 2 Horlicks, asked for 4 more | 2 हॉर्लिक्स, 4 और पूछे | 2 ਹੌਰਲਿਕਸ, 4 ਹੋਰ ਪੁੱਛੇ |
| `agent.r_school` | 6 Horlicks | 6 हॉर्लिक्स | 6 ਹੌਰਲਿਕਸ |
| `agent.r_arora` | 5 Good Day · no to Bournvita | 5 गुड डे · बॉर्नविटा को ना | 5 ਗੁੱਡ ਡੇ · ਬੌਰਨਵੀਟਾ ਨੂੰ ਨਾਂਹ |
| `agent.r_kaur` | 4 Bournvita, asked 10:26 | 4 बॉर्नविटा, 10:26 पर पूछा | 4 ਬੌਰਨਵੀਟਾ, 10:26 ਵਜੇ ਪੁੱਛਿਆ |
| `agent.r_sethi` | 19 Dettol | 19 डेटॉल | 19 ਡੇਟੋਲ |
| `agent.answers_title` | Owners' answers, move by move | मालिकों के जवाब, हर मूव | ਮਾਲਕਾਂ ਦੇ ਜਵਾਬ, ਹਰ ਮੂਵ |
| `agent.answers_sub` | {n} of {of} questions answered · they arrive live from the shop app | {of} में से {n} सवालों के जवाब · शॉप ऐप से लाइव | {of} ਵਿੱਚੋਂ {n} ਸਵਾਲਾਂ ਦੇ ਜਵਾਬ · ਸ਼ਾਪ ਐਪ ਤੋਂ ਲਾਈਵ |
| `agent.gate_rule` | Moves only when both say yes | दोनों की हाँ पर ही चलेगा | ਦੋਵਾਂ ਦੀ ਹਾਂ 'ਤੇ ਹੀ ਚੱਲੇਗਾ |
| `agent.move` | Move | मूव | ਮੂਵ |
| `agent.units` | Units | पीस | ਪੀਸ |
| `agent.giver` | Giving shop | देने वाली दुकान | ਦੇਣ ਵਾਲੀ ਦੁਕਾਨ |
| `agent.receiver` | Receiving shop | लेने वाली दुकान | ਲੈਣ ਵਾਲੀ ਦੁਕਾਨ |
| `agent.state` | State | स्थिति | ਸਥਿਤੀ |
| `agent.asked_n` | asked {n} | {n} पूछे | {n} ਪੁੱਛੇ |
| `agent.both_yes` | Both said yes | दोनों की हाँ | ਦੋਵਾਂ ਦੀ ਹਾਂ |
| `agent.committed` | Committed | पक्का | ਪੱਕਾ |
| `agent.wait_recv` | Waiting for receiver | लेने वाले का इंतज़ार | ਲੈਣ ਵਾਲੇ ਦੀ ਉਡੀਕ |
| `agent.dropped` | Dropped | हटाया | ਹਟਾਇਆ |
| `agent.trace_title` | Trace | ट्रेस | ਟ੍ਰੇਸ |
| `agent.trace_sub` | Every step in plain words, in order | हर कदम आसान शब्दों में, क्रम से | ਹਰ ਕਦਮ ਆਸਾਨ ਸ਼ਬਦਾਂ ਵਿੱਚ, ਕ੍ਰਮ ਨਾਲ |
| `agent.send_route` | Open today's route | आज का रूट खोलें | ਅੱਜ ਦਾ ਰੂਟ ਖੋਲ੍ਹੋ |
| `agent.docs_ready` | 7 documents | 7 दस्तावेज़ | 7 ਦਸਤਾਵੇਜ਼ |
| `agent.solver` | CP-SAT planner | CP-SAT प्लानर | CP-SAT ਪਲਾਨਰ |
| `agent.a_sharma` | Give 9 Horlicks 500 g · credit note ₹2,160 | 9 हॉर्लिक्स 500 ग्राम दें · क्रेडिट नोट ₹2,160 | 9 ਹੌਰਲਿਕਸ 500 ਗ੍ਰਾਮ ਦਿਓ · ਕ੍ਰੈਡਿਟ ਨੋਟ ₹2,160 |
| `agent.a_sharma2` | Sell 13 Good Day ₹20 at ₹10 each · ₹130 | 13 गुड डे ₹20, ₹10 प्रति पीस बेचें · ₹130 | 13 ਗੁੱਡ ਡੇ ₹20, ₹10 ਪ੍ਰਤੀ ਪੀਸ ਵੇਚੋ · ₹130 |
| `agent.a_bansal` | Take 7 Horlicks at ₹240 each | 7 हॉर्लिक्स ₹240 प्रति पीस लें | 7 ਹੌਰਲਿਕਸ ₹240 ਪ੍ਰਤੀ ਪੀਸ ਲਓ |
| `agent.a_bansal2` | Take 8 Good Day ₹20 at ₹10 each | 8 गुड डे ₹20, ₹10 प्रति पीस लें | 8 ਗੁੱਡ ਡੇ ₹20, ₹10 ਪ੍ਰਤੀ ਪੀਸ ਲਓ |
| `agent.a_arora` | Take 7 Bournvita 500 g at ₹232 each | 7 बॉर्नविटा 500 ग्राम ₹232 प्रति पीस लें | 7 ਬੌਰਨਵੀਟਾ 500 ਗ੍ਰਾਮ ₹232 ਪ੍ਰਤੀ ਪੀਸ ਲਓ |
| `agent.a_arora2` | Take 5 Good Day ₹20 at ₹10 each | 5 गुड डे ₹20, ₹10 प्रति पीस लें | 5 ਗੁੱਡ ਡੇ ₹20, ₹10 ਪ੍ਰਤੀ ਪੀਸ ਲਓ |
| `agent.a_gill` | Give 7 Bournvita 500 g · credit note | 7 बॉर्नविटा 500 ग्राम दें · क्रेडिट नोट | 7 ਬੌਰਨਵੀਟਾ 500 ਗ੍ਰਾਮ ਦਿਓ · ਕ੍ਰੈਡਿਟ ਨੋਟ |
| `agent.a_verma` | Give 19 Dettol soap 75 g · credit note ₹741 | 19 डेटॉल साबुन 75 ग्राम दें · क्रेडिट नोट ₹741 | 19 ਡੇਟੋਲ ਸਾਬਣ 75 ਗ੍ਰਾਮ ਦਿਓ · ਕ੍ਰੈਡਿਟ ਨੋਟ ₹741 |
| `agent.a_sethi` | Take 19 Dettol soap 75 g at ₹39 each | 19 डेटॉल साबुन ₹39 प्रति पीस लें | 19 ਡੇਟੋਲ ਸਾਬਣ ₹39 ਪ੍ਰਤੀ ਪੀਸ ਲਓ |
| `agent.a_school` | Take 2 Horlicks at ₹240 each | 2 हॉर्लिक्स ₹240 प्रति पीस लें | 2 ਹੌਰਲਿਕਸ ₹240 ਪ੍ਰਤੀ ਪੀਸ ਲਓ |
| `agent.a_school2` | Take 4 more Horlicks, 6 in all | 4 और हॉर्लिक्स लें, कुल 6 | 4 ਹੋਰ ਹੌਰਲਿਕਸ ਲਓ, ਕੁੱਲ 6 |
| `agent.a_kaur` | Take 4 Bournvita 500 g at ₹232 each, Thursday | गुरुवार को 4 बॉर्नविटा 500 ग्राम ₹232 प्रति पीस लें | ਵੀਰਵਾਰ ਨੂੰ 4 ਬੌਰਨਵੀਟਾ 500 ਗ੍ਰਾਮ ₹232 ਪ੍ਰਤੀ ਪੀਸ ਲਓ |

## 02 Route twin

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `twin.title` | Route twin | रूट ट्विन | ਰੂਟ ਟਵਿਨ |
| `twin.sub` | Every lot by batch and expiry at every shop, with each shop's selling rate. | हर दुकान का हर लॉट बैच और एक्सपायरी के साथ, और हर दुकान की बिक्री। | ਹਰ ਦੁਕਾਨ ਦਾ ਹਰ ਲਾਟ ਬੈਚ ਅਤੇ ਐਕਸਪਾਇਰੀ ਨਾਲ, ਅਤੇ ਹਰ ਦੁਕਾਨ ਦੀ ਵਿਕਰੀ। |
| `twin.export` | Export CSV | CSV डाउनलोड | CSV ਡਾਊਨਲੋਡ |
| `twin.shop` | Shop | दुकान | ਦੁਕਾਨ |
| `twin.item` | Item | सामान | ਸਮਾਨ |
| `twin.cover` | {n} days stock | {n} दिन स्टॉक | {n} ਦਿਨ ਸਟਾਕ |
| `twin.rate_n` | {n}/day | {n}/दिन | {n}/ਦਿਨ |
| `twin.sells_none` | 0/day | 0/दिन | 0/ਦਿਨ |
| `twin.no_stock` | None in stock | स्टॉक नहीं | ਸਟਾਕ ਨਹੀਂ |
| `twin.not_sold` | Not stocked | नहीं रखते | ਨਹੀਂ ਰੱਖਦੇ |
| `twin.legend_refuse` | Expires before it can sell anywhere | कहीं भी बिकने से पहले एक्सपायर | ਕਿਤੇ ਵੀ ਵਿਕਣ ਤੋਂ ਪਹਿਲਾਂ ਐਕਸਪਾਇਰ |
| `twin.legend_risk` | Won't sell before expiry here | यहाँ एक्सपायरी से पहले नहीं बिकेगा | ਇੱਥੇ ਐਕਸਪਾਇਰੀ ਤੋਂ ਪਹਿਲਾਂ ਨਹੀਂ ਵਿਕੇਗਾ |
| `twin.legend_out` | Runs out within 3 days | 3 दिन में खत्म | 3 ਦਿਨਾਂ ਵਿੱਚ ਖ਼ਤਮ |
| `twin.legend_ok` | Sells before expiry | एक्सपायरी से पहले बिकेगा | ਐਕਸਪਾਇਰੀ ਤੋਂ ਪਹਿਲਾਂ ਵਿਕੇਗਾ |
| `twin.updated` | Live · 10:47 Sharma sold 3 Parle-G small (UPI ₹50) | लाइव · 10:47 शर्मा ने 3 पारले-जी छोटे बेचे (UPI ₹50) | ਲਾਈਵ · 10:47 ਸ਼ਰਮਾ ਨੇ 3 ਪਾਰਲੇ-ਜੀ ਛੋਟੇ ਵੇਚੇ (UPI ₹50) |
| `twin.drawer_sub` | Near Sheranwala Gate · owner Ramesh Sharma · weekly budget ₹6,000 | शेरांवाला गेट के पास · मालिक रमेश शर्मा · हफ़्ते का बजट ₹6,000 | ਸ਼ੇਰਾਂਵਾਲਾ ਗੇਟ ਦੇ ਕੋਲ · ਮਾਲਕ ਰਮੇਸ਼ ਸ਼ਰਮਾ · ਹਫ਼ਤੇ ਦਾ ਬਜਟ ₹6,000 |
| `twin.lots_title` | Lots by batch and expiry | बैच और एक्सपायरी से लॉट | ਬੈਚ ਅਤੇ ਐਕਸਪਾਇਰੀ ਨਾਲ ਲਾਟ |
| `twin.units` | Units | पीस | ਪੀਸ |
| `twin.expires` | Expires | एक्सपायरी | ਐਕਸਪਾਇਰੀ |
| `twin.rate` | A day | रोज़ | ਰੋਜ਼ |
| `twin.chart_title` | Parle-G small, units sold a day | पारले-जी छोटा, रोज़ की बिक्री | ਪਾਰਲੇ-ਜੀ ਛੋਟਾ, ਰੋਜ਼ ਦੀ ਵਿਕਰੀ |
| `twin.chart_sub` | Last 14 days · 3.0 a day · today counts live | पिछले 14 दिन · रोज़ 3.0 · आज की गिनती लाइव | ਪਿਛਲੇ 14 ਦਿਨ · ਰੋਜ਼ 3.0 · ਅੱਜ ਦੀ ਗਿਣਤੀ ਲਾਈਵ |
| `twin.today_short` | Today | आज | ਅੱਜ |
| `twin.close` | Close | बंद करें | ਬੰਦ ਕਰੋ |
| `twin.privacy` | Only the distributor sees every shop's sales. A receiving shop sees its own rate only. | हर दुकान की बिक्री सिर्फ़ डिस्ट्रीब्यूटर देखता है। लेने वाली दुकान सिर्फ़ अपनी बिक्री देखती है। | ਹਰ ਦੁਕਾਨ ਦੀ ਵਿਕਰੀ ਸਿਰਫ਼ ਡਿਸਟ੍ਰੀਬਿਊਟਰ ਵੇਖਦਾ ਹੈ। ਲੈਣ ਵਾਲੀ ਦੁਕਾਨ ਸਿਰਫ਼ ਆਪਣੀ ਵਿਕਰੀ ਵੇਖਦੀ ਹੈ। |
| `twin.s_moving` | moving | जा रहा | ਜਾ ਰਿਹਾ |
| `twin.s_moving_today` | moving today | आज जा रहा | ਅੱਜ ਜਾ ਰਿਹਾ |
| `twin.picked` | 9 picked up 9:31 | 9:31 पर 9 उठाए | 9:31 ਵਜੇ 9 ਚੁੱਕੇ |
| `twin.s_moving_thu` | 4 Thursday? | गुरुवार 4? | ਵੀਰਵਾਰ 4? |
| `twin.s_refused` | brand claim | ब्रांड क्लेम | ਬ੍ਰਾਂਡ ਕਲੇਮ |
| `twin.s_clear` | clearance | क्लियरेंस | ਕਲੀਅਰੈਂਸ |
| `twin.s_clear13` | 13 picked up 9:31 | 9:31 पर 13 उठाए | 9:31 ਵਜੇ 13 ਚੁੱਕੇ |

## 03 At-risk lots

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `lots.title` | At-risk lots | जोखिम वाले लॉट | ਜੋਖਮ ਵਾਲੇ ਲਾਟ |
| `lots.sub` | Lots that won't sell before expiry where they are, and what the agent does with each. | जो लॉट जहाँ हैं वहाँ एक्सपायरी से पहले नहीं बिकेंगे, और एजेंट हर एक के साथ क्या करता है। | ਜੋ ਲਾਟ ਜਿੱਥੇ ਹਨ ਉੱਥੇ ਐਕਸਪਾਇਰੀ ਤੋਂ ਪਹਿਲਾਂ ਨਹੀਂ ਵਿਕਣਗੇ, ਅਤੇ ਏਜੰਟ ਹਰ ਇੱਕ ਨਾਲ ਕੀ ਕਰਦਾ ਹੈ। |
| `lots.f_all` | All 5 | सभी 5 | ਸਾਰੇ 5 |
| `lots.f_take` | Take back 3 | वापसी 3 | ਵਾਪਸੀ 3 |
| `lots.f_clear` | Clearance 1 | क्लियरेंस 1 | ਕਲੀਅਰੈਂਸ 1 |
| `lots.f_refused` | Refused 1 | मना 1 | ਮਨ੍ਹਾ 1 |
| `lots.f_far` | Too far out 0 | अभी दूर 0 | ਹਾਲੇ ਦੂਰ 0 |
| `lots.sorted` | Sorted by value | कीमत से क्रम | ਕੀਮਤ ਨਾਲ ਕ੍ਰਮ |
| `lots.lot` | Lot | लॉट | ਲਾਟ |
| `lots.at_risk_units` | Won't sell | नहीं बिकेंगे | ਨਹੀਂ ਵਿਕਣਗੇ |
| `lots.expires` | Expires | एक्सपायरी | ਐਕਸਪਾਇਰੀ |
| `lots.treatment` | Treatment | क्या करेंगे | ਕੀ ਕਰਾਂਗੇ |
| `lots.why` | Why | क्यों | ਕਿਉਂ |
| `lots.value` | Value | कीमत | ਕੀਮਤ |
| `lots.t_take` | Take back | वापसी | ਵਾਪਸੀ |
| `lots.t_clear` | Clearance | क्लियरेंस | ਕਲੀਅਰੈਂਸ |
| `lots.t_refused` | Refused, brand claim | मना, ब्रांड क्लेम | ਮਨ੍ਹਾ, ਬ੍ਰਾਂਡ ਕਲੇਮ |
| `lots.to_horlicks` | to Bansal 3, School Road 6 | बंसल 3, स्कूल रोड 6 | ਬਾਂਸਲ 3, ਸਕੂਲ ਰੋਡ 6 |
| `lots.to_bournvita` | to Kaur 4 if yes; Arora said no; 3 stay | हाँ हो तो कौर 4; अरोड़ा ने ना कहा; 3 रहेंगे | ਹਾਂ ਹੋਵੇ ਤਾਂ ਕੌਰ 4; ਅਰੋੜਾ ਨੇ ਨਾਂਹ ਕਿਹਾ; 3 ਰਹਿਣਗੇ |
| `lots.to_dettol` | to Sethi 19 | सेठी 19 | ਸੇਠੀ 19 |
| `lots.to_bread` | claim BC-0031 to the brand | ब्रांड को क्लेम BC-0031 | ਬ੍ਰਾਂਡ ਨੂੰ ਕਲੇਮ BC-0031 |
| `lots.to_goodday` | ₹10 each to Bansal 8, Arora 5 | ₹10 प्रति पीस, बंसल 8, अरोड़ा 5 | ₹10 ਪ੍ਰਤੀ ਪੀਸ, ਬਾਂਸਲ 8, ਅਰੋੜਾ 5 |
| `lots.w_horlicks` | Sells none here; Bansal and School Road sell about 4.5 a week between them. 48 days left, inside the return window. | यहाँ नहीं बिकता; बंसल और स्कूल रोड मिलकर हफ़्ते में लगभग 4.5 बेचते हैं। 48 दिन बाकी, वापसी की अवधि में। | ਇੱਥੇ ਨਹੀਂ ਵਿਕਦਾ; ਬਾਂਸਲ ਅਤੇ ਸਕੂਲ ਰੋਡ ਮਿਲ ਕੇ ਹਫ਼ਤੇ ਵਿੱਚ ਲਗਭਗ 4.5 ਵੇਚਦੇ ਹਨ। 48 ਦਿਨ ਬਾਕੀ, ਵਾਪਸੀ ਦੀ ਮਿਆਦ ਵਿੱਚ। |
| `lots.w_bournvita` | Sells 1 in 3 weeks here; Arora and Kaur sell about 4 a week. 33 days left. | यहाँ 3 हफ़्ते में 1 बिकता है; अरोड़ा और कौर हफ़्ते में लगभग 4 बेचते हैं। 33 दिन बाकी। | ਇੱਥੇ 3 ਹਫ਼ਤਿਆਂ ਵਿੱਚ 1 ਵਿਕਦਾ ਹੈ; ਅਰੋੜਾ ਅਤੇ ਕੌਰ ਹਫ਼ਤੇ ਵਿੱਚ ਲਗਭਗ 4 ਵੇਚਦੇ ਹਨ। 33 ਦਿਨ ਬਾਕੀ। |
| `lots.w_dettol` | Sells 1 in 10 days here; Sethi sells about 3 a week. 52 days left. | यहाँ 10 दिन में 1 बिकता है; सेठी हफ़्ते में लगभग 3 बेचते हैं। 52 दिन बाकी। | ਇੱਥੇ 10 ਦਿਨਾਂ ਵਿੱਚ 1 ਵਿਕਦਾ ਹੈ; ਸੇਠੀ ਹਫ਼ਤੇ ਵਿੱਚ ਲਗਭਗ 3 ਵੇਚਦੇ ਹਨ। 52 ਦਿਨ ਬਾਕੀ। |
| `lots.w_bread` | 2 days left. No shop can sell 8 loaves and still have 7 days to sell them. | 2 दिन बाकी। कोई दुकान 8 ब्रेड 7 दिन रहते नहीं बेच सकती। | 2 ਦਿਨ ਬਾਕੀ। ਕੋਈ ਦੁਕਾਨ 8 ਬ੍ਰੈੱਡ 7 ਦਿਨ ਰਹਿੰਦੇ ਨਹੀਂ ਵੇਚ ਸਕਦੀ। |
| `lots.w_goodday` | Sells 2 a week here with 20 on the shelf. 25 days left is past the 30-day return window, so shop to shop at ₹10. | यहाँ हफ़्ते में 2 बिकते हैं, शेल्फ़ पर 20। 25 दिन बाकी, 30 दिन की वापसी अवधि निकल गई, इसलिए दुकान से दुकान ₹10 में। | ਇੱਥੇ ਹਫ਼ਤੇ ਵਿੱਚ 2 ਵਿਕਦੇ ਹਨ, ਸ਼ੈਲਫ਼ 'ਤੇ 20। 25 ਦਿਨ ਬਾਕੀ, 30 ਦਿਨ ਦੀ ਵਾਪਸੀ ਮਿਆਦ ਲੰਘ ਗਈ, ਇਸ ਲਈ ਦੁਕਾਨ ਤੋਂ ਦੁਕਾਨ ₹10 ਵਿੱਚ। |
| `lots.total` | Total at risk | कुल जोखिम | ਕੁੱਲ ਜੋਖਮ |
| `lots.value_note` | At our price to the shop | दुकान को हमारे दाम पर | ਦੁਕਾਨ ਨੂੰ ਸਾਡੀ ਕੀਮਤ 'ਤੇ |
| `lots.far_empty` | Nothing too far out this week. Lots more than 90 days from expiry are watched, not moved. | इस हफ़्ते कुछ भी दूर नहीं। एक्सपायरी से 90 दिन से ज़्यादा वाले लॉट पर नज़र रखते हैं, भेजते नहीं। | ਇਸ ਹਫ਼ਤੇ ਕੁਝ ਵੀ ਦੂਰ ਨਹੀਂ। ਐਕਸਪਾਇਰੀ ਤੋਂ 90 ਦਿਨਾਂ ਤੋਂ ਵੱਧ ਵਾਲੇ ਲਾਟ 'ਤੇ ਨਜ਼ਰ ਰੱਖਦੇ ਹਾਂ, ਭੇਜਦੇ ਨਹੀਂ। |
| `lots.rules_title` | How treatment is chosen | क्या करना है कैसे तय होता है | ਕੀ ਕਰਨਾ ਹੈ ਕਿਵੇਂ ਤੈਅ ਹੁੰਦਾ ਹੈ |
| `lots.rules_body` | 30 days or more left: we take it back and supply shops that sell it. Under 30: shop to shop at clearance price. Under 7 days to sell anywhere: refused, and a brand claim is drafted. | 30 या ज़्यादा दिन बाकी: हम वापस लेकर बेचने वाली दुकानों को देते हैं। 30 से कम: दुकान से दुकान क्लियरेंस दाम पर। कहीं भी बेचने को 7 दिन से कम: मना, ब्रांड क्लेम ड्राफ़्ट। | 30 ਜਾਂ ਵੱਧ ਦਿਨ ਬਾਕੀ: ਅਸੀਂ ਵਾਪਸ ਲੈ ਕੇ ਵੇਚਣ ਵਾਲੀਆਂ ਦੁਕਾਨਾਂ ਨੂੰ ਦਿੰਦੇ ਹਾਂ। 30 ਤੋਂ ਘੱਟ: ਦੁਕਾਨ ਤੋਂ ਦੁਕਾਨ ਕਲੀਅਰੈਂਸ ਕੀਮਤ 'ਤੇ। ਕਿਤੇ ਵੀ ਵੇਚਣ ਲਈ 7 ਦਿਨਾਂ ਤੋਂ ਘੱਟ: ਮਨ੍ਹਾ, ਬ੍ਰਾਂਡ ਕਲੇਮ ਡਰਾਫ਼ਟ। |
| `lots.open_plan` | Plan in Agent run | एजेंट रन में योजना | ਏਜੰਟ ਰਨ ਵਿੱਚ ਯੋਜਨਾ |

## 05 Approvals

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `approvals.title` | Approvals | मंज़ूरियाँ | ਮਨਜ਼ੂਰੀਆਂ |
| `approvals.sub` | Who was asked, what, and what they said. Nothing moves until both owners say yes. | किससे क्या पूछा और उन्होंने क्या कहा। दोनों मालिकों की हाँ के बिना कुछ नहीं जाता। | ਕਿਸਨੂੰ ਕੀ ਪੁੱਛਿਆ ਅਤੇ ਉਹਨਾਂ ਨੇ ਕੀ ਕਿਹਾ। ਦੋਵਾਂ ਮਾਲਕਾਂ ਦੀ ਹਾਂ ਬਿਨਾਂ ਕੁਝ ਨਹੀਂ ਜਾਂਦਾ। |
| `approvals.open_c` | Waiting 1 | इंतज़ार 1 | ਉਡੀਕ 1 |
| `approvals.answered_c` | Answered 11 | जवाब मिले 11 | ਜਵਾਬ ਮਿਲੇ 11 |
| `approvals.all_c` | All 12 | सभी 12 | ਸਾਰੇ 12 |
| `approvals.shop` | Shop | दुकान | ਦੁਕਾਨ |
| `approvals.asked` | Asked | क्या पूछा | ਕੀ ਪੁੱਛਿਆ |
| `approvals.sent` | Sent | भेजा | ਭੇਜਿਆ |
| `approvals.answer` | Answer | जवाब | ਜਵਾਬ |
| `approvals.channel` | Channel and time | कैसे और कब | ਕਿਵੇਂ ਅਤੇ ਕਦੋਂ |
| `approvals.app` | Shop app | शॉप ऐप | ਸ਼ਾਪ ਐਪ |
| `approvals.whatsapp` | WhatsApp | व्हाट्सऐप | ਵਟਸਐਪ |
| `approvals.remind_at` | Reminded Mon 12:26 by WhatsApp | सोम 12:26 को व्हाट्सऐप से याद दिलाया | ਸੋਮ 12:26 ਨੂੰ ਵਟਸਐਪ ਰਾਹੀਂ ਯਾਦ ਕਰਾਇਆ |
| `approvals.answered_after` | answered after {h} | {h} बाद जवाब | {h} ਬਾਅਦ ਜਵਾਬ |
| `approvals.remind_now` | Remind Kaur now | कौर को अभी याद दिलाएँ | ਕੌਰ ਨੂੰ ਹੁਣੇ ਯਾਦ ਕਰਾਓ |
| `approvals.call` | Call owner | मालिक को फ़ोन | ਮਾਲਕ ਨੂੰ ਫ਼ੋਨ |
| `approvals.wa_title` | WhatsApp fallback | व्हाट्सऐप बैकअप | ਵਟਸਐਪ ਬੈਕਅੱਪ |
| `approvals.wa_body` | If an owner hasn't opened the shop app for 2 hours, the same question goes by WhatsApp with one-tap answers. The reply comes back to this page. | अगर मालिक ने 2 घंटे शॉप ऐप नहीं खोला, तो वही सवाल एक-टैप जवाबों के साथ व्हाट्सऐप पर जाता है। जवाब इसी पेज पर आता है। | ਜੇ ਮਾਲਕ ਨੇ 2 ਘੰਟੇ ਸ਼ਾਪ ਐਪ ਨਹੀਂ ਖੋਲ੍ਹੀ, ਤਾਂ ਉਹੀ ਸਵਾਲ ਇੱਕ-ਟੈਪ ਜਵਾਬਾਂ ਨਾਲ ਵਟਸਐਪ 'ਤੇ ਜਾਂਦਾ ਹੈ। ਜਵਾਬ ਇਸੇ ਪੰਨੇ 'ਤੇ ਆਉਂਦਾ ਹੈ। |
| `approvals.wa_preview` | Kaur ji, 4 Bournvita 500 g, expiry 2 Jan. You sell about 1 a week. Add them to Thursday's order at ₹232 each? | कौर जी, 4 बॉर्नविटा 500 ग्राम, एक्सपायरी 2 जनवरी। आप हफ़्ते में लगभग 1 बेचते हैं। गुरुवार के ऑर्डर में ₹232 वाले जोड़ दें? | ਕੌਰ ਜੀ, 4 ਬੌਰਨਵੀਟਾ 500 ਗ੍ਰਾਮ, ਐਕਸਪਾਇਰੀ 2 ਜਨਵਰੀ। ਤੁਸੀਂ ਹਫ਼ਤੇ ਵਿੱਚ ਲਗਭਗ 1 ਵੇਚਦੇ ਹੋ। ਵੀਰਵਾਰ ਦੇ ਆਰਡਰ ਵਿੱਚ ₹232 ਵਾਲੇ ਜੋੜ ਦੇਈਏ? |
| `approvals.qr_yes` | Yes, add 4 | हाँ, 4 जोड़ें | ਹਾਂ, 4 ਜੋੜੋ |
| `approvals.qr_some` | Only some | कुछ ही | ਕੁਝ ਹੀ |
| `approvals.qr_no` | Not now | अभी नहीं | ਹਾਲੇ ਨਹੀਂ |
| `approvals.rules_title` | Rules the agent keeps | एजेंट के नियम | ਏਜੰਟ ਦੇ ਨਿਯਮ |
| `approvals.rule1` | A shop that already said yes is never asked again in the same run. | जिस दुकान ने हाँ कह दी, उससे उसी रन में दोबारा नहीं पूछते। | ਜਿਸ ਦੁਕਾਨ ਨੇ ਹਾਂ ਕਹਿ ਦਿੱਤੀ, ਉਸਨੂੰ ਉਸੇ ਰਨ ਵਿੱਚ ਦੁਬਾਰਾ ਨਹੀਂ ਪੁੱਛਦੇ। |
| `approvals.rule2` | A no is remembered for 7 days. A cap such as "only 3" is kept for this run. | ना 7 दिन याद रहती है। "सिर्फ़ 3" जैसी सीमा इस रन तक रहती है। | ਨਾਂਹ 7 ਦਿਨ ਯਾਦ ਰਹਿੰਦੀ ਹੈ। "ਸਿਰਫ਼ 3" ਵਰਗੀ ਹੱਦ ਇਸ ਰਨ ਤੱਕ ਰਹਿੰਦੀ ਹੈ। |
| `approvals.rule3` | A receiver who would get less than it accepted gets a new question, never a silent cut. | जिसे मंज़ूर से कम मिलेगा, उससे नया सवाल पूछते हैं, चुपचाप कम नहीं करते। | ਜਿਸਨੂੰ ਮਨਜ਼ੂਰ ਤੋਂ ਘੱਟ ਮਿਲੇਗਾ, ਉਸਨੂੰ ਨਵਾਂ ਸਵਾਲ ਪੁੱਛਦੇ ਹਾਂ, ਚੁੱਪਚਾਪ ਘੱਟ ਨਹੀਂ ਕਰਦੇ। |

## 06 Documents

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `docs.title` | Documents | दस्तावेज़ | ਦਸਤਾਵੇਜ਼ |
| `docs.sub` | Drafts the agent made when moves were committed. Your accountant checks and posts them. | मूव पक्के होने पर एजेंट के बनाए ड्राफ़्ट। आपके अकाउंटेंट जाँचकर दर्ज करते हैं। | ਮੂਵ ਪੱਕੇ ਹੋਣ 'ਤੇ ਏਜੰਟ ਦੇ ਬਣਾਏ ਡਰਾਫ਼ਟ। ਤੁਹਾਡੇ ਅਕਾਊਂਟੈਂਟ ਜਾਂਚ ਕੇ ਦਰਜ ਕਰਦੇ ਹਨ। |
| `docs.export` | Export for accountant | अकाउंटेंट के लिए एक्सपोर्ट | ਅਕਾਊਂਟੈਂਟ ਲਈ ਐਕਸਪੋਰਟ |
| `docs.tally` | Tally XML file | Tally XML फ़ाइल | Tally XML ਫ਼ਾਈਲ |
| `docs.d_all` | All 9 | सभी 9 | ਸਾਰੇ 9 |
| `docs.d_cn` | Credit notes 3 | क्रेडिट नोट 3 | ਕ੍ਰੈਡਿਟ ਨੋਟ 3 |
| `docs.d_inv` | Invoices 4 | इनवॉइस 4 | ਇਨਵੌਇਸ 4 |
| `docs.d_cb` | Clearance 1 | क्लियरेंस 1 | ਕਲੀਅਰੈਂਸ 1 |
| `docs.d_bc` | Brand claims 1 | ब्रांड क्लेम 1 | ਬ੍ਰਾਂਡ ਕਲੇਮ 1 |
| `docs.no` | No. | नंबर | ਨੰਬਰ |
| `docs.type` | Type | किस्म | ਕਿਸਮ |
| `docs.party` | Party | पार्टी | ਪਾਰਟੀ |
| `docs.amount` | Amount | रकम | ਰਕਮ |
| `docs.rate` | Rate | दर | ਦਰ |
| `docs.status` | Status | स्थिति | ਸਥਿਤੀ |
| `docs.credit_note` | Credit note | क्रेडिट नोट | ਕ੍ਰੈਡਿਟ ਨੋਟ |
| `docs.invoice` | Invoice | इनवॉइस | ਇਨਵੌਇਸ |
| `docs.clearance_bill` | Clearance bill | क्लियरेंस बिल | ਕਲੀਅਰੈਂਸ ਬਿੱਲ |
| `docs.brand_claim` | Brand claim | ब्रांड क्लेम | ਬ੍ਰਾਂਡ ਕਲੇਮ |
| `docs.st_draft` | Draft | ड्राफ़्ट | ਡਰਾਫ਼ਟ |
| `docs.st_updated` | Updated 9:12 | 9:12 पर बदला | 9:12 ਵਜੇ ਬਦਲਿਆ |
| `docs.st_waiting` | Waits for Kaur | कौर का इंतज़ार | ਕੌਰ ਦੀ ਉਡੀਕ |
| `docs.cn_title` | Credit note CN-0412 | क्रेडिट नोट CN-0412 | ਕ੍ਰੈਡਿਟ ਨੋਟ CN-0412 |
| `docs.cn_to` | To: Sharma General Store, near Sheranwala Gate, Patiala | को: शर्मा जनरल स्टोर, शेरांवाला गेट के पास, पटियाला | ਨੂੰ: ਸ਼ਰਮਾ ਜਨਰਲ ਸਟੋਰ, ਸ਼ੇਰਾਂਵਾਲਾ ਗੇਟ ਦੇ ਕੋਲ, ਪਟਿਆਲਾ |
| `docs.cn_from` | From: Gupta Distributors, Sanauri Adda, Patiala | से: गुप्ता डिस्ट्रीब्यूटर्स, सनौरी अड्डा, पटियाला | ਤੋਂ: ਗੁਪਤਾ ਡਿਸਟ੍ਰੀਬਿਊਟਰਜ਼, ਸਨੌਰੀ ਅੱਡਾ, ਪਟਿਆਲਾ |
| `docs.cn_date` | 30 Nov 2026 · against Tuesday's pick-up | 30 नवंबर 2026 · मंगलवार के पिक-अप पर | 30 ਨਵੰਬਰ 2026 · ਮੰਗਲਵਾਰ ਦੇ ਪਿਕ-ਅੱਪ 'ਤੇ |
| `docs.cn_line` | Horlicks 500 g · batch B2307 · expiry 17 Jan 2027 | हॉर्लिक्स 500 ग्राम · बैच B2307 · एक्सपायरी 17 जनवरी 2027 | ਹੌਰਲਿਕਸ 500 ਗ੍ਰਾਮ · ਬੈਚ B2307 · ਐਕਸਪਾਇਰੀ 17 ਜਨਵਰੀ 2027 |
| `docs.cn_reason` | Reason: stock taken back before expiry (return window 30 days). | कारण: एक्सपायरी से पहले स्टॉक वापस (वापसी अवधि 30 दिन)। | ਕਾਰਨ: ਐਕਸਪਾਇਰੀ ਤੋਂ ਪਹਿਲਾਂ ਸਟਾਕ ਵਾਪਸ (ਵਾਪਸੀ ਮਿਆਦ 30 ਦਿਨ)। |
| `docs.cn_total` | Total credit | कुल क्रेडिट | ਕੁੱਲ ਕ੍ਰੈਡਿਟ |
| `docs.cn_gst` | The accountant adds the GST lines in Tally. | GST लाइनें अकाउंटेंट Tally में जोड़ते हैं। | GST ਲਾਈਨਾਂ ਅਕਾਊਂਟੈਂਟ Tally ਵਿੱਚ ਜੋੜਦੇ ਹਨ। |
| `docs.cn_sign` | Becomes final when the driver's count and Sharma's tap match. Done Tuesday 9:31. | ड्राइवर की गिनती और शर्मा का टैप मिलने पर पक्का। मंगलवार 9:31 को हुआ। | ਡਰਾਈਵਰ ਦੀ ਗਿਣਤੀ ਅਤੇ ਸ਼ਰਮਾ ਦਾ ਟੈਪ ਮਿਲਣ 'ਤੇ ਪੱਕਾ। ਮੰਗਲਵਾਰ 9:31 ਨੂੰ ਹੋਇਆ। |
| `docs.download` | Download PDF | PDF डाउनलोड | PDF ਡਾਊਨਲੋਡ |

## 07 Delivery

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `delivery.title` | Delivery | डिलीवरी | ਡਿਲੀਵਰੀ |
| `delivery.sub` | Tuesday, 1 Dec, 10:05 · Route 4 · driver Gurpreet · van PB11 CK 4471 | मंगलवार, 1 दिसंबर, 10:05 · रूट 4 · ड्राइवर गुरप्रीत · गाड़ी PB11 CK 4471 | ਮੰਗਲਵਾਰ, 1 ਦਸੰਬਰ, 10:05 · ਰੂਟ 4 · ਡਰਾਈਵਰ ਗੁਰਪ੍ਰੀਤ · ਗੱਡੀ PB11 CK 4471 |
| `delivery.progress` | {done} of {of} stops done | {of} में से {done} स्टॉप पूरे | {of} ਵਿੱਚੋਂ {done} ਸਟਾਪ ਪੂਰੇ |
| `delivery.eta` | Back at the godown about 12:40 | गोदाम वापसी लगभग 12:40 | ਗੋਦਾਮ ਵਾਪਸੀ ਲਗਭਗ 12:40 |
| `delivery.stop` | Stop | स्टॉप | ਸਟਾਪ |
| `delivery.items` | Items | सामान | ਸਮਾਨ |
| `delivery.papers` | Papers | कागज़ | ਕਾਗ਼ਜ਼ |
| `delivery.status` | Status | स्थिति | ਸਥਿਤੀ |
| `delivery.pickup` | Pick up | उठाना | ਚੁੱਕਣਾ |
| `delivery.drop` | Drop | देना | ਦੇਣਾ |
| `delivery.s_owner` | Owner confirmed {t} | मालिक ने {t} पर पक्का किया | ਮਾਲਕ ਨੇ {t} ਵਜੇ ਪੱਕਾ ਕੀਤਾ |
| `delivery.s_here` | At the shop now | अभी दुकान पर | ਹੁਣ ਦੁਕਾਨ 'ਤੇ |
| `delivery.s_changed` | Changed 9:12 | 9:12 पर बदला | 9:12 ਵਜੇ ਬਦਲਿਆ |
| `delivery.eta_n` | About {t} | लगभग {t} | ਲਗਭਗ {t} |
| `delivery.waiting_owner` | Driver counted 19; waiting for the owner's tap | ड्राइवर ने 19 गिने; मालिक के टैप का इंतज़ार | ਡਰਾਈਵਰ ਨੇ 19 ਗਿਣੇ; ਮਾਲਕ ਦੇ ਟੈਪ ਦੀ ਉਡੀਕ |
| `delivery.changed` | Route changed at 9:12 while the van was on the way: School Road said yes to 4 more Horlicks | गाड़ी रास्ते में थी तब 9:12 पर रूट बदला: स्कूल रोड ने 4 और हॉर्लिक्स के लिए हाँ कहा | ਗੱਡੀ ਰਸਤੇ ਵਿੱਚ ਸੀ ਤਾਂ 9:12 ਵਜੇ ਰੂਟ ਬਦਲਿਆ: ਸਕੂਲ ਰੋਡ ਨੇ 4 ਹੋਰ ਹੌਰਲਿਕਸ ਲਈ ਹਾਂ ਕਿਹਾ |
| `delivery.changed_by` | Both owners approved | दोनों मालिकों की मंज़ूरी | ਦੋਵਾਂ ਮਾਲਕਾਂ ਦੀ ਮਨਜ਼ੂਰੀ |
| `delivery.count_ok` | Count matched: 9 Horlicks, 13 Good Day | गिनती मिली: 9 हॉर्लिक्स, 13 गुड डे | ਗਿਣਤੀ ਮਿਲੀ: 9 ਹੌਰਲਿਕਸ, 13 ਗੁੱਡ ਡੇ |
| `delivery.count_ok2` | Count matched: 19 Dettol | गिनती मिली: 19 डेटॉल | ਗਿਣਤੀ ਮਿਲੀ: 19 ਡੇਟੋਲ |
| `delivery.call_driver` | Call driver | ड्राइवर को फ़ोन | ਡਰਾਈਵਰ ਨੂੰ ਫ਼ੋਨ |
| `delivery.location_on` | Location shared since 8:58, only during the route | 8:58 से लोकेशन शेयर, सिर्फ़ रूट के दौरान | 8:58 ਤੋਂ ਲੋਕੇਸ਼ਨ ਸ਼ੇਅਰ, ਸਿਰਫ਼ ਰੂਟ ਦੌਰਾਨ |
| `delivery.thursday` | Thursday: Gill Stores to Kaur Provision Store, 4 Bournvita, if Kaur says yes | गुरुवार: गिल स्टोर्स से कौर प्रोविज़न स्टोर, 4 बॉर्नविटा, अगर कौर हाँ कहें | ਵੀਰਵਾਰ: ਗਿੱਲ ਸਟੋਰਜ਼ ਤੋਂ ਕੌਰ ਪ੍ਰੋਵੀਜ਼ਨ ਸਟੋਰ, 4 ਬੌਰਨਵੀਟਾ, ਜੇ ਕੌਰ ਹਾਂ ਕਹੇ |

## 08 What-if

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `whatif.title` | What-if | अगर ऐसा हो | ਜੇ ਇੰਝ ਹੋਵੇ |
| `whatif.sub` | Change one thing and see what expires if nothing moves, and with the plan. | एक चीज़ बदलें और देखें कि कुछ न भेजें तो क्या एक्सपायर होगा, और योजना से क्या। | ਇੱਕ ਚੀਜ਼ ਬਦਲੋ ਅਤੇ ਵੇਖੋ ਕਿ ਕੁਝ ਨਾ ਭੇਜੀਏ ਤਾਂ ਕੀ ਐਕਸਪਾਇਰ ਹੋਵੇਗਾ, ਅਤੇ ਯੋਜਨਾ ਨਾਲ ਕੀ। |
| `whatif.demand` | Demand change | माँग में बदलाव | ਮੰਗ ਵਿੱਚ ਬਦਲਾਅ |
| `whatif.delay` | Delivery delayed | डिलीवरी में देरी | ਡਿਲੀਵਰੀ ਵਿੱਚ ਦੇਰੀ |
| `whatif.closed` | Shop closed this week | इस हफ़्ते दुकान बंद | ਇਸ ਹਫ਼ਤੇ ਦੁਕਾਨ ਬੰਦ |
| `whatif.none` | None | कोई नहीं | ਕੋਈ ਨਹੀਂ |
| `whatif.days` | {n} days | {n} दिन | {n} ਦਿਨ |
| `whatif.result_title` | Expiring on Route 4 in the next 90 days | अगले 90 दिन में रूट 4 पर एक्सपायर | ਅਗਲੇ 90 ਦਿਨਾਂ ਵਿੱਚ ਰੂਟ 4 'ਤੇ ਐਕਸਪਾਇਰ |
| `whatif.nothing` | If nothing moves | अगर कुछ न भेजें | ਜੇ ਕੁਝ ਨਾ ਭੇਜੀਏ |
| `whatif.with_plan` | With the plan | योजना के साथ | ਯੋਜਨਾ ਨਾਲ |
| `whatif.units_l` | units | पीस | ਪੀਸ |
| `whatif.by_item` | By item | सामान के हिसाब से | ਸਮਾਨ ਦੇ ਹਿਸਾਬ ਨਾਲ |
| `whatif.note` | Demand −30% means every shop sells 30% slower. A closed shop can't receive. The planner reruns with the same rules. Synthetic seed, so the numbers show the shape, not a forecast. | माँग −30% यानी हर दुकान 30% धीमे बेचती है। बंद दुकान माल नहीं ले सकती। प्लानर उन्हीं नियमों से फिर चलता है। सिंथेटिक सीड, इसलिए नंबर रुझान दिखाते हैं, अनुमान नहीं। | ਮੰਗ −30% ਮਤਲਬ ਹਰ ਦੁਕਾਨ 30% ਹੌਲੀ ਵੇਚਦੀ ਹੈ। ਬੰਦ ਦੁਕਾਨ ਮਾਲ ਨਹੀਂ ਲੈ ਸਕਦੀ। ਪਲਾਨਰ ਉਹਨਾਂ ਹੀ ਨਿਯਮਾਂ ਨਾਲ ਫਿਰ ਚੱਲਦਾ ਹੈ। ਸਿੰਥੈਟਿਕ ਸੀਡ, ਇਸ ਲਈ ਨੰਬਰ ਰੁਝਾਨ ਦਿਖਾਉਂਦੇ ਹਨ, ਅਨੁਮਾਨ ਨਹੀਂ। |
| `whatif.reset` | Reset | रीसेट | ਰੀਸੈੱਟ |
| `whatif.apply` | Run agent with these | इनके साथ एजेंट चलाएँ | ਇਹਨਾਂ ਨਾਲ ਏਜੰਟ ਚਲਾਓ |
| `whatif.changed_line` | Today, with no changes: ₹5,018 if nothing moves, ₹968 with the full plan (Kaur says yes). This scenario adds ₹107 and ₹1,196, mostly the 7 Bournvita that Kaur can't take. | आज, बिना बदलाव: कुछ न भेजें तो ₹5,018, पूरी योजना से ₹968 (कौर हाँ कहें)। इस हालात में ₹107 और ₹1,196 बढ़ते हैं, ज़्यादातर वो 7 बॉर्नविटा जो कौर नहीं ले सकते। | ਅੱਜ, ਬਿਨਾਂ ਬਦਲਾਅ: ਕੁਝ ਨਾ ਭੇਜੀਏ ਤਾਂ ₹5,018, ਪੂਰੀ ਯੋਜਨਾ ਨਾਲ ₹968 (ਕੌਰ ਹਾਂ ਕਹੇ)। ਇਸ ਹਾਲਤ ਵਿੱਚ ₹107 ਅਤੇ ₹1,196 ਵਧਦੇ ਹਨ, ਜ਼ਿਆਦਾਤਰ ਉਹ 7 ਬੌਰਨਵੀਟਾ ਜੋ ਕੌਰ ਨਹੀਂ ਲੈ ਸਕਦੇ। |
| `whatif.bread_note` | Bread is claimed from the brand either way | ब्रेड दोनों हालात में ब्रांड से क्लेम | ਬ੍ਰੈੱਡ ਦੋਵੇਂ ਹਾਲਾਤਾਂ ਵਿੱਚ ਬ੍ਰਾਂਡ ਤੋਂ ਕਲੇਮ |

## 09 Impact and evals

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `impact.title` | Impact and evals | असर और जाँच | ਅਸਰ ਅਤੇ ਜਾਂਚ |
| `impact.sub` | How well each part works, and where every number comes from. | हर हिस्सा कितना अच्छा काम करता है, और हर नंबर कहाँ से आया। | ਹਰ ਹਿੱਸਾ ਕਿੰਨਾ ਵਧੀਆ ਕੰਮ ਕਰਦਾ ਹੈ, ਅਤੇ ਹਰ ਨੰਬਰ ਕਿੱਥੋਂ ਆਇਆ। |
| `impact.export` | Download results | नतीजे डाउनलोड | ਨਤੀਜੇ ਡਾਊਨਲੋਡ |
| `impact.s_route` | This route this week | इस हफ़्ते यह रूट | ਇਸ ਹਫ਼ਤੇ ਇਹ ਰੂਟ |
| `impact.route_line` | ₹3,122 of stock kept from expiry (₹4,050 if Kaur says yes), 41 units moved today, 1 brand claim for ₹272. | ₹3,122 का स्टॉक एक्सपायरी से बचा (कौर हाँ कहें तो ₹4,050), आज 41 पीस गए, ₹272 का 1 ब्रांड क्लेम। | ₹3,122 ਦਾ ਸਟਾਕ ਐਕਸਪਾਇਰੀ ਤੋਂ ਬਚਿਆ (ਕੌਰ ਹਾਂ ਕਹੇ ਤਾਂ ₹4,050), ਅੱਜ 41 ਪੀਸ ਗਏ, ₹272 ਦਾ 1 ਬ੍ਰਾਂਡ ਕਲੇਮ। |
| `impact.s_capture` | Capture: what the customer says to a saved bill | कैप्चर: ग्राहक की बात से सेव बिल तक | ਕੈਪਚਰ: ਗਾਹਕ ਦੀ ਗੱਲ ਤੋਂ ਸੇਵ ਬਿੱਲ ਤੱਕ |
| `impact.s_capture_src` | backend/evals/results/capture_rules.json · 300 synthetic bills (224 UPI, 76 cash) · rule parser · seed 7 | backend/evals/results/capture_rules.json · 300 सिंथेटिक बिल (224 UPI, 76 नकद) · रूल पार्सर · सीड 7 | backend/evals/results/capture_rules.json · 300 ਸਿੰਥੈਟਿਕ ਬਿੱਲ (224 UPI, 76 ਨਕਦ) · ਰੂਲ ਪਾਰਸਰ · ਸੀਡ 7 |
| `impact.f1` | Item F1 | आइटम F1 | ਆਈਟਮ F1 |
| `impact.precision` | Precision | प्रिसिज़न | ਪ੍ਰਿਸੀਜ਼ਨ |
| `impact.recall` | Recall | रिकॉल | ਰਿਕਾਲ |
| `impact.silent` | UPI bills saved wrong without anyone noticing | बिना पता चले गलत सेव हुए UPI बिल | ਬਿਨਾਂ ਪਤਾ ਲੱਗੇ ਗਲਤ ਸੇਵ ਹੋਏ UPI ਬਿੱਲ |
| `impact.no_check` | without the checksum | चेकसम के बिना | ਚੈਕਸਮ ਤੋਂ ਬਿਨਾਂ |
| `impact.with_check` | with the checksum | चेकसम के साथ | ਚੈਕਸਮ ਨਾਲ |
| `impact.of_n` | of {n} | {n} में से | {n} ਵਿੱਚੋਂ |
| `impact.flagged_n` | {n} asked the owner instead | {n} में मालिक से पूछा | {n} ਵਿੱਚ ਮਾਲਕ ਨੂੰ ਪੁੱਛਿਆ |
| `impact.capture_note` | The checksum is the amount paid by UPI: when the items don't add up, the owner answers one tap instead of a wrong bill being saved. | चेकसम UPI से दी गई रकम है: सामान का जोड़ न मिले तो गलत बिल सेव होने की जगह मालिक एक टैप में जवाब देता है। | ਚੈਕਸਮ UPI ਨਾਲ ਦਿੱਤੀ ਰਕਮ ਹੈ: ਸਮਾਨ ਦਾ ਜੋੜ ਨਾ ਮਿਲੇ ਤਾਂ ਗਲਤ ਬਿੱਲ ਸੇਵ ਹੋਣ ਦੀ ਥਾਂ ਮਾਲਕ ਇੱਕ ਟੈਪ ਵਿੱਚ ਜਵਾਬ ਦਿੰਦਾ ਹੈ। |
| `impact.s_back` | Backtest: 90 days on 40 simulated shops | बैकटेस्ट: 40 सिम्युलेटेड दुकानों पर 90 दिन | ਬੈਕਟੈਸਟ: 40 ਸਿਮੂਲੇਟਿਡ ਦੁਕਾਨਾਂ 'ਤੇ 90 ਦਿਨ |
| `impact.s_back_src` | backend/evals/results/backtest.json · mean of 5 seeds · simulated owner answers | backend/evals/results/backtest.json · 5 सीड का औसत · सिम्युलेटेड जवाब | backend/evals/results/backtest.json · 5 ਸੀਡ ਦੀ ਔਸਤ · ਸਿਮੂਲੇਟਿਡ ਜਵਾਬ |
| `impact.expired_value` | Expired stock value | एक्सपायर स्टॉक की कीमत | ਐਕਸਪਾਇਰ ਸਟਾਕ ਦੀ ਕੀਮਤ |
| `impact.baseline` | without Stockbridge | Stockbridge के बिना | Stockbridge ਤੋਂ ਬਿਨਾਂ |
| `impact.stockbridge` | with Stockbridge | Stockbridge के साथ | Stockbridge ਨਾਲ |
| `impact.pct` | {n}% less | {n}% कम | {n}% ਘੱਟ |
| `impact.lost_sales` | Lost sales value | छूटी बिक्री की कीमत | ਛੁੱਟੀ ਵਿਕਰੀ ਦੀ ਕੀਮਤ |
| `impact.moves` | Moves made | मूव किए | ਮੂਵ ਕੀਤੇ |
| `impact.requests` | Questions to owners | मालिकों से सवाल | ਮਾਲਕਾਂ ਨੂੰ ਸਵਾਲ |
| `impact.claims` | Brand claims | ब्रांड क्लेम | ਬ੍ਰਾਂਡ ਕਲੇਮ |
| `impact.back_note` | Same shops, same demand, same expiry dates; the only change is whether the agent runs each week. | वही दुकानें, वही माँग, वही एक्सपायरी; फ़र्क बस इतना कि एजेंट हर हफ़्ते चलता है या नहीं। | ਉਹੀ ਦੁਕਾਨਾਂ, ਉਹੀ ਮੰਗ, ਉਹੀ ਐਕਸਪਾਇਰੀ; ਫ਼ਰਕ ਬੱਸ ਇਹ ਕਿ ਏਜੰਟ ਹਰ ਹਫ਼ਤੇ ਚੱਲਦਾ ਹੈ ਜਾਂ ਨਹੀਂ। |
| `impact.s_speech` | Real speech | असली आवाज़ | ਅਸਲੀ ਆਵਾਜ਼ |
| `impact.team_clips` | Team-recorded clips | टीम की रिकॉर्डिंग | ਟੀਮ ਦੀ ਰਿਕਾਰਡਿੰਗ |
| `impact.pending` | Pending, no claim made | बाकी, कोई दावा नहीं | ਬਾਕੀ, ਕੋਈ ਦਾਅਵਾ ਨਹੀਂ |
| `impact.speech_empty` | 30 clips recorded by the team (not real shop counters) are due on 4 Dec. This section then shows item F1 and the silent-wrong rate with and without the checksum, with the sample size. | टीम के रिकॉर्ड किए 30 क्लिप (असली दुकान नहीं) 4 दिसंबर तक आएँगे। तब यहाँ चेकसम के साथ और बिना आइटम F1 और गलत बिल दर, सैंपल साइज़ के साथ दिखेगी। | ਟੀਮ ਦੇ ਰਿਕਾਰਡ ਕੀਤੇ 30 ਕਲਿੱਪ (ਅਸਲ ਦੁਕਾਨ ਨਹੀਂ) 4 ਦਸੰਬਰ ਤੱਕ ਆਉਣਗੇ। ਫਿਰ ਇੱਥੇ ਚੈਕਸਮ ਨਾਲ ਅਤੇ ਬਿਨਾਂ ਆਈਟਮ F1 ਅਤੇ ਗਲਤ ਬਿੱਲ ਦਰ, ਸੈਂਪਲ ਸਾਈਜ਼ ਨਾਲ ਦਿਸੇਗੀ। |
| `impact.slot_f1` | Item F1: none yet | आइटम F1: अभी नहीं | ਆਈਟਮ F1: ਹਾਲੇ ਨਹੀਂ |
| `impact.slot_silent` | Silent-wrong rate: none yet | गलत बिल दर: अभी नहीं | ਗਲਤ ਬਿੱਲ ਦਰ: ਹਾਲੇ ਨਹੀਂ |
| `impact.slot_n_clips` | Clips: 0 of 30 | क्लिप: 30 में से 0 | ਕਲਿੱਪ: 30 ਵਿੱਚੋਂ 0 |
| `impact.s_latency` | Latency | लगने वाला समय | ਲੱਗਣ ਵਾਲਾ ਸਮਾਂ |
| `impact.latency_empty` | Speech to saved bill, and agent re-plan time, are logged from prompt 17. Until then this page makes no speed claim. | आवाज़ से सेव बिल तक, और एजेंट की दोबारा योजना का समय, प्रॉम्प्ट 17 से दर्ज होगा। तब तक यह पेज रफ़्तार का कोई दावा नहीं करता। | ਆਵਾਜ਼ ਤੋਂ ਸੇਵ ਬਿੱਲ ਤੱਕ, ਅਤੇ ਏਜੰਟ ਦੀ ਮੁੜ ਯੋਜਨਾ ਦਾ ਸਮਾਂ, ਪ੍ਰੌਂਪਟ 17 ਤੋਂ ਦਰਜ ਹੋਵੇਗਾ। ਉਦੋਂ ਤੱਕ ਇਹ ਪੰਨਾ ਰਫ਼ਤਾਰ ਦਾ ਕੋਈ ਦਾਅਵਾ ਨਹੀਂ ਕਰਦਾ। |

## 10 Settings

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `settings.title` | Settings | सेटिंग्स | ਸੈਟਿੰਗਾਂ |
| `settings.sub` | The rules the agent follows, consent from each shop, and who can sign in. | एजेंट के नियम, हर दुकान की सहमति, और कौन लॉग इन कर सकता है। | ਏਜੰਟ ਦੇ ਨਿਯਮ, ਹਰ ਦੁਕਾਨ ਦੀ ਸਹਿਮਤੀ, ਅਤੇ ਕੌਣ ਲੌਗ ਇਨ ਕਰ ਸਕਦਾ ਹੈ। |
| `settings.s_policy` | Policy | नीति | ਨੀਤੀ |
| `settings.p_return` | Return window | वापसी अवधि | ਵਾਪਸੀ ਮਿਆਦ |
| `settings.p_return_d` | We take stock back until this many days before expiry | एक्सपायरी से इतने दिन पहले तक हम स्टॉक वापस लेते हैं | ਐਕਸਪਾਇਰੀ ਤੋਂ ਇੰਨੇ ਦਿਨ ਪਹਿਲਾਂ ਤੱਕ ਅਸੀਂ ਸਟਾਕ ਵਾਪਸ ਲੈਂਦੇ ਹਾਂ |
| `settings.p_minsell` | Days left to sell | बेचने के बचे दिन | ਵੇਚਣ ਦੇ ਬਚੇ ਦਿਨ |
| `settings.p_minsell_d` | Never send stock with fewer days than this left at the receiver | इससे कम दिन बचे हों तो स्टॉक कभी न भेजें | ਇਸ ਤੋਂ ਘੱਟ ਦਿਨ ਬਚੇ ਹੋਣ ਤਾਂ ਸਟਾਕ ਕਦੇ ਨਾ ਭੇਜੋ |
| `settings.p_clear` | Clearance price | क्लियरेंस दाम | ਕਲੀਅਰੈਂਸ ਕੀਮਤ |
| `settings.p_clear_d` | Shop-to-shop price as a share of our price | दुकान से दुकान दाम, हमारे दाम का हिस्सा | ਦੁਕਾਨ ਤੋਂ ਦੁਕਾਨ ਕੀਮਤ, ਸਾਡੀ ਕੀਮਤ ਦਾ ਹਿੱਸਾ |
| `settings.p_horizon` | Look ahead | आगे कितना देखें | ਅੱਗੇ ਕਿੰਨਾ ਵੇਖੀਏ |
| `settings.p_horizon_d` | Only act on stock that expires within this many days | सिर्फ़ इतने दिन में एक्सपायर होने वाले स्टॉक पर काम | ਸਿਰਫ਼ ਇੰਨੇ ਦਿਨਾਂ ਵਿੱਚ ਐਕਸਪਾਇਰ ਹੋਣ ਵਾਲੇ ਸਟਾਕ 'ਤੇ ਕੰਮ |
| `settings.p_ask` | Remind after | इतने बाद याद दिलाएँ | ਇੰਨੇ ਬਾਅਦ ਯਾਦ ਕਰਾਓ |
| `settings.p_ask_d` | Send the WhatsApp reminder if an owner hasn't answered | मालिक ने जवाब न दिया हो तो व्हाट्सऐप पर याद दिलाएँ | ਮਾਲਕ ਨੇ ਜਵਾਬ ਨਾ ਦਿੱਤਾ ਹੋਵੇ ਤਾਂ ਵਟਸਐਪ 'ਤੇ ਯਾਦ ਕਰਾਓ |
| `settings.days_v` | {n} days | {n} दिन | {n} ਦਿਨ |
| `settings.hours_v` | {n} hours | {n} घंटे | {n} ਘੰਟੇ |
| `settings.pct_v` | {n}% | {n}% | {n}% |
| `settings.save` | Save policy | नीति सेव करें | ਨੀਤੀ ਸੇਵ ਕਰੋ |
| `settings.s_consent` | Consent records | सहमति रिकॉर्ड | ਸਹਿਮਤੀ ਰਿਕਾਰਡ |
| `settings.c_shop` | Shop | दुकान | ਦੁਕਾਨ |
| `settings.c_mic` | Counter mic | काउंटर माइक | ਕਾਊਂਟਰ ਮਾਈਕ |
| `settings.c_notif` | Payment alerts | पेमेंट सूचना | ਪੇਮੈਂਟ ਸੂਚਨਾ |
| `settings.c_by` | Recorded by | किसने दर्ज किया | ਕਿਸਨੇ ਦਰਜ ਕੀਤਾ |
| `settings.c_on` | Given {d} | {d} को दी | {d} ਨੂੰ ਦਿੱਤੀ |
| `settings.c_off` | Not given | नहीं दी | ਨਹੀਂ ਦਿੱਤੀ |
| `settings.c_manual` | Manual mode only | सिर्फ़ मैनुअल मोड | ਸਿਰਫ਼ ਮੈਨੂਅਲ ਮੋਡ |
| `settings.c_owner` | Owner, in the shop app | मालिक, शॉप ऐप में | ਮਾਲਕ, ਸ਼ਾਪ ਐਪ ਵਿੱਚ |
| `settings.c_helper` | JanAI Café helper with the owner | मालिक के साथ JanAI Café हेल्पर | ਮਾਲਕ ਨਾਲ JanAI Café ਹੈਲਪਰ |
| `settings.c_note` | Audio is processed and deleted, never stored. An owner can withdraw consent in the shop app at any time. | आवाज़ प्रोसेस होकर मिटा दी जाती है, कभी रखी नहीं जाती। मालिक शॉप ऐप में कभी भी सहमति वापस ले सकते हैं। | ਆਵਾਜ਼ ਪ੍ਰੋਸੈੱਸ ਹੋ ਕੇ ਮਿਟਾ ਦਿੱਤੀ ਜਾਂਦੀ ਹੈ, ਕਦੇ ਰੱਖੀ ਨਹੀਂ ਜਾਂਦੀ। ਮਾਲਕ ਸ਼ਾਪ ਐਪ ਵਿੱਚ ਕਦੇ ਵੀ ਸਹਿਮਤੀ ਵਾਪਸ ਲੈ ਸਕਦੇ ਹਨ। |
| `settings.s_users` | Who can sign in | कौन लॉग इन कर सकता है | ਕੌਣ ਲੌਗ ਇਨ ਕਰ ਸਕਦਾ ਹੈ |
| `settings.u_owner` | Owner | मालिक | ਮਾਲਕ |
| `settings.u_staff` | Staff | स्टाफ़ | ਸਟਾਫ਼ |
| `settings.u_helper` | Helper | हेल्पर | ਹੈਲਪਰ |
| `settings.u_owner_d` | Runs the agent, changes policy | एजेंट चलाते हैं, नीति बदलते हैं | ਏਜੰਟ ਚਲਾਉਂਦੇ ਹਨ, ਨੀਤੀ ਬਦਲਦੇ ਹਨ |
| `settings.u_staff_d` | Dispatch: sees routes and approvals | डिस्पैच: रूट और मंज़ूरियाँ देखते हैं | ਡਿਸਪੈਚ: ਰੂਟ ਅਤੇ ਮਨਜ਼ੂਰੀਆਂ ਵੇਖਦੇ ਹਨ |
| `settings.u_helper_d` | JanAI Café: onboards shops, weekly stock check | JanAI Café: दुकान जोड़ना, हफ़्ते की स्टॉक जाँच | JanAI Café: ਦੁਕਾਨ ਜੋੜਨਾ, ਹਫ਼ਤੇ ਦੀ ਸਟਾਕ ਜਾਂਚ |
| `settings.u_note` | The prototype has a demo login only. Adding users and roles comes after the prototype round. | प्रोटोटाइप में सिर्फ़ डेमो लॉगिन है। यूज़र और रोल जोड़ना प्रोटोटाइप राउंड के बाद। | ਪ੍ਰੋਟੋਟਾਈਪ ਵਿੱਚ ਸਿਰਫ਼ ਡੈਮੋ ਲੌਗਇਨ ਹੈ। ਯੂਜ਼ਰ ਅਤੇ ਰੋਲ ਜੋੜਨਾ ਪ੍ਰੋਟੋਟਾਈਪ ਰਾਊਂਡ ਤੋਂ ਬਾਅਦ। |

## States and motion

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `states.title` | States and motion | स्थितियाँ और मोशन | ਸਥਿਤੀਆਂ ਅਤੇ ਮੋਸ਼ਨ |
| `states.sub` | How each page looks when empty, loading, failing or done, and how things move. | हर पेज खाली, लोड होते, गड़बड़ या पूरा होने पर कैसा दिखता है, और चीज़ें कैसे हिलती हैं। | ਹਰ ਪੰਨਾ ਖ਼ਾਲੀ, ਲੋਡ ਹੁੰਦੇ, ਗੜਬੜ ਜਾਂ ਪੂਰਾ ਹੋਣ 'ਤੇ ਕਿਹੋ ਜਿਹਾ ਦਿਸਦਾ ਹੈ, ਅਤੇ ਚੀਜ਼ਾਂ ਕਿਵੇਂ ਹਿੱਲਦੀਆਂ ਹਨ। |
| `states.h_empty` | Empty | खाली | ਖ਼ਾਲੀ |
| `states.empty_title` | No lots at risk on Route 4 | रूट 4 पर कोई जोखिम वाला लॉट नहीं | ਰੂਟ 4 'ਤੇ ਕੋਈ ਜੋਖਮ ਵਾਲਾ ਲਾਟ ਨਹੀਂ |
| `states.empty_body` | Every lot sells before expiry at today's rates. The agent checks again after each sale. | आज की बिक्री से हर लॉट एक्सपायरी से पहले बिकेगा। एजेंट हर बिक्री के बाद फिर जाँचता है। | ਅੱਜ ਦੀ ਵਿਕਰੀ ਨਾਲ ਹਰ ਲਾਟ ਐਕਸਪਾਇਰੀ ਤੋਂ ਪਹਿਲਾਂ ਵਿਕੇਗਾ। ਏਜੰਟ ਹਰ ਵਿਕਰੀ ਤੋਂ ਬਾਅਦ ਫਿਰ ਜਾਂਚਦਾ ਹੈ। |
| `states.loading` | Loading the route twin | रूट ट्विन लोड हो रहा है | ਰੂਟ ਟਵਿਨ ਲੋਡ ਹੋ ਰਿਹਾ ਹੈ |
| `states.h_error` | Error and stale | गड़बड़ और पुराना डेटा | ਗੜਬੜ ਅਤੇ ਪੁਰਾਣਾ ਡੇਟਾ |
| `states.error_title` | Couldn't reach the server | सर्वर से जुड़ नहीं पाए | ਸਰਵਰ ਨਾਲ ਜੁੜ ਨਹੀਂ ਸਕੇ |
| `states.error_body` | Showing the twin from 10:41. Approvals and new runs wait until we're back. | 10:41 का ट्विन दिखा रहे हैं। मंज़ूरियाँ और नए रन तब तक रुके रहेंगे। | 10:41 ਦਾ ਟਵਿਨ ਦਿਖਾ ਰਹੇ ਹਾਂ। ਮਨਜ਼ੂਰੀਆਂ ਅਤੇ ਨਵੇਂ ਰਨ ਉਦੋਂ ਤੱਕ ਰੁਕੇ ਰਹਿਣਗੇ। |
| `states.retry` | Try again | फिर कोशिश करें | ਫਿਰ ਕੋਸ਼ਿਸ਼ ਕਰੋ |
| `states.stale` | Live updates paused | लाइव अपडेट रुके | ਲਾਈਵ ਅੱਪਡੇਟ ਰੁਕੇ |
| `states.stale_body` | Reconnecting. Numbers on this page are from 10:41. | फिर जुड़ रहे हैं। इस पेज के नंबर 10:41 के हैं। | ਫਿਰ ਜੁੜ ਰਹੇ ਹਾਂ। ਇਸ ਪੰਨੇ ਦੇ ਨੰਬਰ 10:41 ਦੇ ਹਨ। |
| `states.h_success` | Success and running | पूरा और चल रहा | ਪੂਰਾ ਅਤੇ ਚੱਲ ਰਿਹਾ |
| `states.toast` | School Road Store said yes to 6 Horlicks | स्कूल रोड स्टोर ने 6 हॉर्लिक्स के लिए हाँ कहा | ਸਕੂਲ ਰੋਡ ਸਟੋਰ ਨੇ 6 ਹੌਰਲਿਕਸ ਲਈ ਹਾਂ ਕਿਹਾ |
| `states.toast_view` | View | देखें | ਵੇਖੋ |
| `states.run_running` | Agent is running: planning moves | एजेंट चल रहा है: मूव बना रहा है | ਏਜੰਟ ਚੱਲ ਰਿਹਾ ਹੈ: ਮੂਵ ਬਣਾ ਰਿਹਾ ਹੈ |
| `states.h_fallback` | Planner fallback | प्लानर बैकअप | ਪਲਾਨਰ ਬੈਕਅੱਪ |
| `states.fallback_note` | Shown in the trace and in the run's status. Owners are asked exactly as before; nothing commits without both yeses. | ट्रेस और रन की स्थिति में दिखता है। मालिकों से पहले जैसे ही पूछा जाता है; दोनों की हाँ बिना कुछ पक्का नहीं। | ਟ੍ਰੇਸ ਅਤੇ ਰਨ ਦੀ ਸਥਿਤੀ ਵਿੱਚ ਦਿਸਦਾ ਹੈ। ਮਾਲਕਾਂ ਨੂੰ ਪਹਿਲਾਂ ਵਾਂਗ ਹੀ ਪੁੱਛਿਆ ਜਾਂਦਾ ਹੈ; ਦੋਵਾਂ ਦੀ ਹਾਂ ਬਿਨਾਂ ਕੁਝ ਪੱਕਾ ਨਹੀਂ। |
| `states.h_motion` | Motion | मोशन | ਮੋਸ਼ਨ |
| `states.reduced` | Reduced motion: 150 ms fade | कम मोशन: 150 ms फ़ेड | ਘੱਟ ਮੋਸ਼ਨ: 150 ms ਫ਼ੇਡ |
| `states.m_what` | What changes | क्या बदलता है | ਕੀ ਬਦਲਦਾ ਹੈ |
| `states.m_how` | How it moves | कैसे हिलता है | ਕਿਵੇਂ ਹਿੱਲਦਾ ਹੈ |
| `states.m_reduced` | Reduced motion | कम मोशन | ਘੱਟ ਮੋਸ਼ਨ |
| `states.m_fade` | Cross-fade 150 ms | क्रॉस-फ़ेड 150 ms | ਕ੍ਰਾਸ-ਫ਼ੇਡ 150 ms |
| `states.m_count` | A number changes | नंबर बदलता है | ਨੰਬਰ ਬਦਲਦਾ ਹੈ |
| `states.m_count_how` | Counts to the new value, effects default, no overshoot | नए नंबर तक गिनती, बिना उछाल | ਨਵੇਂ ਨੰਬਰ ਤੱਕ ਗਿਣਤੀ, ਬਿਨਾਂ ਉਛਾਲ |
| `states.m_reorder` | A table re-sorts | टेबल का क्रम बदलता है | ਟੇਬਲ ਦਾ ਕ੍ਰਮ ਬਦਲਦਾ ਹੈ |
| `states.m_reorder_how` | Rows slide to new places (layout animation, spatial default) | पंक्तियाँ नई जगह खिसकती हैं | ਕਤਾਰਾਂ ਨਵੀਂ ਥਾਂ ਖਿਸਕਦੀਆਂ ਹਨ |
| `states.m_reflow` | The plan re-flows | योजना बदलती है | ਯੋਜਨਾ ਬਦਲਦੀ ਹੈ |
| `states.m_reflow_how` | Declined line fades to dashed, new lines draw in left to right (spatial slow), widths ease to new units | ना वाली लाइन डैश बनती है, नई लाइनें बाएँ से दाएँ खिंचती हैं | ਨਾਂਹ ਵਾਲੀ ਲਾਈਨ ਡੈਸ਼ ਬਣਦੀ ਹੈ, ਨਵੀਆਂ ਲਾਈਨਾਂ ਖੱਬੇ ਤੋਂ ਸੱਜੇ ਖਿੱਚਦੀਆਂ ਹਨ |
| `states.m_answer` | An owner answers | मालिक जवाब देता है | ਮਾਲਕ ਜਵਾਬ ਦਿੰਦਾ ਹੈ |
| `states.m_answer_how` | Gate icon morphs from clock to tick or cross, row tint cross-fades (effects default) | घड़ी का आइकन टिक या क्रॉस बनता है | ਘੜੀ ਦਾ ਆਈਕਨ ਟਿੱਕ ਜਾਂ ਕ੍ਰਾਸ ਬਣਦਾ ਹੈ |
| `states.m_trace` | A trace step arrives | नया ट्रेस कदम आता है | ਨਵਾਂ ਟ੍ਰੇਸ ਕਦਮ ਆਉਂਦਾ ਹੈ |
| `states.m_trace_how` | Pushes in at the bottom (spatial default); no looping motion | नीचे जुड़ता है; कोई लूप नहीं | ਹੇਠਾਂ ਜੁੜਦਾ ਹੈ; ਕੋਈ ਲੂਪ ਨਹੀਂ |
| `states.m_replan_route` | The route changes | रूट बदलता है | ਰੂਟ ਬਦਲਦਾ ਹੈ |
| `states.m_replan_route_how` | Changed stops tint tertiary, old count struck, new count rolls in | बदले स्टॉप रंगीन, पुरानी गिनती कटी, नई आती है | ਬਦਲੇ ਸਟਾਪ ਰੰਗੀਨ, ਪੁਰਾਣੀ ਗਿਣਤੀ ਕੱਟੀ, ਨਵੀਂ ਆਉਂਦੀ ਹੈ |
