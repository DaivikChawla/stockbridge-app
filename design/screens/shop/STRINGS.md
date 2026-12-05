# Shop app strings

> **Out of date (5 Dec 2026).** These strings were written for the p08 to p10 mock-ups, Hindi-first with Punjabi. Punjabi was removed (ADR-020) and the product is English-first. The live strings are the app resources (`values/`, `values-hi/`) and `web/messages/en.json`; those win.

Generated from `src/strings.js` by `node design/screens/shop/src/strings-md.mjs`. Do not edit by hand.

**Hindi and Punjabi need native review** before they ship. Punjabi is written for the shared strings and the three language-variant screens (Home, Counter, Requests); "–" means not written yet (prompt 18 adds it to `values-pa/`). Keys become Android string names as `<screen>_<key>`.

## Shared

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `common_shop` | Sharma General Store | शर्मा जनरल स्टोर | ਸ਼ਰਮਾ ਜਨਰਲ ਸਟੋਰ |
| `common_shop_bansal` | Bansal Kirana | बंसल किराना | ਬੰਸਲ ਕਿਰਿਆਨਾ |
| `common_distributor` | Gupta Distributors | गुप्ता डिस्ट्रीब्यूटर्स | ਗੁਪਤਾ ਡਿਸਟ੍ਰੀਬਿਊਟਰਜ਼ |
| `common_back` | Back | वापस | ਵਾਪਸ |
| `common_next` | Next | आगे | ਅੱਗੇ |
| `common_listen` | Listen | सुनें | ਸੁਣੋ |
| `common_retry` | Try again | फिर कोशिश करें | ਫਿਰ ਕੋਸ਼ਿਸ਼ ਕਰੋ |
| `common_later` | Later | बाद में | ਬਾਅਦ ਵਿੱਚ |
| `common_simulated` | Simulated | सिम्युलेटेड | ਸਿਮੂਲੇਟਿਡ |
| `common_today` | Today | आज | ਅੱਜ |
| `common_more` | More | और | ਹੋਰ |
| `common_search` | Search items | सामान खोजें | ਸਾਮਾਨ ਲੱਭੋ |
| `common_loading` | Loading… | ला रहे हैं… | ਲਿਆ ਰਹੇ ਹਾਂ… |
| `common_each` | {price} each | {price} का एक | {price} ਦਾ ਇੱਕ |
| `common_date_today` | Friday, 27 Nov | शुक्रवार, 27 नवंबर | ਸ਼ੁੱਕਰਵਾਰ, 27 ਨਵੰਬਰ |

## Navigation bar

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `nav_home` | Home | होम | ਹੋਮ |
| `nav_counter` | Counter | काउंटर | ਕਾਊਂਟਰ |
| `nav_requests` | Requests | अनुरोध | ਬੇਨਤੀਆਂ |
| `nav_stock` | Stock | स्टॉक | ਸਟਾਕ |
| `nav_bills` | Bills | बिल | ਬਿੱਲ |

## Item names (as owners say them)

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `item_parle_g_10` | Parle-G | पारले-जी | ਪਾਰਲੇ-ਜੀ |
| `item_parle_g_50` | Parle-G family pack | पारले-जी फ़ैमिली पैक | ਪਾਰਲੇ-ਜੀ ਫ਼ੈਮਿਲੀ ਪੈਕ |
| `item_surf` | Surf Excel | सर्फ़ एक्सेल | ਸਰਫ਼ ਐਕਸਲ |
| `item_goodday` | Good Day | गुड डे | ਗੁੱਡ ਡੇ |
| `item_maggi` | Maggi 70 g | मैगी 70 ग्राम | ਮੈਗੀ 70 ਗ੍ਰਾਮ |
| `item_lays` | Lay's | लेज़ | ਲੇਅਜ਼ |
| `item_dairymilk` | Dairy Milk | डेयरी मिल्क | ਡੇਅਰੀ ਮਿਲਕ |
| `item_tata_salt` | Tata Salt 1 kg | टाटा नमक 1 किलो | ਟਾਟਾ ਨਮਕ 1 ਕਿੱਲੋ |
| `item_horlicks` | Horlicks 500 g | हॉर्लिक्स 500 ग्राम | ਹੌਰਲਿਕਸ 500 ਗ੍ਰਾਮ |
| `item_bread` | Britannia Bread 400 g | ब्रिटानिया ब्रेड 400 ग्राम | ਬ੍ਰਿਟਾਨੀਆ ਬ੍ਰੈੱਡ 400 ਗ੍ਰਾਮ |
| `item_goodday_20` | Good Day ₹20 pack | गुड डे ₹20 पैक | ਗੁੱਡ ਡੇ ₹20 ਪੈਕ |
| `item_atta` | Aashirvaad Atta 5 kg | आशीर्वाद आटा 5 किलो | ਆਸ਼ੀਰਵਾਦ ਆਟਾ 5 ਕਿੱਲੋ |
| `item_surf_20` | Surf Excel ₹20 pack | सर्फ़ एक्सेल ₹20 पैक | ਸਰਫ਼ ਐਕਸਲ ₹20 ਪੈਕ |
| `item_pack_10` | ₹10 pack | ₹10 वाला | ₹10 ਵਾਲਾ |
| `item_pack_20` | ₹20 pack | ₹20 वाला | ₹20 ਵਾਲਾ |
| `item_pack_unsure` | ₹10 or ₹20? | ₹10 या ₹20? | ₹10 ਜਾਂ ₹20? |
| `item_small` | small | छोटा | ਛੋਟਾ |

## 01 Onboarding

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `onboard_lang_title` | Choose your language | अपनी भाषा चुनें | ਆਪਣੀ ਭਾਸ਼ਾ ਚੁਣੋ |
| `onboard_lang_speaking` | Reading this out loud | यह बोलकर सुनाया जा रहा है | ਇਹ ਬੋਲ ਕੇ ਸੁਣਾਇਆ ਜਾ ਰਿਹਾ ਹੈ |
| `onboard_lang_change_later` | You can change this later in Settings. | बाद में सेटिंग में बदल सकते हैं। | ਬਾਅਦ ਵਿੱਚ ਸੈਟਿੰਗ ਵਿੱਚ ਬਦਲ ਸਕਦੇ ਹੋ। |
| `onboard_step` | Step {n} of {of} | {of} में से {n} | {of} ਵਿੱਚੋਂ {n} |
| `onboard_mic_title` | Let the phone listen at the counter? | फ़ोन को काउंटर पर सुनने दें? | ਫ਼ੋਨ ਨੂੰ ਕਾਊਂਟਰ 'ਤੇ ਸੁਣਨ ਦੇਈਏ? |
| `onboard_mic_body` | To make bills by itself, this phone listens at the counter. Voices become text; the audio is never stored. | बिल अपने-आप बनाने के लिए यह फ़ोन काउंटर पर सुनता है। आवाज़ से सिर्फ़ टेक्स्ट बनता है, आवाज़ रखी नहीं जाती। | – |
| `onboard_mic_fact1` | It listens only while Auto mode is on. You see a green mic when it does. | सिर्फ़ ऑटो मोड चालू होने पर सुनता है। तब हरा माइक दिखता है। | – |
| `onboard_mic_fact2` | Audio is turned into text and deleted. | आवाज़ टेक्स्ट बनते ही मिटा दी जाती है। | – |
| `onboard_mic_fact3` | Turn it off any time from Settings. | सेटिंग से कभी भी बंद कर सकते हैं। | – |
| `onboard_mic_yes` | Allow the microphone | माइक की इजाज़त दें | – |
| `onboard_mic_no` | No, add items by hand | नहीं, सामान हाथ से जोड़ें | – |
| `onboard_notif_title` | Read UPI payment alerts? | UPI पेमेंट के मैसेज पढ़ें? | – |
| `onboard_notif_body` | When a customer pays by UPI, your PhonePe, Google Pay, Paytm or BHIM app shows an alert. We read only the amount, to close the bill. | ग्राहक UPI से पैसे दे तो PhonePe, Google Pay, Paytm या BHIM का मैसेज आता है। बिल बंद करने के लिए हम सिर्फ़ रकम पढ़ते हैं। | – |
| `onboard_notif_fact1` | Only payment alerts. No chats, no OTPs, no other apps. | सिर्फ़ पेमेंट के मैसेज। चैट, OTP या दूसरे ऐप नहीं। | – |
| `onboard_notif_fact2` | Android will open a settings page. Turn on Stockbridge there. | Android एक सेटिंग पेज खोलेगा, वहाँ Stockbridge चालू करें। | – |
| `onboard_notif_yes` | Open settings | सेटिंग खोलें | – |
| `onboard_notif_no` | No, type the amount by hand | नहीं, रकम हाथ से डालें | – |
| `onboard_data_title` | What we keep, and who sees it | हम क्या रखते हैं, कौन देखता है | – |
| `onboard_data_keep` | We keep your bills, stock and khata, so the app works on any phone. | आपके बिल, स्टॉक और खाता रखते हैं, ताकि ऐप किसी भी फ़ोन पर चले। | – |
| `onboard_data_who` | You and your distributor, Gupta Distributors, see your stock. | आपका स्टॉक आप और आपके डिस्ट्रीब्यूटर, गुप्ता डिस्ट्रीब्यूटर्स, देखते हैं। | – |
| `onboard_data_others` | No other shop ever sees your sales. You never see theirs. | कोई दूसरी दुकान आपकी बिक्री कभी नहीं देखती। आप भी उनकी नहीं देखते। | – |
| `onboard_data_voice` | Voices are never stored. | आवाज़ कभी रखी नहीं जाती। | – |
| `onboard_data_delete` | Ask your distributor or helper to delete it any time. | कभी भी डिस्ट्रीब्यूटर या हेल्पर से डेटा हटवा सकते हैं। | – |
| `onboard_data_yes` | OK, continue | ठीक है, आगे चलें | – |
| `onboard_who_title` | Who is setting up? | सेटअप कौन कर रहा है? | – |
| `onboard_who_self` | I am, the owner | मैं खुद, दुकान का मालिक | – |
| `onboard_who_helper` | A JanAI Café helper | JanAI Café के हेल्पर | – |
| `onboard_helper_id` | Helper ID | हेल्पर ID | – |
| `onboard_shop_name` | Shop name | दुकान का नाम | – |
| `onboard_owner_phone` | Owner's phone | मालिक का फ़ोन | – |
| `onboard_helper_note` | The helper's ID is saved with this setup. | इस सेटअप के साथ हेल्पर का ID सेव होगा। | – |
| `onboard_cat_title` | Load your items | अपना सामान लोड करें | – |
| `onboard_cat_body` | Take a photo of one bill from your distributor. We read the items and prices from it. | डिस्ट्रीब्यूटर के किसी एक बिल की फ़ोटो लें। उससे सामान और दाम पढ़ लेंगे। | – |
| `onboard_cat_sim_note` | Demo: loads a sample Tally file instead of reading the photo. | डेमो: फ़ोटो पढ़ने की जगह एक सैंपल Tally फ़ाइल लोड होती है। | – |
| `onboard_cat_shoot` | Take photo | फ़ोटो लें | – |
| `onboard_cat_found` | 18 items found | 18 सामान मिले | – |
| `onboard_cat_check` | Check the prices. Tap any line to change it. | दाम देख लें। कुछ बदलना हो तो उस लाइन पर टैप करें। | – |
| `onboard_cat_ok` | Prices are right, continue | दाम सही हैं, आगे चलें | – |
| `onboard_cat_more` | and 14 more | और 14 सामान | – |
| `onboard_manual_only_title` | Manual mode it is | ठीक है, मैनुअल मोड | – |
| `onboard_manual_only_body` | Without the microphone, you add items by tapping or typing. Payments still close the bill. | माइक के बिना आप टैप करके सामान जोड़ेंगे। पेमेंट से बिल फिर भी बंद होगा। | – |
| `onboard_manual_only_later` | You can turn on Auto mode later in Settings. | ऑटो मोड बाद में सेटिंग से चालू कर सकते हैं। | – |
| `onboard_manual_only_ok` | Start selling | बिक्री शुरू करें | – |

## 02 Home

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `home_sales_today` | Sales today | आज की बिक्री | ਅੱਜ ਦੀ ਵਿਕਰੀ |
| `home_bills_count` | {n} bills | {n} बिल | {n} ਬਿੱਲ |
| `home_upi_cash` | UPI {upi} · Cash {cash} | UPI {upi} · नकद {cash} | UPI {upi} · ਨਕਦ {cash} |
| `home_mode` | How bills are made | बिल कैसे बनें | ਬਿੱਲ ਕਿਵੇਂ ਬਣਨ |
| `home_auto` | Auto | ऑटो | ਆਟੋ |
| `home_manual` | Manual | मैनुअल | ਮੈਨੁਅਲ |
| `home_needs_you` | Needs you | आपका जवाब चाहिए | ਤੁਹਾਡਾ ਜਵਾਬ ਚਾਹੀਦਾ |
| `home_req_short` | Return 9 Horlicks 500 g? Credit note ₹2,160. | 9 हॉर्लिक्स 500 ग्राम वापस भेजें? ₹2,160 का क्रेडिट नोट। | 9 ਹੌਰਲਿਕਸ 500 ਗ੍ਰਾਮ ਵਾਪਸ ਭੇਜੀਏ? ₹2,160 ਦਾ ਕ੍ਰੈਡਿਟ ਨੋਟ। |
| `home_req_more` | and 1 more request | और 1 अनुरोध | ਅਤੇ 1 ਹੋਰ ਬੇਨਤੀ |
| `home_open` | Open | खोलें | ਖੋਲ੍ਹੋ |
| `home_expiring` | 12 Britannia Bread expire in 2 days | 12 ब्रिटानिया ब्रेड 2 दिन में एक्सपायर | 12 ਬ੍ਰਿਟਾਨੀਆ ਬ੍ਰੈੱਡ 2 ਦਿਨਾਂ ਵਿੱਚ ਐਕਸਪਾਇਰ |
| `home_expiring_sub` | Put them at the front. A claim to Britannia is drafted. | इन्हें आगे रख दें। ब्रिटानिया के लिए क्लेम तैयार है। | ਇਹਨਾਂ ਨੂੰ ਅੱਗੇ ਰੱਖ ਦਿਓ। ਬ੍ਰਿਟਾਨੀਆ ਲਈ ਕਲੇਮ ਤਿਆਰ ਹੈ। |
| `home_khata` | Khata | खाता | ਖਾਤਾ |
| `home_khata_sub` | ₹3,460 due from 4 customers | 4 ग्राहकों पर ₹3,460 बाकी | 4 ਗਾਹਕਾਂ 'ਤੇ ₹3,460 ਬਾਕੀ |
| `home_reorder` | Order for Thursday | गुरुवार का ऑर्डर | ਵੀਰਵਾਰ ਦਾ ਆਰਡਰ |
| `home_reorder_sub` | Suggested, within your budget | आपके बजट में सुझाया गया | ਤੁਹਾਡੇ ਬਜਟ ਵਿੱਚ ਸੁਝਾਇਆ |
| `home_report` | This week | इस हफ़्ते का हिसाब | ਇਸ ਹਫ਼ਤੇ ਦਾ ਹਿਸਾਬ |
| `home_report_sub` | Sales, stock moves, money saved | बिक्री, स्टॉक, बचत | ਵਿਕਰੀ, ਸਟਾਕ, ਬੱਚਤ |
| `home_settings` | Settings | सेटिंग | ਸੈਟਿੰਗ |
| `home_empty_title` | No bills yet today | आज अभी कोई बिल नहीं | ਅੱਜ ਹਾਲੇ ਕੋਈ ਬਿੱਲ ਨਹੀਂ |
| `home_empty_body` | Turn on Auto and serve your first customer. The bill makes itself when they pay. | ऑटो चालू करें और पहले ग्राहक को सामान दें। पैसे मिलते ही बिल अपने-आप बनेगा। | – |
| `home_empty_cta` | Go to the counter | काउंटर पर चलें | – |
| `home_nothing_waiting` | Nothing waiting for you. | अभी आपके लिए कुछ नहीं। | – |
| `home_error_title` | Couldn't load today's numbers | आज का हिसाब नहीं ला पाए | – |
| `home_error_body` | Showing what this phone saved at 10:12. Bills you make now are still saved. | 10:12 तक का हिसाब दिख रहा है, जो इस फ़ोन में सेव था। अभी के बिल फिर भी सेव होंगे। | – |
| `home_as_of` | as of 10:12 | 10:12 तक | – |

## 03 Counter (Auto mode)

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `counter_title` | Counter | काउंटर | ਕਾਊਂਟਰ |
| `counter_listening` | Listening | सुन रहा है | ਸੁਣ ਰਿਹਾ ਹੈ |
| `counter_listening_sub` | Say the items. Audio is not stored. | सामान बोलिए। आवाज़ रखी नहीं जाती। | ਸਾਮਾਨ ਬੋਲੋ। ਆਵਾਜ਼ ਰੱਖੀ ਨਹੀਂ ਜਾਂਦੀ। |
| `counter_waiting_customer` | Waiting for the next customer | अगले ग्राहक का इंतज़ार | ਅਗਲੇ ਗਾਹਕ ਦੀ ਉਡੀਕ |
| `counter_heard_items` | Heard | सुना गया सामान | ਸੁਣਿਆ ਸਾਮਾਨ |
| `counter_heard_text` | “bhaiya teen Parle-G, ek Surf de…” | “भैया तीन पारले-जी, एक सर्फ़ दे…” | “ਭਈਆ ਤਿੰਨ ਪਾਰਲੇ-ਜੀ, ਇੱਕ ਸਰਫ਼ ਦੇ…” |
| `counter_heard_text2` | “ek Surf, ek Good Day de do” | “एक सर्फ़, एक गुड डे दे दो” | “ਇੱਕ ਸਰਫ਼, ਇੱਕ ਗੁੱਡ ਡੇ ਦੇ ਦਿਓ” |
| `counter_wait_pay` | Waiting for payment | पेमेंट का इंतज़ार | ਪੇਮੈਂਟ ਦੀ ਉਡੀਕ |
| `counter_could_be` | Comes to {a} or {b} | जोड़ {a} या {b} | ਜੋੜ {a} ਜਾਂ {b} |
| `counter_comes_to` | Comes to {a} | जोड़ {a} | ਜੋੜ {a} |
| `counter_cash` | Cash | नकद | ਨਕਦ |
| `counter_type_amount` | Type amount | रकम डालें | ਰਕਮ ਪਾਓ |
| `counter_received` | {amt} received | {amt} मिले | {amt} ਮਿਲੇ |
| `counter_via` | {app} · {time} | {app} · {time} | {app} · {time} |
| `counter_checking` | Matching items to the amount… | सामान का जोड़ मिला रहे हैं… | ਸਾਮਾਨ ਦਾ ਜੋੜ ਮਿਲਾ ਰਹੇ ਹਾਂ… |
| `counter_saved` | Saved {amt} | {amt} का बिल सेव | {amt} ਦਾ ਬਿੱਲ ਸੇਵ |
| `counter_saved_sub` | The amount matched the items. | रकम और सामान का जोड़ मिल गया। | ਰਕਮ ਤੇ ਸਾਮਾਨ ਦਾ ਜੋੜ ਮਿਲ ਗਿਆ। |
| `counter_undo` | Undo | वापस लें | ਵਾਪਸ ਲਓ |
| `counter_next_customer` | Listening for the next customer | अगले ग्राहक के लिए सुन रहा है | ਅਗਲੇ ਗਾਹਕ ਲਈ ਸੁਣ ਰਿਹਾ ਹੈ |
| `counter_q_title` | {amt} received | {amt} मिले | {amt} ਮਿਲੇ |
| `counter_q_ask` | Surf Excel ₹10 or ₹20? | सर्फ़ एक्सेल ₹10 वाला या ₹20 वाला? | ਸਰਫ਼ ਐਕਸਲ ₹10 ਵਾਲਾ ਜਾਂ ₹20 ਵਾਲਾ? |
| `counter_q_opt_a` | Good Day ₹20 with it | साथ में गुड डे ₹20 वाला | ਨਾਲ ਗੁੱਡ ਡੇ ₹20 ਵਾਲਾ |
| `counter_q_opt_b` | Good Day ₹10 with it | साथ में गुड डे ₹10 वाला | ਨਾਲ ਗੁੱਡ ਡੇ ₹10 ਵਾਲਾ |
| `counter_q_later` | Answer later | बाद में | ਬਾਅਦ ਵਿੱਚ |
| `counter_q_why` | Two bills add up to ₹30. We never save a guess. | ₹30 दो तरह से बनता है। अंदाज़े से बिल नहीं बनाते। | ₹30 ਦੋ ਤਰ੍ਹਾਂ ਬਣਦਾ ਹੈ। ਅੰਦਾਜ਼ੇ ਨਾਲ ਬਿੱਲ ਨਹੀਂ ਬਣਾਉਂਦੇ। |
| `counter_mm_title` | The bill doesn't add up | जोड़ नहीं मिल रहा | ਜੋੜ ਨਹੀਂ ਮਿਲ ਰਿਹਾ |
| `counter_mm_body` | ₹50 received, but the items heard come to ₹40. Check the bill? | ₹50 मिले, पर सुने गए सामान का जोड़ ₹40 है। बिल देख लें? | ₹50 ਮਿਲੇ, ਪਰ ਸੁਣੇ ਸਾਮਾਨ ਦਾ ਜੋੜ ₹40 ਹੈ। ਬਿੱਲ ਵੇਖ ਲਓ? |
| `counter_mm_fix` | Check the bill | बिल देखें | ਬਿੱਲ ਵੇਖੋ |
| `counter_mm_add` | Add an item | सामान जोड़ें | ਸਾਮਾਨ ਜੋੜੋ |
| `counter_mm_note` | Not saved yet. It waits in Bills under “Needs answer”. | अभी सेव नहीं हुआ। बिल में “जवाब चाहिए” में रखा है। | – |
| `counter_paid_row` | Received (UPI) | मिले (UPI) | – |
| `counter_items_row` | Items heard come to | सुने सामान का जोड़ | – |
| `counter_short` | {amt} short | {amt} कम | – |
| `counter_mic_err` | Can't hear the counter. Switch to Manual? | काउंटर की आवाज़ नहीं आ रही। मैनुअल पर जाएँ? | – |
| `counter_mic_err_act` | Switch to Manual | मैनुअल पर जाएँ | – |
| `counter_notif_err` | Couldn't read the payment alert. | पेमेंट का मैसेज नहीं पढ़ पाए। | – |
| `counter_notif_err_sub` | Type the amount the customer paid, or mark it cash. | ग्राहक ने जितने दिए वो रकम डालें, या नकद चुनें। | – |
| `counter_saved_after_answer` | Saved ₹30 | ₹30 का बिल सेव | ₹30 ਦਾ ਬਿੱਲ ਸੇਵ |

## 04 Manual mode

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `manual_quick` | Most sold | सबसे ज़्यादा बिकने वाले | – |
| `manual_say` | Say items | बोलकर जोड़ें | – |
| `manual_speak_now` | Speak now… | बोलिए… | – |
| `manual_heard_text` | “do Maggi aur ek Lay's” | “दो मैगी और एक लेज़” | – |
| `manual_bill` | This bill | यह बिल | – |
| `manual_clear` | Clear | हटाएँ | – |
| `manual_amount_title` | Amount paid | कितने मिले | – |
| `manual_amount_sub` | Items come to ₹38 | सामान का जोड़ ₹38 | – |
| `manual_save` | Save bill | बिल सेव करें | – |
| `manual_stop` | Done | हो गया | – |

## 05 Bills

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `bills_title` | Bills | बिल | ਬਿੱਲ |
| `bills_day` | Today | आज | – |
| `bills_yesterday` | Yesterday | कल | – |
| `bills_week` | This week | इस हफ़्ते | – |
| `bills_summary` | 37 bills · ₹4,820 | 37 बिल · ₹4,820 | – |
| `bills_st_saved` | Saved | सेव | ਸੇਵ |
| `bills_st_needs` | Needs answer | जवाब चाहिए | ਜਵਾਬ ਚਾਹੀਦਾ |
| `bills_st_waiting` | Waiting to send | भेजना बाकी | ਭੇਜਣਾ ਬਾਕੀ |
| `bills_st_cash` | Cash | नकद | ਨਕਦ |
| `bills_st_failed` | Couldn't send | नहीं भेज पाए | – |
| `bills_detail_title` | Bill, 10:42 | बिल, 10:42 | – |
| `bills_paid_by` | Paid by UPI · PhonePe · 10:42 | UPI से मिले · PhonePe · 10:42 | – |
| `bills_matched` | Items match the amount paid | सामान का जोड़ रकम से मिला | – |
| `bills_heard_as` | Heard: “bhaiya teen Parle-G ek Surf dena” | सुना गया: “भैया तीन पारले-जी एक सर्फ़ देना” | – |
| `bills_edit` | Change bill | बिल बदलें | – |
| `bills_cash_title` | Paid in cash? | नकद मिले? | – |
| `bills_cash_body` | No UPI payment came in. Check the items, then confirm. | कोई UPI पेमेंट नहीं आया। सामान देख लें, फिर पक्का करें। | – |
| `bills_cash_yes` | Yes, got {amt} cash | हाँ, {amt} नकद मिले | – |
| `bills_cash_change` | Change items | सामान बदलें | – |
| `bills_cash_note` | Cash bills stay editable from Bills. | नकद बिल बाद में भी बदल सकते हैं। | – |
| `bills_empty_title` | No bills today yet | आज अभी कोई बिल नहीं | – |
| `bills_empty_body` | Bills appear here as soon as a customer pays. | ग्राहक के पैसे देते ही बिल यहाँ दिखेंगे। | – |

## 06 Requests

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `req_title` | Requests | अनुरोध | ਬੇਨਤੀਆਂ |
| `req_sub` | From Gupta Distributors | गुप्ता डिस्ट्रीब्यूटर्स से | ਗੁਪਤਾ ਡਿਸਟ੍ਰੀਬਿਊਟਰਜ਼ ਤੋਂ |
| `req_give_kind` | Return | वापसी | ਵਾਪਸੀ |
| `req_clear_kind` | Clearance | सस्ते में बेचें | ਸਸਤੇ ਵਿੱਚ ਵੇਚੋ |
| `req_take_kind` | Add to order | ऑर्डर में जोड़ें | ਆਰਡਰ ਵਿੱਚ ਜੋੜੋ |
| `req_info_kind` | For your information | आपकी जानकारी के लिए | ਤੁਹਾਡੀ ਜਾਣਕਾਰੀ ਲਈ |
| `req_give_body` | 9 Horlicks 500 g expire on 17 Jan and may not sell here. Return them with Tuesday's van? | 9 हॉर्लिक्स 500 ग्राम 17 जनवरी को एक्सपायर, यहाँ शायद न बिकें। मंगलवार की गाड़ी से वापस भेजें? | 9 ਹੌਰਲਿਕਸ 500 ਗ੍ਰਾਮ 17 ਜਨਵਰੀ ਨੂੰ ਐਕਸਪਾਇਰ, ਇੱਥੇ ਸ਼ਾਇਦ ਨਾ ਵਿਕਣ। ਮੰਗਲਵਾਰ ਦੀ ਗੱਡੀ ਨਾਲ ਵਾਪਸ ਭੇਜੀਏ? |
| `req_credit_note` | credit note | का क्रेडिट नोट | ਦਾ ਕ੍ਰੈਡਿਟ ਨੋਟ |
| `req_give_yes` | Yes, return | हाँ, भेजें | ਹਾਂ, ਭੇਜੋ |
| `req_give_some` | Only some | कुछ ही भेजें | ਕੁਝ ਹੀ ਭੇਜੋ |
| `req_not_now` | Not now | अभी नहीं | ਹਾਲੇ ਨਹੀਂ |
| `req_clear_body` | 13 Good Day ₹20 packs are past the return window. A nearby shop needs them. Sell at ₹10 each? | 13 गुड डे ₹20 पैक की वापसी का समय निकल गया। पास की एक दुकान को चाहिए। ₹10 का एक बेचें? | 13 ਗੁੱਡ ਡੇ ₹20 ਪੈਕ ਦੀ ਵਾਪਸੀ ਦਾ ਸਮਾਂ ਲੰਘ ਗਿਆ। ਨੇੜੇ ਦੀ ਇੱਕ ਦੁਕਾਨ ਨੂੰ ਚਾਹੀਦੇ ਹਨ। ₹10 ਦਾ ਇੱਕ ਵੇਚੀਏ? |
| `req_clear_you_get` | you get | आपको मिलेंगे | ਤੁਹਾਨੂੰ ਮਿਲਣਗੇ |
| `req_clear_yes` | Yes, sell | हाँ, बेचें | ਹਾਂ, ਵੇਚੋ |
| `req_clear_some` | Only some | कुछ ही बेचें | ਕੁਝ ਹੀ ਵੇਚੋ |
| `req_refused_body` | We won't move your bread: 2 days left, it would expire at the next shop. A claim to Britannia is drafted for you. | आपकी ब्रेड नहीं भेजेंगे: 2 दिन बाकी हैं, अगली दुकान पर भी एक्सपायर हो जाएगी। ब्रिटानिया के लिए क्लेम तैयार है। | ਤੁਹਾਡੀ ਬ੍ਰੈੱਡ ਨਹੀਂ ਭੇਜਾਂਗੇ: 2 ਦਿਨ ਬਾਕੀ ਹਨ, ਅਗਲੀ ਦੁਕਾਨ 'ਤੇ ਵੀ ਐਕਸਪਾਇਰ ਹੋ ਜਾਵੇਗੀ। ਬ੍ਰਿਟਾਨੀਆ ਲਈ ਕਲੇਮ ਤਿਆਰ ਹੈ। |
| `req_see_claim` | See the claim | क्लेम देखें | ਕਲੇਮ ਵੇਖੋ |
| `req_take_body` | 7 Horlicks 500 g, expiry 17 Jan. You sell about 3 a week. Add them to Thursday's order at ₹240 each? | 7 हॉर्लिक्स 500 ग्राम, एक्सपायरी 17 जनवरी। आप हफ़्ते में लगभग 3 बेचते हैं। गुरुवार के ऑर्डर में ₹240 का एक, जोड़ दें? | 7 ਹੌਰਲਿਕਸ 500 ਗ੍ਰਾਮ, ਐਕਸਪਾਇਰੀ 17 ਜਨਵਰੀ। ਤੁਸੀਂ ਹਫ਼ਤੇ ਵਿੱਚ ਲਗਭਗ 3 ਵੇਚਦੇ ਹੋ। ਵੀਰਵਾਰ ਦੇ ਆਰਡਰ ਵਿੱਚ ₹240 ਦਾ ਇੱਕ, ਜੋੜ ਦੇਈਏ? |
| `req_take_yes` | Yes, add | हाँ, मँगाएँ | ਹਾਂ, ਮੰਗਵਾਓ |
| `req_take_fewer` | Fewer | कम मँगाएँ | ਘੱਟ ਮੰਗਵਾਓ |
| `req_take_total` | to pay | देने होंगे | ਦੇਣੇ ਪੈਣਗੇ |
| `req_budget_left` | Leaves ₹80 of this week's budget | इस हफ़्ते के बजट में ₹80 बचेंगे | ਇਸ ਹਫ਼ਤੇ ਦੇ ਬਜਟ ਵਿੱਚ ₹80 ਬਚਣਗੇ |
| `req_privacy` | You see only your own sales. Other shops never see yours. | आपको सिर्फ़ अपनी बिक्री दिखती है। दूसरी दुकानें आपकी बिक्री नहीं देखतीं। | ਤੁਹਾਨੂੰ ਸਿਰਫ਼ ਆਪਣੀ ਵਿਕਰੀ ਦਿਸਦੀ ਹੈ। ਦੂਜੀਆਂ ਦੁਕਾਨਾਂ ਤੁਹਾਡੀ ਵਿਕਰੀ ਨਹੀਂ ਵੇਖਦੀਆਂ। |
| `req_detail_title` | Return Horlicks | हॉर्लिक्स की वापसी | – |
| `req_you_get` | What you get | आपको क्या मिलेगा | – |
| `req_you_get_body` | Credit note ₹2,160 from Gupta Distributors, off your next bill. 9 × ₹240. | गुप्ता डिस्ट्रीब्यूटर्स से ₹2,160 का क्रेडिट नोट, अगले बिल में कटेगा। 9 × ₹240। | – |
| `req_when` | When | कब | – |
| `req_when_body` | Tuesday 1 Dec. The van picks them up; you tap Confirm when it counts 9. | मंगलवार 1 दिसंबर। गाड़ी ले जाएगी; 9 गिनने पर आप पक्का करेंगे। | – |
| `req_why` | Why we ask | क्यों पूछ रहे हैं | – |
| `req_why_body` | None sold here in the last 30 days. They expire on 17 Jan. Another shop on the route sells them every week. | पिछले 30 दिन में यहाँ एक भी नहीं बिका। 17 जनवरी को एक्सपायर होंगे। रूट की एक दूसरी दुकान पर हर हफ़्ते बिकते हैं। | – |
| `req_ask` | Ask a question | सवाल पूछें | – |
| `req_ask_hint` | For example: when will the credit note come? | जैसे: क्रेडिट नोट कब मिलेगा? | – |
| `req_some_title` | How many to return? | कितने भेजें? | – |
| `req_some_of` | of 9 on your shelf | आपकी शेल्फ़ पर 9 में से | – |
| `req_some_credit` | Credit note | क्रेडिट नोट | – |
| `req_some_yes` | Return {n} | {n} भेजें | – |
| `req_done` | Done. The van will pick up 9 Horlicks on Tuesday. | हो गया। मंगलवार को गाड़ी 9 हॉर्लिक्स ले जाएगी। | ਹੋ ਗਿਆ। ਮੰਗਲਵਾਰ ਨੂੰ ਗੱਡੀ 9 ਹੌਰਲਿਕਸ ਲੈ ਜਾਵੇਗੀ। |
| `req_done_btn` | Done | हो गया | ਹੋ ਗਿਆ |
| `req_empty_title` | No requests | कोई अनुरोध नहीं | – |
| `req_empty_body` | When stock here may not sell in time, or another shop needs it, the request shows up here. | जब यहाँ का स्टॉक समय पर न बिके, या किसी दुकान को चाहिए, तो अनुरोध यहाँ आएगा। | – |
| `req_answered` | Answered this week | इस हफ़्ते जवाब दिए | – |
| `req_err_title` | Couldn't load requests | अनुरोध नहीं ला पाए | – |
| `req_err_body` | Check the network. Requests you already answered are safe. | नेटवर्क देख लें। जिनका जवाब दे चुके, वो सुरक्षित हैं। | – |

## 07 Stock

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `stock_title` | Stock | स्टॉक | – |
| `stock_all` | All | सब | – |
| `stock_expiring` | Expiring | एक्सपायरी पास | – |
| `stock_low` | Running low | कम बचा | – |
| `stock_on_shelf` | {n} on shelf | {n} शेल्फ़ पर | – |
| `stock_days_left` | {n} days left | {n} दिन बाकी | – |
| `stock_not_selling` | Not selling | बिक नहीं रहा | – |
| `stock_cover` | Lasts about {n} days | लगभग {n} दिन चलेगा | – |
| `stock_exp_on` | Expires {d} | {d} को एक्सपायर | – |
| `stock_claim` | Claim drafted | क्लेम तैयार | – |
| `stock_batch_title` | Horlicks 500 g | हॉर्लिक्स 500 ग्राम | – |
| `stock_batch` | Lot expiring {d} | {d} वाला माल | – |
| `stock_in_stock_n` | {n} in stock | {n} स्टॉक में | – |
| `stock_sold30` | Sold in 30 days | 30 दिन में बिके | – |
| `stock_on_shelf_l` | On shelf | शेल्फ़ पर | – |
| `stock_expires_l` | Expires | एक्सपायरी | – |
| `stock_mrp` | MRP | MRP | – |
| `stock_pending_req` | A return request is waiting for you. | वापसी का एक अनुरोध आपके जवाब का इंतज़ार कर रहा है। | – |
| `stock_see_req` | See request | अनुरोध देखें | – |
| `stock_check_title` | Stock check | स्टॉक गिनती | – |
| `stock_helper_mode` | Helper mode · JanAI Café · JC-PTA-0142 | हेल्पर मोड · JanAI Café · JC-PTA-0142 | – |
| `stock_pick_batch` | Batch | बैच | – |
| `stock_counted` | Counted on the shelf | शेल्फ़ पर गिने | – |
| `stock_app_says` | The app expected 14 | ऐप के हिसाब से 14 | – |
| `stock_diff` | 2 fewer than expected. This will be flagged for the distributor. | उम्मीद से 2 कम। डिस्ट्रीब्यूटर को बताया जाएगा। | – |
| `stock_save_count` | Save count | गिनती सेव करें | – |
| `stock_loading` | Loading stock… | स्टॉक ला रहे हैं… | – |

## 08 Khata

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `khata_title` | Khata | खाता | – |
| `khata_total_due` | Due from 4 customers | 4 ग्राहकों पर बाकी | – |
| `khata_since` | since {d} | {d} से | – |
| `khata_add` | New udhar | नया उधार | – |
| `khata_remind` | Send reminder | याद दिलाएँ | – |
| `khata_got_paid` | Got paid | पैसे मिले | – |
| `khata_paid` | Paid | पैसे दिए | – |
| `khata_due_now` | Due now | अभी बाकी | – |
| `khata_empty_title` | No udhar yet | अभी कोई उधार नहीं | – |
| `khata_empty_body` | When a customer takes items on credit, add it here. Only you see this. | कोई ग्राहक उधार ले तो यहाँ लिखें। यह सिर्फ़ आप देखते हैं। | – |
| `khata_whatsapp_sim` | Reminder goes by WhatsApp | याद WhatsApp से जाएगी | – |

## 09 Reorder

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `reorder_title` | Order for Thursday | गुरुवार का ऑर्डर | – |
| `reorder_budget` | Weekly budget ₹8,000 | हफ़्ते का बजट ₹8,000 | – |
| `reorder_spent` | ₹6,240 spent · ₹1,760 left | ₹6,240 खर्च · ₹1,760 बाकी | – |
| `reorder_why_line` | Lasts about {n} days | लगभग {n} दिन चलेगा | – |
| `reorder_order_total` | Order total | ऑर्डर का जोड़ | – |
| `reorder_left_after` | ₹236 left after this | इसके बाद ₹236 बचेंगे | – |
| `reorder_over_line` | Order ₹1,796 · ₹36 over the budget | ₹1,796 का ऑर्डर · बजट से ₹36 ज़्यादा | – |
| `reorder_over` | ₹36 over your budget. Lower a line or send anyway. | बजट से ₹36 ज़्यादा। कोई लाइन कम करें या फिर भी भेजें। | – |
| `reorder_send` | Send to distributor | डिस्ट्रीब्यूटर को भेजें | – |
| `reorder_send_anyway` | Send anyway | फिर भी भेजें | – |
| `reorder_sent_title` | Order sent | ऑर्डर भेज दिया | – |
| `reorder_sent_body` | Gupta Distributors will bring it on Thursday 3 Dec. Nothing is billed until they confirm with you. | गुप्ता डिस्ट्रीब्यूटर्स गुरुवार 3 दिसंबर को लाएँगे। आपसे पक्का होने तक कोई बिल नहीं बनेगा। | – |
| `reorder_cost_each` | {price} each | {price} का एक | – |
| `reorder_err` | Couldn't send the order. It's saved on this phone. | ऑर्डर नहीं भेज पाए। इस फ़ोन में सेव है। | – |

## 10 Weekly report

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `report_title` | This week | इस हफ़्ते का हिसाब | – |
| `report_range` | Sat 21 Nov to Fri 27 Nov | शनिवार 21 से शुक्रवार 27 नवंबर | – |
| `report_sales` | Sales | बिक्री | – |
| `report_bills` | Bills | बिल | – |
| `report_upi` | UPI | UPI | – |
| `report_cash` | Cash | नकद | – |
| `report_top` | Sold most | सबसे ज़्यादा बिके | – |
| `report_moved` | Saved from expiring | एक्सपायर होने से बचाया | – |
| `report_moved_1` | 9 Horlicks returned · credit note ₹2,160 | 9 हॉर्लिक्स वापस · ₹2,160 क्रेडिट नोट | – |
| `report_moved_2` | 12 Britannia Bread · claim ₹408 drafted | 12 ब्रिटानिया ब्रेड · ₹408 का क्लेम तैयार | – |
| `report_asked` | 9 bills needed one tap from you; 2 didn't add up. | 9 बिलों में एक टैप से जवाब दिया; 2 का जोड़ नहीं मिला। | – |
| `report_sold_n` | {n} sold | {n} बिके | – |
| `report_synthetic` | Synthetic demo data | नमूना डेटा (डेमो) | – |
| `report_empty_title` | Your first report comes on Saturday | आपका पहला हिसाब शनिवार को आएगा | – |
| `report_empty_body` | After a week of bills, this page shows your sales, what sold most and stock that was saved. | एक हफ़्ते के बिलों के बाद यहाँ आपकी बिक्री, सबसे ज़्यादा बिका सामान और बचा स्टॉक दिखेगा। | – |

## 11 Settings

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `settings_title` | Settings | सेटिंग | – |
| `settings_language` | Language | भाषा | – |
| `settings_lang_value` | Hindi | हिन्दी | – |
| `settings_mode` | How bills are made | बिल कैसे बनें | – |
| `settings_mode_value` | Auto: the phone listens | ऑटो: फ़ोन सुनता है | – |
| `settings_perms` | Permissions | इजाज़तें | – |
| `settings_mic` | Microphone | माइक | – |
| `settings_notif` | Payment alerts | पेमेंट के मैसेज | – |
| `settings_on` | On | चालू | – |
| `settings_turn_off` | Turn off | बंद करें | – |
| `settings_data` | What we keep | हम क्या रखते हैं | – |
| `settings_helper` | JanAI Café helper mode | JanAI Café हेल्पर मोड | – |
| `settings_helper_sub` | For a helper doing setup or the weekly stock check | हेल्पर के सेटअप या हफ़्ते की गिनती के लिए | – |
| `settings_demo` | Demo tools | डेमो टूल | – |
| `settings_off_title` | Turn off the microphone? | माइक बंद करें? | – |
| `settings_off_body` | Auto mode stops. You can still make bills in Manual mode, and payments still close them. | ऑटो मोड बंद हो जाएगा। मैनुअल मोड से बिल बना सकते हैं, पेमेंट से बिल फिर भी बंद होंगे। | – |
| `settings_off_yes` | Turn off | माइक बंद करें | – |
| `settings_off_no` | Keep it on | चालू रहने दें | – |
| `settings_demo_title` | Demo tools | डेमो टूल | – |
| `settings_demo_pay` | Simulated payment | सिम्युलेटेड पेमेंट | – |
| `settings_demo_pay_sub` | Sends a fake UPI alert to this phone | इस फ़ोन पर नकली UPI मैसेज भेजता है | – |
| `settings_demo_shop` | This phone is | यह फ़ोन है | – |
| `settings_demo_note` | Only for the demo. Hidden in a shop's real app. | सिर्फ़ डेमो के लिए। असली दुकान के ऐप में नहीं दिखता। | – |

## 12 Network lost and back

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `net_offline` | No network. Your bills are saved on this phone and will be sent when it's back. | नेटवर्क नहीं है। आपके बिल इस फ़ोन में सेव हैं, नेटवर्क आते ही भेज देंगे। | – |
| `net_offline_req` | No network. Your answers are saved on this phone and will be sent when it's back. | नेटवर्क नहीं है। आपके जवाब इस फ़ोन में सेव हैं, नेटवर्क आते ही भेज देंगे। | – |
| `net_saved_phone` | Saved on this phone | इस फ़ोन में सेव | – |
| `net_answer_saved` | Your answer “Yes, return” is saved on this phone. It goes when the network is back. | आपका जवाब “हाँ, भेजें” इस फ़ोन में सेव है। नेटवर्क आते ही चला जाएगा। | – |
| `net_back` | Back online. 4 bills sent. | नेटवर्क आ गया। 4 बिल भेज दिए। | – |
| `net_failed` | 1 bill couldn't be sent. | 1 बिल नहीं भेज पाए। | – |
| `net_send_again` | Send again | फिर भेजें | – |
| `net_sending` | Sending… | भेज रहे हैं… | – |
