# Delivery app strings

> **Out of date (5 Dec 2026).** These strings were written for the p08 to p10 mock-ups, Hindi-first with Punjabi. Punjabi was removed (ADR-020) and the product is English-first. The live strings are the app resources (`values/`, `values-hi/`) and `web/messages/en.json`; those win.

Generated from `src/strings.js` by `node design/screens/delivery/src/strings-md.mjs`. Do not edit by hand.

**Hindi and Punjabi need native review** before they ship. Punjabi is written for the shared strings and the three language-variant screens (Today, Route, Stop count); "–" means not written yet (prompt 18 adds it to `values-pa/`). Keys become Android string names as `<screen>_<key>`.

## Shared

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `common_distributor` | Gupta Distributors | गुप्ता डिस्ट्रीब्यूटर्स | ਗੁਪਤਾ ਡਿਸਟ੍ਰੀਬਿਊਟਰਜ਼ |
| `common_route_name` | Route 4, Patiala | रूट 4, पटियाला | ਰੂਟ 4, ਪਟਿਆਲਾ |
| `common_date` | Tuesday, 1 Dec | मंगलवार, 1 दिसंबर | ਮੰਗਲਵਾਰ, 1 ਦਸੰਬਰ |
| `common_driver` | Gurpreet | गुरप्रीत | ਗੁਰਪ੍ਰੀਤ |
| `common_retry` | Try again | फिर कोशिश करें | ਫਿਰ ਕੋਸ਼ਿਸ਼ ਕਰੋ |
| `common_listen` | Listen | सुनें | ਸੁਣੋ |
| `common_back` | Back | वापस | ਵਾਪਸ |
| `common_more` | More | और | ਹੋਰ |
| `common_units` | {n} units | {n} पीस | {n} ਪੀਸ |
| `common_pickup` | Pick up | उठाना | ਚੁੱਕਣਾ |
| `common_drop` | Drop | देना | ਦੇਣਾ |
| `common_done` | Done | हो गया | ਹੋ ਗਿਆ |
| `common_now` | Now | अभी | ਹੁਣ |
| `common_later` | Later | बाद में | ਬਾਅਦ ਵਿੱਚ |
| `common_sent_to` | Sent to Gupta Distributors | गुप्ता डिस्ट्रीब्यूटर्स को भेजा | ਗੁਪਤਾ ਡਿਸਟ੍ਰੀਬਿਊਟਰਜ਼ ਨੂੰ ਭੇਜਿਆ |
| `common_saved_phone` | Saved on this phone | इस फ़ोन में सेव | ਇਸ ਫ਼ੋਨ ਵਿੱਚ ਸੇਵ |
| `common_waiting_send` | Waiting to send | भेजना बाकी | ਭੇਜਣਾ ਬਾਕੀ |
| `common_stop_n` | Stop {n} of {of} | स्टॉप {n} / {of} | ਸਟਾਪ {n} / {of} |
| `common_km` | {n} km | {n} किमी | {n} ਕਿਮੀ |

## Shops on Route 4

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `shop_sharma` | Sharma General Store | शर्मा जनरल स्टोर | ਸ਼ਰਮਾ ਜਨਰਲ ਸਟੋਰ |
| `shop_verma` | Verma Mart | वर्मा मार्ट | ਵਰਮਾ ਮਾਰਟ |
| `shop_sethi` | Sethi General Store | सेठी जनरल स्टोर | ਸੇਠੀ ਜਨਰਲ ਸਟੋਰ |
| `shop_school` | School Road Store | स्कूल रोड स्टोर | ਸਕੂਲ ਰੋਡ ਸਟੋਰ |
| `shop_bansal` | Bansal Kirana | बंसल किराना | ਬੰਸਲ ਕਿਰਿਆਨਾ |
| `shop_arora` | Arora Kirana | अरोड़ा किराना | ਅਰੋੜਾ ਕਿਰਿਆਨਾ |
| `shop_sharma_addr` | Near Sheranwala Gate | शेरांवाला गेट के पास | ਸ਼ੇਰਾਂਵਾਲਾ ਗੇਟ ਦੇ ਕੋਲ |
| `shop_verma_addr` | Tripuri Market | त्रिपुरी मार्केट | ਤ੍ਰਿਪੁਰੀ ਮਾਰਕੀਟ |
| `shop_sethi_addr` | Model Town | मॉडल टाउन | ਮਾਡਲ ਟਾਊਨ |
| `shop_school_addr` | School Road, Urban Estate | स्कूल रोड, अर्बन एस्टेट | ਸਕੂਲ ਰੋਡ, ਅਰਬਨ ਅਸਟੇਟ |
| `shop_bansal_addr` | Adalat Bazaar | अदालत बाज़ार | ਅਦਾਲਤ ਬਾਜ਼ਾਰ |
| `shop_arora_addr` | Leela Bhawan | लीला भवन | ਲੀਲਾ ਭਵਨ |
| `shop_depot` | Gupta Distributors godown | गुप्ता डिस्ट्रीब्यूटर्स गोदाम | ਗੁਪਤਾ ਡਿਸਟ੍ਰੀਬਿਊਟਰਜ਼ ਗੋਦਾਮ |

## Items

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `item_horlicks` | Horlicks 500 g | हॉर्लिक्स 500 ग्राम | ਹੌਰਲਿਕਸ 500 ਗ੍ਰਾਮ |
| `item_goodday` | Good Day ₹20 pack | गुड डे ₹20 पैक | ਗੁੱਡ ਡੇ ₹20 ਪੈਕ |
| `item_dettol` | Dettol soap 75 g | डेटॉल साबुन 75 ग्राम | ਡੇਟੋਲ ਸਾਬਣ 75 ਗ੍ਰਾਮ |
| `item_batch` | Batch {b} | बैच {b} | ਬੈਚ {b} |

## Papers

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `doc_credit_note` | Credit note {no} | क्रेडिट नोट {no} | ਕ੍ਰੈਡਿਟ ਨੋਟ {no} |
| `doc_clearance_bill` | Clearance bill {no} | क्लीयरेंस बिल {no} | ਕਲੀਅਰੈਂਸ ਬਿੱਲ {no} |
| `doc_invoice` | Invoice {no} | बिल {no} | ਬਿੱਲ {no} |
| `doc_hand_over` | Papers to hand over | देने वाले कागज़ | ਦੇਣ ਵਾਲੇ ਕਾਗਜ਼ |
| `doc_copy_note` | Draft for the accountant · shop copy | अकाउंटेंट के लिए ड्राफ़्ट · दुकान की कॉपी | ਅਕਾਊਂਟੈਂਟ ਲਈ ਡਰਾਫ਼ਟ · ਦੁਕਾਨ ਦੀ ਕਾਪੀ |
| `doc_given` | Given | दे दिया | ਦੇ ਦਿੱਤਾ |

## 01 Today

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `today_title` | Today's route | आज का रूट | ਅੱਜ ਦਾ ਰੂਟ |
| `today_stops` | {n} stops | {n} स्टॉप | {n} ਸਟਾਪ |
| `today_stops_sub` | {p} pick-ups, {d} drops · about {km} km | {p} उठाने, {d} देने · लगभग {km} किमी | {p} ਚੁੱਕਣੇ, {d} ਦੇਣੇ · ਲਗਭਗ {km} ਕਿਮੀ |
| `today_to_pickup` | Units to pick up | पीस उठाने हैं | ਪੀਸ ਚੁੱਕਣੇ ਹਨ |
| `today_to_drop` | Units to drop | पीस देने हैं | ਪੀਸ ਦੇਣੇ ਹਨ |
| `today_papers` | Papers | कागज़ | ਕਾਗਜ਼ |
| `today_papers_sub` | {n} to hand over | {n} देने हैं | {n} ਦੇਣੇ ਹਨ |
| `today_order` | In order | इसी क्रम में | ਇਸੇ ਕ੍ਰਮ ਵਿੱਚ |
| `today_start` | Start route | रूट शुरू करें | ਰੂਟ ਸ਼ੁਰੂ ਕਰੋ |
| `today_load_note` | Nothing to load at the godown today. Everything is picked up from shops. | आज गोदाम से कुछ नहीं ले जाना है। | ਅੱਜ ਗੋਦਾਮ ਤੋਂ ਕੁਝ ਨਹੀਂ ਲੈ ਜਾਣਾ। |
| `today_live_note` | The route can change during the day. You will see it here. | दिन में रूट बदल सकता है। बदलाव यहीं दिखेगा। | ਦਿਨ ਵਿੱਚ ਰੂਟ ਬਦਲ ਸਕਦਾ ਹੈ। ਬਦਲਾਅ ਇੱਥੇ ਦਿਸੇਗਾ। |
| `today_loading` | Getting today's route… | आज का रूट ला रहे हैं… | ਅੱਜ ਦਾ ਰੂਟ ਲਿਆ ਰਹੇ ਹਾਂ… |
| `today_empty_title` | No route today | आज कोई रूट नहीं | ਅੱਜ ਕੋਈ ਰੂਟ ਨਹੀਂ |
| `today_empty_body` | Gupta Distributors has not sent a route for today. It will appear here when they do. | गुप्ता डिस्ट्रीब्यूटर्स ने आज का रूट नहीं भेजा है। भेजते ही यहाँ दिखेगा। | – |
| `today_empty_next` | Next route: Thursday, 3 Dec | अगला रूट: गुरुवार, 3 दिसंबर | – |
| `today_call` | Call the office | ऑफ़िस को फ़ोन करें | ਦਫ਼ਤਰ ਨੂੰ ਫ਼ੋਨ ਕਰੋ |
| `today_err_title` | Couldn't get the latest route | नया रूट नहीं आया | – |
| `today_err_body` | Showing the route saved on this phone at 8:52. You can start; changes arrive when the network is back. | 8:52 पर फ़ोन में सेव रूट दिखा रहे हैं। आप शुरू कर सकते हैं; नेटवर्क आते ही बदलाव आ जाएंगे। | – |
| `today_saved_at` | Saved at 8:52 | 8:52 पर सेव | – |

## 02 Route

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `route_title` | Route | रूट | ਰੂਟ |
| `route_progress` | {done} of {of} done | {of} में से {done} हो गए | {of} ਵਿੱਚੋਂ {done} ਹੋ ਗਏ |
| `route_now` | Now | अभी | ਹੁਣ |
| `route_next` | Next | अगला | ਅਗਲਾ |
| `route_navigate` | Directions | रास्ता देखें | ਰਸਤਾ ਵੇਖੋ |
| `route_navigate_sub` | Opens Google Maps | गूगल मैप्स खुलेगा | ਗੂਗਲ ਮੈਪਸ ਖੁੱਲ੍ਹੇਗਾ |
| `route_arrived` | I've arrived | पहुँच गया | ਪਹੁੰਚ ਗਿਆ |
| `route_call_shop` | Call shop | दुकान को फ़ोन | ਦੁਕਾਨ ਨੂੰ ਫ਼ੋਨ |
| `route_eta` | {min} min · {km} km | {min} मिनट · {km} किमी | {min} ਮਿੰਟ · {km} ਕਿਮੀ |
| `route_retry_later` | Retry later | बाद में फिर | ਬਾਅਦ ਵਿੱਚ ਫਿਰ |
| `route_map_label` | Map | नक्शा | ਨਕਸ਼ਾ |
| `route_list_only` | Hide map | नक्शा छुपाएँ | ਨਕਸ਼ਾ ਲੁਕਾਓ |
| `route_day_end` | Finish the day | दिन खत्म करें | ਦਿਨ ਖ਼ਤਮ ਕਰੋ |
| `route_retry_note` | Owner not there. Come back after stop 6. | मालिक नहीं थे। स्टॉप 6 के बाद फिर आएँ। | – |
| `route_done_collapsed` | {n} stops done | {n} स्टॉप हो गए | {n} ਸਟਾਪ ਹੋ ਗਏ |
| `route_more_stops` | {n} more stops · see all | {n} और स्टॉप · सब देखें | {n} ਹੋਰ ਸਟਾਪ · ਸਭ ਵੇਖੋ |
| `route_on_van` | On the van: {n} units | गाड़ी में: {n} पीस | ਗੱਡੀ ਵਿੱਚ: {n} ਪੀਸ |

## 03 Stop (pick-up and drop)

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `stop_pickup_title` | Pick up | उठाना है | ਚੁੱਕਣਾ ਹੈ |
| `stop_drop_title` | Drop | देना है | ਦੇਣਾ ਹੈ |
| `stop_owner` | Owner: {name} | मालिक: {name} | ਮਾਲਕ: {name} |
| `stop_count_title` | Count what you take | गिनकर उठाएँ | ਗਿਣ ਕੇ ਚੁੱਕੋ |
| `stop_count_drop_title` | Count what you give | गिनकर दें | ਗਿਣ ਕੇ ਦਿਓ |
| `stop_planned` | Planned {n} | तय {n} | ਤੈਅ {n} |
| `stop_counted` | Counted | गिन लिया | ਗਿਣ ਲਿਆ |
| `stop_count_first` | Tick each line after counting | हर लाइन गिनकर टिक करें | ਹਰ ਲਾਈਨ ਗਿਣ ਕੇ ਟਿਕ ਕਰੋ |
| `stop_batch_q` | Is the batch on the pack {b}? | पैक पर बैच {b} है? | ਪੈਕ ਉੱਤੇ ਬੈਚ {b} ਹੈ? |
| `stop_batch_same` | Yes, same | हाँ, वही | ਹਾਂ, ਉਹੀ |
| `stop_batch_diff` | Different | अलग है | ਵੱਖਰਾ ਹੈ |
| `stop_batch_ok` | Batch checked | बैच ठीक | ਬੈਚ ਠੀਕ |
| `stop_send_count` | Send count to owner | मालिक को गिनती भेजें | ਮਾਲਕ ਨੂੰ ਗਿਣਤੀ ਭੇਜੋ |
| `stop_report` | Report a problem | दिक्कत बताएँ | ਦਿੱਕਤ ਦੱਸੋ |
| `stop_arrive_body` | Take these from the shelf, count them, then the owner confirms on their phone. | शेल्फ़ से यह सामान लें, गिनें, फिर मालिक अपने फ़ोन पर पक्का करें। | ਸ਼ੈਲਫ਼ ਤੋਂ ਇਹ ਸਾਮਾਨ ਲਓ, ਗਿਣੋ, ਫਿਰ ਮਾਲਕ ਆਪਣੇ ਫ਼ੋਨ ਉੱਤੇ ਪੱਕਾ ਕਰੇ। |
| `stop_arrive_drop_body` | Give these from the van, count them with the owner, then the owner confirms on their phone. | गाड़ी से यह सामान दें, मालिक के साथ गिनें, फिर मालिक अपने फ़ोन पर पक्का करें। | – |
| `stop_start_count` | Start counting | गिनती शुरू करें | ਗਿਣਤੀ ਸ਼ੁਰੂ ਕਰੋ |
| `stop_wait_title` | Waiting for Sharma ji | शर्मा जी का इंतज़ार | – |
| `stop_wait_body` | Ask them to tap Confirm on the Stockbridge app. Their phone shows: “Driver counted 9 Horlicks. Confirm?” | उनसे स्टॉकब्रिज ऐप पर ‘पक्का करें’ दबाने को कहें। उनके फ़ोन पर दिखेगा: “ड्राइवर ने 9 हॉर्लिक्स गिने। पक्का करें?” | – |
| `stop_wait_sent` | Count sent at 9:31 | गिनती 9:31 पर भेजी | – |
| `stop_use_code` | Owner's phone not here? Use a code | मालिक का फ़ोन पास नहीं? कोड से करें | – |
| `stop_change_count` | Change count | गिनती बदलें | – |
| `stop_confirmed_title` | Sharma ji confirmed | शर्मा जी ने पक्का किया | – |
| `stop_confirmed_body` | 9 Horlicks and 13 Good Day are on the van. The office sees it now. | 9 हॉर्लिक्स और 13 गुड डे गाड़ी में हैं। ऑफ़िस को अभी दिख रहा है। | – |
| `stop_hand_check` | Give the papers, then go on | कागज़ दें, फिर आगे बढ़ें | – |
| `stop_next_stop` | Next stop: Verma Mart | अगला स्टॉप: वर्मा मार्ट | – |
| `stop_drop_wait_title` | Waiting for Bansal ji | बंसल जी का इंतज़ार | – |
| `stop_drop_wait_body` | Their phone shows: “Driver brought 3 Horlicks, 8 Good Day. Confirm?” | उनके फ़ोन पर दिखेगा: “ड्राइवर 3 हॉर्लिक्स, 8 गुड डे लाया। पक्का करें?” | – |
| `stop_code_title` | Confirm with a code | कोड से पक्का करें | – |
| `stop_code_body` | Call Bansal ji. They read out the 4-digit code from their app, or from the SMS we send them. | बंसल जी को फ़ोन करें। वे अपने ऐप या हमारे SMS से 4 अंक का कोड बताएँ। | – |
| `stop_code_field` | Code from the owner | मालिक से मिला कोड | – |
| `stop_code_confirm` | Confirm with code | कोड से पक्का करें | – |
| `stop_delivered_title` | Delivered to Bansal Kirana | बंसल किराना को दे दिया | – |
| `stop_delivered_body` | Bansal ji confirmed 3 Horlicks and 8 Good Day. | बंसल जी ने 3 हॉर्लिक्स और 8 गुड डे पक्का किए। | – |
| `stop_next_arora` | Next stop: Arora Kirana | अगला स्टॉप: अरोड़ा किराना | – |
| `stop_changed_from` | Was {n} | पहले {n} | ਪਹਿਲਾਂ {n} |

## 04 Live change

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `replan_banner_title` | Route changed | रूट बदला | – |
| `replan_banner_body` | School Road Store said yes to 4 more Horlicks, the ones Bansal Kirana didn't take. | स्कूल रोड स्टोर ने 4 और हॉर्लिक्स के लिए हाँ कहा, जो बंसल किराना ने नहीं लिए। | – |
| `replan_what` | What changed for you | आपके लिए क्या बदला | – |
| `replan_sharma_line` | Pick up 9 Horlicks, not 5 | 5 नहीं, 9 हॉर्लिक्स उठाएँ | – |
| `replan_school_line` | Drop 6 Horlicks, not 2 | 2 नहीं, 6 हॉर्लिक्स दें | – |
| `replan_bansal_line` | Still 3 Horlicks, 8 Good Day | वही 3 हॉर्लिक्स, 8 गुड डे | – |
| `replan_got_it` | Got it | समझ गया | – |
| `replan_changed_tag` | Changed | बदला | – |
| `replan_at` | Changed at 9:14 by the planner, approved by both owners | 9:14 पर बदला, दोनों मालिकों ने हाँ कहा | – |
| `replan_removed_body` | Arora Kirana said no to Good Day before you reached them. Their stop is removed. | अरोड़ा किराना ने गुड डे को मना किया। उनका स्टॉप हटा दिया। | – |
| `replan_removed_line` | Pick up 8 Good Day at Sharma, not 13 | शर्मा से 13 नहीं, 8 गुड डे उठाएँ | – |
| `replan_removed_tag` | Removed | हटाया | – |
| `replan_after_pickup` | Already on the van? Bring them back to the godown. | गाड़ी में आ चुका है? गोदाम वापस लाएँ। | – |
| `replan_listen` | Listen to the change | बदलाव सुनें | – |

## 05 Exceptions

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `ex_sheet_title` | What's the problem? | क्या दिक्कत है? | – |
| `ex_closed` | Shop is closed | दुकान बंद है | – |
| `ex_closed_sub` | Shutter down, no one there | शटर बंद, कोई नहीं है | – |
| `ex_absent` | Owner is not there | मालिक नहीं हैं | – |
| `ex_absent_sub` | Staff can't confirm | स्टाफ़ पक्का नहीं कर सकता | – |
| `ex_mismatch` | Count doesn't match | गिनती नहीं मिल रही | – |
| `ex_mismatch_sub` | More or fewer than planned | तय से कम या ज़्यादा | – |
| `ex_refuse` | Owner says no | मालिक मना कर रहे हैं | – |
| `ex_refuse_sub` | Won't give or won't take | देना या लेना नहीं चाहते | – |
| `ex_photo` | Add a photo | फ़ोटो जोड़ें | – |
| `ex_closed_title` | Shop closed | दुकान बंद | – |
| `ex_closed_body` | We'll move Sethi General Store to the end of today's route. The 19 Dettol stay on the van. | सेठी जनरल स्टोर को आज के रूट के आखिर में कर देंगे। 19 डेटॉल गाड़ी में रहेंगे। | – |
| `ex_closed_choice_a` | Try again at the end | आखिर में फिर कोशिश | – |
| `ex_closed_choice_b` | Next visit (Thursday) | अगली बार (गुरुवार) | – |
| `ex_send_report` | Send report | रिपोर्ट भेजें | – |
| `ex_mm_title` | Count doesn't match | गिनती नहीं मिल रही | – |
| `ex_mm_body` | You counted 7. The plan says 9. Sharma ji sees both numbers and confirms what you counted. | आपने 7 गिने। प्लान में 9 हैं। शर्मा जी दोनों संख्या देखकर आपकी गिनती पक्की करेंगे। | – |
| `ex_mm_counted` | You counted | आपने गिने | – |
| `ex_mm_planned` | Plan | प्लान | – |
| `ex_mm_why` | Why? (optional) | क्यों? (ज़रूरी नहीं) | – |
| `ex_mm_reason` | 2 packs sold this morning | सुबह 2 पैक बिक गए | – |
| `ex_mm_send` | Send 7 to owner | मालिक को 7 भेजें | – |
| `ex_mm_note` | The office gets a report. Bansal Kirana and School Road may get fewer; the planner fixes it. | ऑफ़िस को रिपोर्ट जाएगी। बंसल और स्कूल रोड को कम मिल सकता है; प्लानर ठीक करेगा। | – |
| `ex_refuse_title` | Owner says no | मालिक मना कर रहे हैं | – |
| `ex_refuse_body` | Don't argue. Pick a reason, and the office talks to Arora ji. | बहस न करें। कारण चुनें, ऑफ़िस अरोड़ा जी से बात करेगा। | – |
| `ex_r_no_space` | No space on the shelf | शेल्फ़ में जगह नहीं | – |
| `ex_r_changed_mind` | Changed their mind | मन बदल गया | – |
| `ex_r_quality` | Doesn't like the packs | पैक पसंद नहीं | – |
| `ex_r_other` | Something else | कुछ और | – |
| `ex_refuse_keep` | The 5 Good Day stay on the van and go back to the godown. | 5 गुड डे गाड़ी में रहेंगे और गोदाम वापस जाएँगे। | – |
| `ex_to_dayend` | Go to day end | दिन का हिसाब देखें | – |
| `ex_cancel` | Cancel | रद्द करें | – |
| `ex_sent_title` | Report sent | रिपोर्ट भेज दी | – |
| `ex_sent_body` | Gupta Distributors sees it on the dashboard now. Go on to the next stop. | गुप्ता डिस्ट्रीब्यूटर्स को डैशबोर्ड पर अभी दिख रहा है। अगले स्टॉप पर जाएँ। | – |

## 06 Day end

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `dayend_title` | Day end | दिन का हिसाब | – |
| `dayend_all_done` | Route done | रूट पूरा | – |
| `dayend_summary` | 5 of 6 stops done · 1 report | 6 में से 5 स्टॉप पूरे · 1 रिपोर्ट | – |
| `dayend_picked` | Picked up | उठाया | – |
| `dayend_dropped` | Dropped | दिया | – |
| `dayend_papers_given` | Papers given | कागज़ दिए | – |
| `dayend_paper_missing` | INV-2294 not given · Arora Kirana | INV-2294 नहीं दिया · अरोड़ा किराना | – |
| `dayend_back_godown` | Bring back to the godown | गोदाम वापस लाएँ | – |
| `dayend_back_line` | 5 Good Day ₹20 pack · Arora Kirana said no | 5 गुड डे ₹20 पैक · अरोड़ा किराना ने मना किया | – |
| `dayend_sync_ok` | Everything is sent | सब भेज दिया | – |
| `dayend_sync_ok_sub` | Last sent 13:42 | आखिरी बार 13:42 पर भेजा | – |
| `dayend_finish` | Finish day | दिन खत्म करें | – |
| `dayend_sync_wait` | 2 not sent yet | 2 अभी नहीं भेजे | – |
| `dayend_sync_wait_sub` | They send by themselves when the network is back. Don't uninstall the app. | नेटवर्क आते ही अपने आप चले जाएँगे। ऐप न हटाएँ। | – |
| `dayend_finish_wait` | Finish anyway | फिर भी खत्म करें | – |
| `dayend_q_bansal` | Bansal Kirana · count 3 Horlicks, 8 Good Day | बंसल किराना · गिनती 3 हॉर्लिक्स, 8 गुड डे | – |
| `dayend_q_arora` | Arora Kirana · report: owner says no | अरोड़ा किराना · रिपोर्ट: मालिक ने मना किया | – |
| `dayend_thanks` | Thank you, Gurpreet. Next route Thursday. | धन्यवाद गुरप्रीत। अगला रूट गुरुवार को। | – |

## 07 Offline

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `net_offline` | No network. You can keep working; counts are saved on this phone. | नेटवर्क नहीं है। काम जारी रखें; गिनती फ़ोन में सेव है। | – |
| `net_offline_short` | Offline | ऑफ़लाइन | – |
| `net_count_saved` | Count saved on this phone | गिनती फ़ोन में सेव | – |
| `net_count_saved_body` | It goes to Bansal ji when the network is back. They can still confirm then. | नेटवर्क आते ही बंसल जी को जाएगी। वे तब पक्का कर सकते हैं। | – |
| `net_will_send` | Will send when online | नेटवर्क आते ही भेजेंगे | – |
| `net_queue_title` | Waiting to send (2) | भेजना बाकी (2) | – |
| `net_back` | Back online. 2 sent. | नेटवर्क आ गया। 2 भेज दिए। | – |
| `net_view` | View | देखें | – |
| `net_plan_arrived` | While you were offline, the route changed | आप ऑफ़लाइन थे, तब रूट बदला | – |
| `net_plan_arrived_body` | School Road Store now takes 6 Horlicks. Your count at Bansal Kirana was sent first. | स्कूल रोड स्टोर अब 6 हॉर्लिक्स लेगा। बंसल किराना की आपकी गिनती पहले भेजी गई। | – |
| `net_failed` | Couldn't send | नहीं भेज सके | – |
| `net_failed_line` | Sethi General Store · count 19 Dettol | सेठी जनरल स्टोर · गिनती 19 डेटॉल | – |
| `net_send_again` | Send again | फिर भेजें | – |

## Settings and location consent

| Key | English | Hindi | Punjabi |
|---|---|---|---|
| `settings_language` | Language | भाषा | ਭਾਸ਼ਾ |
| `settings_location` | Location while on route | रूट पर लोकेशन | – |
| `settings_help` | Help | मदद | – |
| `settings_loc_title` | Share your location while on the route? | रूट के दौरान अपनी लोकेशन दिखाएँ? | – |
| `settings_loc_body` | The office sees where the van is, so shops know when you will reach them. | ऑफ़िस देखेगा गाड़ी कहाँ है, ताकि दुकानों को पता रहे आप कब पहुँचेंगे। | – |
| `settings_loc_f1` | Only between Start route and Finish day | सिर्फ़ ‘रूट शुरू’ से ‘दिन खत्म’ तक | – |
| `settings_loc_f2` | Shops see only when you will arrive, not the map | दुकानें सिर्फ़ पहुँचने का समय देखती हैं, नक्शा नहीं | – |
| `settings_loc_f3` | Turn it off any time in Settings | सेटिंग्स में कभी भी बंद करें | – |
| `settings_loc_yes` | Allow while on route | रूट पर चालू करें | – |
| `settings_loc_no` | Not now | अभी नहीं | – |
| `settings_loc_no_note` | Without it the route still works; the office only sees each stop when you finish it. | इसके बिना भी रूट चलेगा; ऑफ़िस को हर स्टॉप पूरा होने पर ही दिखेगा। | – |
