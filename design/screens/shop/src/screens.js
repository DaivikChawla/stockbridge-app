// Shop app mock-up boards. Design artefact, not app code.
// shop.html?board=<id>&mode=light|dark renders one board: the screen's states side by side
// plus motion and state notes. Copy comes from strings.js; numbers are the seed's synthetic demo data.

let LANG = "hi";
const IDX = { en: 0, hi: 1, pa: 2 };
const MISSING = new Set();
function t(key, p = {}) {
  const [g, k] = key.split(".");
  const e = window.STRINGS[g] && window.STRINGS[g][k];
  if (!e) throw new Error("no string " + key);
  let s = e[IDX[LANG]];
  if (!s) { MISSING.add(LANG + ":" + key); s = e[0]; }
  return s.replace(/\{(\w+)\}/g, (m, n) => (p[n] !== undefined ? p[n] : m));
}
const rs = (n) => "₹" + n.toLocaleString("en-IN");
const ic = (n, cls = "") => `<span class="icon ${cls}" aria-hidden="true">${n}</span>`;
const tag = (kind, icon, text) => `<span class="tag ${kind}">${icon ? ic(icon) : ""}${text}</span>`;
const sim = () => tag("sim", "science", t("common.simulated"));

// ---------- chrome ----------
function statusBar(offline) {
  return `<div class="status"><span>10:42</span><span class="icons">${ic("signal_cellular_alt")}${ic(offline ? "wifi_off" : "wifi")}${ic("battery_5_bar")}</span></div>`;
}
function navbar(on, badge = 2) {
  const items = [["home", "home"], ["counter", "point_of_sale"], ["requests", "inbox"], ["stock", "inventory_2"], ["bills", "receipt_long"]];
  return `<div class="navbar">${items.map(([k, i]) => `<span class="nav-item ${k === on ? "on" : ""}"><span class="nav-pill">${ic(i, k === on ? "filled" : "")}</span>${k === "requests" && badge ? `<span class="badge">${badge}</span>` : ""}${t("nav." + k)}</span>`).join("")}</div>`;
}
function appbar({ title, sub, back, actions = "" }) {
  return `<div class="appbar">${back ? `<span class="iconbtn back">${ic("arrow_back")}</span>` : ""}<span class="title">${title}${sub ? `<span class="sub">${sub}</span>` : ""}</span>${actions}</div>`;
}
function phone({ title, sub, back, actions, nav, badge, banner = "", body, bodyClass = "", overlay = "", offline = false, noAppbar = false }) {
  return `<div class="phone ${nav ? "" : "nonav"}" lang="${LANG}">
    ${statusBar(offline)}${banner}
    ${noAppbar ? "" : appbar({ title, sub, back, actions })}
    <div class="body ${bodyClass}">${body}</div>
    ${nav ? navbar(nav, badge) : ""}<div class="gesture"></div>
    ${overlay}
  </div>`;
}
const iconbtn = (i, cls = "") => `<span class="iconbtn ${cls}">${ic(i)}</span>`;
const btn = (kind, text, icon, extra = "") => `<button class="btn ${kind} ${extra}">${icon ? ic(icon) : ""}${text}</button>`;
const qline = (q, name, small, amt, cls = "", amtSmall = "") =>
  `<div class="qline ${cls}"><span class="q">${q}×</span><span class="n">${name}${small ? `<small>${small}</small>` : ""}</span><span class="a">${amt}${amtSmall ? `<small>${amtSmall}</small>` : ""}</span></div>`;
const li = ({ name, sub, end = "", lead, cls = "" }) =>
  `<div class="li ${lead ? "has-lead" : ""} ${cls}">${lead ? `<span class="lead">${ic(lead)}</span>` : ""}<span class="name">${name}</span><span class="end">${end}</span>${sub ? `<span class="sub">${sub}</span>` : ""}</div>`;
const segbtn = (opts, on) => `<div class="segbtn">${opts.map(([icon, text], i) => `<span class="${i === on ? "on" : ""}">${icon ? ic(icon, i === on ? "filled" : "") : ""}${text}</span>`).join("")}</div>`;
const modeSwitch = (on) => segbtn([["hearing", t("home.auto")], ["touch_app", t("home.manual")]], on);
const settingsBtn = () => iconbtn("settings");

// ---------- shared frames ----------
function homeMain() {
  return phone({
    title: t("common.shop"), sub: t("common.date_today"), actions: settingsBtn(), nav: "home",
    body: `
      <div class="card low">
        <div class="between"><span class="muted">${t("home.sales_today")}</span>${tag("plain", "receipt_long", t("home.bills_count", { n: 37 }))}</div>
        <div class="money-xl">${rs(4820)}</div>
        <div class="between"><span class="muted s">${t("home.upi_cash", { upi: rs(3940), cash: rs(880) })}</span><span class="row nowrap s" style="color:var(--sb-primary);font-weight:600">${t("home.report")}${ic("chevron_right")}</span></div>
      </div>
      ${modeSwitch(0)}
      <h2 class="sect">${t("home.needs_you")}</h2>
      <div class="card">
        <div class="meta"><span class="row nowrap">${ic("local_shipping")}${t("req.give_kind")}</span>${tag("warn", "schedule", LANG === "en" ? "17 Jan" : LANG === "pa" ? "17 ਜਨਵਰੀ" : "17 जनवरी")}</div>
        <p class="p">${t("home.req_short")}</p>
        <div class="between">${btn("filled", t("home.open"))}<span class="muted s">${t("home.req_more")}</span></div>
      </div>
      <div class="seg">
        ${li({ lead: "event_busy", name: t("home.expiring"), sub: t("home.expiring_sub"), end: tag("danger", "error", LANG === "en" ? "2 days" : LANG === "pa" ? "2 ਦਿਨ" : "2 दिन") })}
        ${li({ lead: "menu_book", name: t("home.khata"), sub: t("home.khata_sub"), end: ic("chevron_right") })}
        ${li({ lead: "shopping_cart", name: t("home.reorder"), sub: t("home.reorder_sub"), end: ic("chevron_right") })}
      </div>`,
  });
}

function listenHead(sub = t("counter.listening_sub"), off = false) {
  return `<div class="listen"><span class="mic-shape ${off ? "off" : ""}">${ic(off ? "mic_off" : "mic", "filled")}</span><span class="col tight"><b class="h-sm">${off ? t("home.manual") : t("counter.listening")}</b><span class="s muted">${sub}</span></span></div>`;
}

function counterQuestion() {
  const bg = `${modeSwitch(0)}${listenHead()}
    <div class="transcript"><div class="heard">${t("counter.heard_text2")}</div></div>
    <div class="lines">${qline(1, t("item.surf"), t("item.pack_unsure"), "?", "unsure")}${qline(1, t("item.goodday"), t("item.pack_unsure"), "?", "unsure")}</div>`;
  const sheet = `<div class="overlay"><div class="sheet">
      <span class="handle"></span>
      <div class="between"><span class="money-lg">${t("counter.q_title", { amt: rs(30) })}</span>${iconbtn("volume_up", "tonal")}</div>
      <h2 class="h-md">${t("counter.q_ask")}</h2>
      <div class="btns two">
        <button class="answer"><b>₹10</b><span>${t("counter.q_opt_a")}</span></button>
        <button class="answer"><b>₹20</b><span>${t("counter.q_opt_b")}</span></button>
      </div>
      <p class="s muted" style="margin:0">${t("counter.q_why")}</p>
      ${btn("text", t("counter.q_later"), "", "full")}
    </div><div class="gesture" style="background:var(--sb-surface-container-low)"></div></div>`;
  return phone({ title: t("counter.title"), nav: "counter", body: bg, overlay: sheet });
}

function giveCard() {
  return `<div class="card">
    <div class="meta"><span class="row nowrap">${ic("local_shipping")}${t("req.give_kind")}</span>${tag("warn", "schedule", LANG === "en" ? "17 Jan" : LANG === "pa" ? "17 ਜਨਵਰੀ" : "17 जनवरी")}</div>
    <p class="p">${t("req.give_body")}</p>
    <div class="amount">${rs(2160)} <small>${t("req.credit_note")}</small></div>
    <div class="row">${btn("tonal", t("req.give_yes"))}${btn("outlined", t("req.give_some"))}${btn("text", t("req.not_now"))}</div>
  </div>`;
}
function clearCard() {
  return `<div class="card">
    <div class="meta"><span class="row nowrap">${ic("sell")}${t("req.clear_kind")}</span>${tag("warn", "schedule", LANG === "en" ? "25 days" : LANG === "pa" ? "25 ਦਿਨ" : "25 दिन")}</div>
    <p class="p">${t("req.clear_body")}</p>
    <div class="amount">${rs(130)} <small>${t("req.clear_you_get")}</small></div>
    <div class="row">${btn("tonal", t("req.clear_yes"))}${btn("outlined", t("req.clear_some"))}${btn("text", t("req.not_now"))}</div>
  </div>`;
}
function refusedCard() {
  return `<div class="card info"><div class="head">${ic("info")}${t("req.info_kind")}</div><p class="p">${t("req.refused_body")}</p><div>${btn("text", t("req.see_claim"), "description")}</div></div>`;
}
function reqInbox() {
  return phone({ title: t("req.title"), sub: t("req.sub"), nav: "requests", body: giveCard() + clearCard() + refusedCard() });
}

function billsList({ offline = false, waiting = false, failed = false, snack = "", banner = "" } = {}) {
  const rows = [
    ["10:42", "3 " + t("item.parle_g_10") + ", 1 " + t("item.surf"), 50, "UPI", waiting ? tag("info", "cloud_upload", t("bills.st_waiting")) : tag("ok", "check_circle", t("bills.st_saved")), "qr_code_2"],
    ["10:38", t("item.surf") + ", " + t("item.goodday"), 30, "UPI", failed ? tag("danger", "error", t("bills.st_failed")) : tag("warn", "help", t("bills.st_needs")), "qr_code_2"],
    ["10:31", "2 " + t("item.maggi") + ", 1 " + t("item.lays"), 38, "UPI", waiting ? tag("info", "cloud_upload", t("bills.st_waiting")) : tag("ok", "check_circle", t("bills.st_saved")), "qr_code_2"],
    ["10:20", t("item.tata_salt"), 28, t("bills.st_cash"), waiting ? tag("info", "cloud_upload", t("bills.st_waiting")) : tag("plain", "payments", t("bills.st_cash")), "payments"],
    ["10:12", t("item.dairymilk"), 10, "UPI", tag("ok", "check_circle", t("bills.st_saved")), "qr_code_2"],
    ["10:05", t("item.atta"), 285, "UPI", tag("ok", "check_circle", t("bills.st_saved")), "qr_code_2"],
  ];
  return phone({
    title: t("bills.title"), nav: "bills", offline, banner,
    body: `${segbtn([["", t("bills.day")], ["", t("bills.yesterday")], ["", t("bills.week")]], 0)}
      <div class="s muted">${t("bills.summary")}</div>
      <div class="seg">${rows.map(([time, items, amt, via, st, lead]) => li({ lead, name: items, sub: `${time} · ${via}`, end: `<span class="amt">${rs(amt)}</span>${st}` })).join("")}</div>`,
    overlay: snack,
  });
}

// ---------- boards ----------
const B = {};

B["onboarding-consent"] = {
  title: "01 Onboarding: language and consent",
  lede: "First run on the counter phone. The owner picks a language (the page reads itself out), then three consent screens in plain words. Nothing listens or reads alerts until the owner says yes.",
  frames: [
    ["Language, read out loud", () => phone({
      noAppbar: true,
      body: `<div style="height:24px"></div>
        <div class="col tight"><h1 class="h-lg">${t("onboard.lang_title")}</h1><span class="h-sm muted" lang="en">Choose your language</span><span class="h-sm muted" lang="pa">ਆਪਣੀ ਭਾਸ਼ਾ ਚੁਣੋ</span></div>
        <div class="listen" style="color:var(--sb-on-surface-variant)">${ic("volume_up")}<span class="s">${t("onboard.lang_speaking")}</span></div>
        <div class="col">
          <div class="lang on"><span class="radio on"></span><span><b>हिन्दी</b><small>Hindi</small></span>${iconbtn("volume_up")}</div>
          <div class="lang"><span class="radio"></span><span><b lang="en">English</b><small>अंग्रेज़ी</small></span>${iconbtn("volume_up")}</div>
          <div class="lang"><span class="radio"></span><span><b lang="pa">ਪੰਜਾਬੀ</b><small>Punjabi</small></span>${iconbtn("volume_up")}</div>
        </div>
        <div class="grow"></div><p class="s muted" style="margin:0">${t("onboard.lang_change_later")}</p>
        ${btn("filled lg", t("common.next"), "", "full")}`,
    })],
    ["Microphone consent", () => phone({
      back: true, title: "", actions: `<span class="progress-text" style="margin-left:auto;padding-right:12px">${t("onboard.step", { n: 1, of: 3 })}</span>`,
      body: `<span class="consent-ic">${ic("mic")}</span>
        <h1 class="h-lg">${t("onboard.mic_title")}</h1>
        <p class="p">${t("onboard.mic_body")}</p>
        <div class="facts">
          <div class="fact">${ic("hearing")}<span>${t("onboard.mic_fact1")}</span></div>
          <div class="fact">${ic("delete")}<span>${t("onboard.mic_fact2")}</span></div>
          <div class="fact">${ic("toggle_off")}<span>${t("onboard.mic_fact3")}</span></div>
        </div>
        <div class="grow"></div>
        <div class="btns">${btn("filled lg", t("onboard.mic_yes"), "", "full")}${btn("text", t("onboard.mic_no"), "", "full")}</div>
        ${iconbtnRow()}`,
    })],
    ["Payment alerts consent", () => phone({
      back: true, title: "", actions: `<span class="progress-text" style="margin-left:auto;padding-right:12px">${t("onboard.step", { n: 2, of: 3 })}</span>`,
      body: `<span class="consent-ic">${ic("notifications")}</span>
        <h1 class="h-lg">${t("onboard.notif_title")}</h1>
        <p class="p">${t("onboard.notif_body")}</p>
        <div class="facts">
          <div class="fact">${ic("currency_rupee")}<span>${t("onboard.notif_fact1")}</span></div>
          <div class="fact">${ic("open_in_new")}<span>${t("onboard.notif_fact2")}</span></div>
        </div>
        <div class="grow"></div>
        <div class="btns">${btn("filled lg", t("onboard.notif_yes"), "", "full")}${btn("text", t("onboard.notif_no"), "", "full")}</div>
        ${iconbtnRow()}`,
    })],
    ["Data use", () => phone({
      back: true, title: "", actions: `<span class="progress-text" style="margin-left:auto;padding-right:12px">${t("onboard.step", { n: 3, of: 3 })}</span>`,
      body: `<span class="consent-ic">${ic("shield")}</span>
        <h1 class="h-lg">${t("onboard.data_title")}</h1>
        <div class="facts">
          <div class="fact">${ic("receipt_long")}<span>${t("onboard.data_keep")}</span></div>
          <div class="fact">${ic("local_shipping")}<span>${t("onboard.data_who")}</span></div>
          <div class="fact">${ic("lock")}<span><b>${t("onboard.data_others")}</b></span></div>
          <div class="fact">${ic("mic_off")}<span>${t("onboard.data_voice")}</span></div>
          <div class="fact">${ic("delete")}<span>${t("onboard.data_delete")}</span></div>
        </div>
        <div class="grow"></div>
        ${btn("filled lg", t("onboard.data_yes"), "", "full")}
        ${iconbtnRow()}`,
    })],
  ],
  notes: {
    Enter: ["Each consent screen slides in from the right (default spatial); the icon tile is still.", "The language page starts speaking itself once (Bulbul voice, prompt 16). The row being read is highlighted, nothing loops."],
    Select: ["Language row: shape morphs from 20 to 28 dp corners and fills secondary container (fast spatial).", "The UI switches language in place on select, no restart."],
    Success: ["Consent is saved with a timestamp. No animation beyond the page transition."],
    States: ["Refusing the mic leads to Manual mode only (next board). Refusing payment alerts means the owner types the amount or taps Cash.", "Every consent can be withdrawn in Settings.", "A Listen button on each page reads it out for owners who read slowly."],
  },
};
function iconbtnRow() {
  return `<div class="row" style="justify-content:center;color:var(--sb-primary)"><span class="row nowrap" style="min-height:48px;font-weight:600">${ic("volume_up")}${t("common.listen")}</span></div>`;
}

B["onboarding-setup"] = {
  title: "01 Onboarding: assisted setup and catalogue",
  lede: "A JanAI Café helper can set the shop up. The helper's ID is stored for the onboarding payment. The catalogue comes from a photo of a distributor bill; in the demo it loads a sample Tally file and says so.",
  frames: [
    ["Who is setting up", () => phone({
      back: true, title: "",
      body: `<h1 class="h-lg">${t("onboard.who_title")}</h1>
        <div class="col">
          <div class="lang"><span class="radio"></span><span><b style="font-size:18px">${t("onboard.who_self")}</b></span>${ic("storefront")}</div>
          <div class="lang on"><span class="radio on"></span><span><b style="font-size:18px">${t("onboard.who_helper")}</b></span>${ic("support_agent")}</div>
        </div>
        <div class="field focus"><label>${t("onboard.helper_id")}</label><span class="v">JC-PTA-0142</span></div>
        <div class="field"><label>${t("onboard.shop_name")}</label><span class="v">${t("common.shop")}</span></div>
        <div class="field"><label>${t("onboard.owner_phone")}</label><span class="v">98140 52731</span></div>
        <p class="s muted" style="margin:0">${t("onboard.helper_note")}</p>
        <div class="grow"></div>${btn("filled lg", t("common.next"), "", "full")}`,
    })],
    ["Photo of a distributor bill (Simulated)", () => phone({
      back: true, title: t("onboard.cat_title"),
      body: `<p class="p">${t("onboard.cat_body")}</p>
        <div class="photo"><div class="paper"><i class="w"></i><i></i><i></i><i style="width:80%"></i><i></i><i style="width:70%"></i><i></i><i style="width:85%"></i><i></i><i style="width:60%"></i><i></i><i style="width:75%"></i></div><span class="frame-guide"></span></div>
        <div class="card info"><div class="head">${sim()}</div><p class="p">${t("onboard.cat_sim_note")}</p></div>
        <div class="grow"></div>${btn("filled lg", t("onboard.cat_shoot"), "photo_camera", "full")}`,
    })],
    ["Items found, check prices", () => phone({
      back: true, title: t("onboard.cat_found"), actions: `<span style="margin-left:auto;padding-right:8px">${sim()}</span>`,
      body: `<p class="p muted">${t("onboard.cat_check")}</p>
        <div class="seg">
          ${li({ name: t("item.parle_g_10") + " " + t("item.small"), sub: t("stock.in_stock_n", { n: 14 }), end: `<span class="amt">₹10</span>` })}
          ${li({ name: t("item.surf_20"), sub: t("stock.in_stock_n", { n: 6 }), end: `<span class="amt">₹20</span>` })}
          ${li({ name: t("item.horlicks"), sub: t("stock.in_stock_n", { n: 9 }), end: `<span class="amt">₹250</span>` })}
          ${li({ name: t("item.tata_salt"), sub: t("stock.in_stock_n", { n: 10 }), end: `<span class="amt">₹28</span>` })}
        </div>
        <span class="s muted">${t("onboard.cat_more")}</span>
        <div class="grow"></div>${btn("filled lg", t("onboard.cat_ok"), "", "full")}`,
    })],
    ["Mic refused: Manual only", () => phone({
      noAppbar: true, bodyClass: "center",
      body: `<span class="mic-shape off" style="width:72px;height:72px">${ic("touch_app", "filled")}</span>
        <h1 class="h-lg">${t("onboard.manual_only_title")}</h1>
        <p class="p">${t("onboard.manual_only_body")}</p>
        <p class="p muted">${t("onboard.manual_only_later")}</p>
        <div style="height:24px"></div>${btn("filled lg", t("onboard.manual_only_ok"), "", "full")}`,
    })],
  ],
  notes: {
    Enter: ["Camera view fades through from the previous page.", "Found items arrive as a list that grows in place (each row fades in, 30 ms apart); no counting animation on prices."],
    Select: ["Choice rows morph shape on select, as on the language page.", "Tapping a price opens it inline for editing."],
    Success: ["'Prices are right' saves the catalogue and opening stock, then goes to the counter with a confirm haptic."],
    States: ["Photo unreadable: 'Couldn't read this bill. Try a flatter photo, with light from above.' and the camera stays open.", "Simulated tag on both the photo step and the list (AGENTS §5).", "Helper ID is optional when the owner sets up alone."],
  },
};

B["home"] = {
  title: "02 Home",
  lede: "One look tells the owner today's money and the one thing that needs them. Auto or Manual is a single switch. Everything else is one tap away.",
  frames: [
    ["Today, one request waiting", homeMain],
    ["First day, no bills yet", () => phone({
      title: t("common.shop"), sub: t("common.date_today"), actions: settingsBtn(), nav: "home", badge: 0,
      body: `<div class="card low"><span class="muted">${t("home.sales_today")}</span><div class="money-xl">₹0</div></div>
        <div class="col"><span class="s muted">${t("home.mode")}</span>${modeSwitch(0)}</div>
        <div class="state" style="padding:24px">${ic("point_of_sale")}<h2 class="h-md">${t("home.empty_title")}</h2><p class="p">${t("home.empty_body")}</p>${btn("filled", t("home.empty_cta"))}</div>
        <p class="s muted" style="margin:0">${t("home.nothing_waiting")}</p>`,
    })],
    ["Loading", () => phone({
      title: t("common.shop"), sub: t("common.date_today"), actions: settingsBtn(), nav: "home", badge: 0,
      body: `<div class="card low"><span class="muted">${t("home.sales_today")}</span><div class="sk" style="height:48px;width:60%"></div><div class="sk" style="height:16px;width:80%"></div></div>
        <div class="col"><span class="s muted">${t("home.mode")}</span>${modeSwitch(0)}</div>
        <div class="loadrow"><span class="loadshape"></span><span>${t("common.loading")}</span></div>
        <div class="sk" style="height:150px;border-radius:16px"></div>
        <div class="sk" style="height:64px;border-radius:16px"></div>`,
    })],
    ["Couldn't load", () => phone({
      title: t("common.shop"), sub: t("common.date_today"), actions: settingsBtn(), nav: "home",
      banner: `<div class="banner err">${ic("cloud_off")}<span>${t("home.error_title")}<br><span style="opacity:.9">${t("home.error_body")}</span><span class="act">${t("common.retry")}</span></span></div>`,
      body: `<div class="card low">
        <div class="between"><span class="muted">${t("home.sales_today")}</span>${tag("plain", "schedule", t("home.as_of"))}</div>
        <div class="money-xl">${rs(4310)}</div>
        <div class="muted s">${t("home.upi_cash", { upi: rs(3530), cash: rs(780) })}</div></div>
        <div class="col"><span class="s muted">${t("home.mode")}</span>${modeSwitch(0)}</div>`,
    })],
  ],
  notes: {
    Enter: ["Sales number appears settled, no count-up on open (money never bounces).", "A new request slides in at the top of 'Needs you' (default spatial) and the nav badge updates."],
    Select: ["Auto/Manual: the selected segment morphs to a full pill (fast spatial) with a light haptic.", "Request card to Requests detail: shared-element transition on the card."],
    Success: ["When a bill saves elsewhere, today's total cross-fades to the new value (default effects)."],
    States: ["Empty: first day, one action to the counter.", "Loading: skeleton blocks plus the M3 loading indicator, never longer than the network call.", "Error: last saved numbers stay visible with their time; bills still save to the outbox.", "Only one filled button on the screen: Open."],
  },
};

B["counter-auto"] = {
  title: "03 Counter, Auto mode",
  lede: "The phone on the counter listens while Auto is on. Items appear as the customer says them. The UPI alert closes the bill when the items add up to the amount paid.",
  frames: [
    ["Listening, no customer yet", () => phone({
      title: t("counter.title"), nav: "counter",
      body: `${modeSwitch(0)}${listenHead()}
        <div class="state" style="padding:32px 20px;justify-items:center;text-align:center">${ic("graphic_eq")}<p class="p muted">${t("counter.waiting_customer")}</p></div>`,
    })],
    ["Customer speaking, items appear", () => phone({
      title: t("counter.title"), nav: "counter",
      body: `${modeSwitch(0)}${listenHead()}
        <div class="transcript"><div class="heard">${t("counter.heard_text")}</div></div>
        <span class="s muted">${t("counter.heard_items")}</span>
        <div class="lines">${qline(3, t("item.parle_g_10"), "₹10", "₹30")}${qline(1, t("item.surf"), t("item.pack_unsure"), "?", "unsure new")}</div>
        <div class="payment"><div class="between"><span class="h-sm">${t("counter.wait_pay")}</span>${ic("hourglass_top")}</div><span class="muted">${t("counter.could_be", { a: rs(40), b: rs(50) })}</span>
          <div class="row">${btn("outlined", t("counter.cash"), "payments")}${btn("text", t("counter.type_amount"), "dialpad")}</div></div>`,
    })],
    ["UPI amount arrives", () => phone({
      title: t("counter.title"), nav: "counter",
      body: `${modeSwitch(0)}${listenHead()}
        <div class="lines">${qline(3, t("item.parle_g_10"), "₹10", "₹30")}${qline(1, t("item.surf"), t("item.pack_unsure"), "?", "unsure")}</div>
        <div class="payment got"><span class="via">${ic("qr_code_2")}${t("counter.via", { app: "PhonePe", time: "10:42" })}</span>
          <span class="money-xl">${t("counter.received", { amt: rs(50) })}</span>
          <div class="loadrow" style="color:inherit"><span class="loadshape" style="width:24px;height:24px"></span><span>${t("counter.checking")}</span></div></div>`,
    })],
    ["Match: bill saved", () => phone({
      title: t("counter.title"), nav: "counter",
      body: `${modeSwitch(0)}
        <div class="card ok"><div class="head">${ic("check_circle", "filled")}<span class="h-md">${t("counter.saved", { amt: rs(50) })}</span></div><span>${t("counter.saved_sub")}</span></div>
        <div class="lines">${qline(3, t("item.parle_g_10"), "₹10", "₹30")}${qline(1, t("item.surf"), t("item.pack_20"), "₹20")}</div>
        <div class="total"><span>UPI · PhonePe</span><span class="money-lg">${rs(50)}</span></div>
        <div>${btn("text", t("counter.undo"), "undo")}</div>
        <div class="divider"></div>
        ${listenHead(t("counter.next_customer"))}`,
    })],
  ],
  notes: {
    Enter: ["The mic shape is the only looping motion in the app: a slow shape morph while it hears speech, still when quiet, gone when the mic is off.", "Each heard item pops in where it will stay (fast spatial). An unsure pack size shows in the warning colour with words, not just colour."],
    Select: ["Tapping a heard line opens it for a quick fix (count, pack)."],
    Success: ["UPI card rises into place (default spatial). On a match the amount settles, the success colour fades in (default effects) and a CONFIRM haptic fires.", "The saved card stays 10 s with Undo, then the counter clears for the next customer."],
    States: ["Here Surf is ₹10 or ₹20; ₹50 paid means ₹20 (3 × ₹10 + ₹20). The phone never guesses: if two bills fit, it asks (next board).", "Cash or Type amount are always one tap away while waiting.", "Audio is turned into text and deleted; the line under 'Listening' says so."],
  },
};

B["counter-outcomes"] = {
  title: "03 Counter: the one-tap question, mismatch and errors",
  lede: "When two bills fit the amount, the owner answers one question with one tap. When nothing fits, the bill is held, never saved on a guess. Mic or alert failures always offer the next step.",
  frames: [
    ["Ambiguous: one-tap question", counterQuestion],
    ["Answered: bill saved", () => phone({
      title: t("counter.title"), nav: "counter",
      body: `${modeSwitch(0)}
        <div class="card ok"><div class="head">${ic("check_circle", "filled")}<span class="h-md">${t("counter.saved_after_answer")}</span></div><span>${t("counter.saved_sub")}</span></div>
        <div class="lines">${qline(1, t("item.surf"), t("item.pack_20"), "₹20")}${qline(1, t("item.goodday"), t("item.pack_10"), "₹10")}</div>
        <div class="total"><span>UPI · Google Pay</span><span class="money-lg">${rs(30)}</span></div>
        <div>${btn("text", t("counter.undo"), "undo")}</div><div class="divider"></div>${listenHead(t("counter.next_customer"))}`,
    })],
    ["Doesn't add up", () => phone({
      title: t("counter.title"), nav: "counter",
      body: `${modeSwitch(0)}
        <div class="card err"><div class="head">${ic("error", "filled")}<span class="h-md">${t("counter.mm_title")}</span></div><p class="p">${t("counter.mm_body")}</p></div>
        <div class="lines">${qline(3, t("item.parle_g_10"), "₹10", "₹30")}${qline(1, t("item.dairymilk"), "₹10", "₹10")}</div>
        <div class="col tight"><div class="total"><span>${t("counter.paid_row")}</span><span class="money-lg">${rs(50)}</span></div>
        <div class="total"><span>${t("counter.items_row")}</span><span class="money-lg">${rs(40)}</span></div>
        <div class="r" style="color:var(--sb-error);font-weight:700">${t("counter.short", { amt: rs(10) })}</div></div>
        <div class="btns">${btn("filled lg", t("counter.mm_fix"), "", "full")}${btn("outlined", t("counter.mm_add"), "add", "full")}</div>
        <p class="s muted" style="margin:0">${t("counter.mm_note")}</p>`,
    })],
    ["Mic or payment alert fails", () => phone({
      title: t("counter.title"), nav: "counter",
      banner: `<div class="banner warn">${ic("mic_off")}<span>${t("counter.mic_err")}<span class="act">${t("counter.mic_err_act")}</span></span></div>`,
      body: `${modeSwitch(0)}
        <div class="lines">${qline(1, t("item.tata_salt"), "₹28", "₹28")}</div>
        <div class="card warn"><div class="head">${ic("notifications_off")}<span>${t("counter.notif_err")}</span></div><p class="p">${t("counter.notif_err_sub")}</p>
          <div class="row">${btn("filled", t("counter.type_amount"), "dialpad")}${btn("outlined", t("counter.cash"), "payments")}</div></div>`,
    })],
  ],
  notes: {
    Enter: ["The question sheet rises from the bottom (default spatial) and its question is read aloud once if voice read-back is on.", "Mismatch card appears without movement: error text never animates."],
    Select: ["The tapped answer morphs to a pill and fills (fast spatial), CONFIRM haptic, sheet closes.", "Both answers are equal-weight tonal buttons: neither is a recommendation, so neither is the filled primary."],
    Success: ["Saved card as in Auto mode; the other line follows from the amount (Surf ₹20 means Good Day ₹10)."],
    States: ["'Answer later' keeps the bill in Bills under 'Needs answer'. It is never saved on a guess (PRD journey c).", "Mismatch: items heard ₹40, ₹50 paid. Owner checks the bill or adds the missing item.", "Mic failure: warning banner with one tap to Manual. Alert not read: type the amount or Cash."],
  },
};

B["manual"] = {
  title: "04 Manual mode",
  lede: "For a helper, a noisy shop or an owner who refused the mic. Tap the most-sold items or say them; the same amount check closes the bill.",
  frames: [
    ["Tap items, waiting for payment", () => {
      const tile = (n, p, on = 0) => `<div class="tile ${on ? "on" : ""}"><b>${n}</b><span class="p2">${p}${on ? ` · <b>${on}×</b>` : ""}</span></div>`;
      return phone({
        title: t("counter.title"), nav: "counter",
        body: `${modeSwitch(1)}<span class="s muted">${t("manual.quick")}</span>
          <div class="tiles">${tile(t("item.parle_g_10"), "₹10")}${tile(t("item.maggi"), "₹14", 2)}${tile(t("item.lays"), "₹10", 1)}${tile(t("item.surf"), "₹10")}${tile(t("item.surf"), "₹20")}${tile(t("item.goodday"), "₹10")}${tile(t("item.dairymilk"), "₹10")}${tile(t("item.tata_salt"), "₹28")}
            <div class="tile" style="background:var(--sb-primary-container);color:var(--sb-on-primary-container)">${ic("mic", "filled")}<b>${t("manual.say")}</b></div></div>
          <div class="between"><span class="sect">${t("manual.bill")}</span>${btn("text", t("manual.clear"))}</div>
          <div class="lines">${qline(2, t("item.maggi"), "₹14", "₹28")}${qline(1, t("item.lays"), "₹10", "₹10")}</div>
          <div class="payment"><div class="between"><span class="h-sm">${t("counter.wait_pay")}</span><span class="money-lg" style="font-size:28px">${rs(38)}</span></div>
            <div class="row">${btn("outlined", t("counter.cash"), "payments")}${btn("text", t("counter.type_amount"), "dialpad")}</div></div>`,
      });
    }],
    ["Say the items", () => phone({
      title: t("counter.title"), nav: "counter",
      body: `${modeSwitch(1)}<div class="sk" style="height:300px;border-radius:16px;opacity:.5"></div>`,
      overlay: `<div class="overlay"><div class="sheet">
        <span class="handle"></span>
        <div class="listen"><span class="mic-shape" style="width:72px;height:72px">${ic("mic", "filled")}</span><span class="h-md">${t("manual.speak_now")}</span></div>
        <div class="transcript"><div class="heard">${t("manual.heard_text")}</div></div>
        <div class="lines">${qline(2, t("item.maggi"), "₹14", "₹28", "new")}${qline(1, t("item.lays"), "₹10", "₹10", "new")}</div>
        ${btn("filled lg", t("manual.stop"), "", "full")}</div><div class="gesture" style="background:var(--sb-surface-container-low)"></div></div>`,
    })],
    ["Type the amount", () => phone({
      back: true, title: t("manual.amount_title"),
      body: `<p class="p muted">${t("manual.amount_sub")}</p>
        <div class="display"><span class="money-xl">₹38</span></div>
        <div class="grow"></div>
        <div class="keypad">${["1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0"].map((k) => `<span class="key">${k}</span>`).join("")}<span class="key">${ic("backspace")}</span></div>
        ${btn("filled lg", t("manual.save"), "", "full")}`,
    })],
    ["Saved", () => phone({
      title: t("counter.title"), nav: "counter",
      body: `${modeSwitch(1)}
        <div class="card ok"><div class="head">${ic("check_circle", "filled")}<span class="h-md">${t("counter.saved", { amt: rs(38) })}</span></div><span>${t("counter.saved_sub")}</span></div>
        <div class="lines">${qline(2, t("item.maggi"), "₹14", "₹28")}${qline(1, t("item.lays"), "₹10", "₹10")}</div>
        <div class="total"><span>UPI · Paytm</span><span class="money-lg">${rs(38)}</span></div>
        <div>${btn("text", t("counter.undo"), "undo")}</div>`,
    })],
  ],
  notes: {
    Enter: ["Tiles are still on open; the most-sold order is fixed for the day so hands learn the positions."],
    Select: ["Tap: the tile morphs to a rounder shape, fills primary container and shows the count (fast spatial) with a light haptic. Long-press lowers the count.", "Say items: the sheet rises; heard lines pop in as on the Auto counter."],
    Success: ["Same as Auto: amount settles, success colour fades in, CONFIRM haptic."],
    States: ["Empty bill: the bill area says 'Tap or say the items'.", "The keypad shows only digits; ₹ is fixed. Over ₹10,000 asks to confirm.", "Same three outcomes as Auto (saved, one-tap question, doesn't add up)."],
  },
};

B["bills"] = {
  title: "05 Bills",
  lede: "Every bill of the day with its state in words. A cash bill has nothing to check against, so the owner confirms it, and it stays editable.",
  frames: [
    ["Today's bills", () => billsList()],
    ["Bill detail", () => phone({
      back: true, title: t("bills.detail_title"), actions: iconbtn("more_vert"),
      body: `<div class="between"><span class="money-xl">${rs(50)}</span>${tag("ok", "check_circle", t("bills.st_saved"))}</div>
        <span class="muted">${t("bills.paid_by")}</span>
        <div class="row nowrap" style="color:var(--sb-success)">${ic("task_alt")}<span>${t("bills.matched")}</span></div>
        <div class="lines">${qline(3, t("item.parle_g_10"), "₹10", "₹30")}${qline(1, t("item.surf"), t("item.pack_20"), "₹20")}</div>
        <p class="s muted" style="margin:0">${t("bills.heard_as")}</p>
        <div class="grow"></div>
        <div class="row">${btn("outlined", t("common.listen"), "volume_up")}${btn("text", t("bills.edit"), "edit")}</div>`,
    })],
    ["Cash sale: confirm", () => phone({
      title: t("counter.title"), nav: "counter",
      body: `${modeSwitch(0)}
        <div class="lines">${qline(1, t("item.tata_salt"), "", "₹28")}</div>
        <div class="card"><div class="head">${ic("payments")}<span class="h-md">${t("bills.cash_title")}</span></div><p class="p">${t("bills.cash_body")}</p>
          <div class="btns">${btn("filled lg", t("bills.cash_yes", { amt: rs(28) }), "", "full")}${btn("outlined", t("bills.cash_change"), "edit", "full")}</div>
          <span class="s muted">${t("bills.cash_note")}</span></div>`,
    })],
    ["No bills yet", () => phone({
      title: t("bills.title"), nav: "bills",
      body: `${segbtn([["", t("bills.day")], ["", t("bills.yesterday")], ["", t("bills.week")]], 0)}
        <div class="state" style="padding:32px 20px">${ic("receipt_long")}<h2 class="h-md">${t("bills.empty_title")}</h2><p class="p">${t("bills.empty_body")}</p></div>`,
    })],
  ],
  notes: {
    Enter: ["A new bill slides in at the top of today's list (default spatial)."],
    Select: ["List row to detail: shared-element transition on the amount and the items.", "Day / Yesterday / Week: segmented button with shape morph."],
    Success: ["Cash confirm: button morphs to 'Saved, cash' with a check, CONFIRM haptic, then the counter clears."],
    States: ["Status is always icon + words: Saved, Needs answer, Waiting to send, Cash, Couldn't send.", "'Needs answer' opens the one-tap question again.", "In the synthetic eval 10 of 74 owner-confirmed cash bills were still wrong, so cash bills stay editable (PRD journey d)."],
  },
};

B["requests"] = {
  title: "06 Requests inbox",
  lede: "The agent asks; the owner decides. Each request leads with the item, then the money, then one question. The yes button repeats the verb. A receiving shop sees only its own sales.",
  frames: [
    ["Inbox: return, clearance, refusal", reqInbox],
    ["Detail: what you get and why", () => phone({
      back: true, title: t("req.detail_title"), actions: iconbtn("volume_up", "tonal"),
      body: `<p class="p">${t("req.give_body")}</p>
        <div class="seg">
          ${li({ lead: "receipt_long", name: t("req.you_get"), sub: t("req.you_get_body") })}
          ${li({ lead: "local_shipping", name: t("req.when"), sub: t("req.when_body") })}
          ${li({ lead: "insights", name: t("req.why"), sub: t("req.why_body") })}
        </div>
        <div class="fact s">${ic("lock")}<span>${t("req.privacy")}</span></div>
        <div class="field"><label>${t("req.ask")}</label><span class="v muted" style="font-size:16px">${t("req.ask_hint")}</span></div>
        <div class="grow"></div>
        <div class="row">${btn("filled", t("req.give_yes"))}${btn("outlined", t("req.give_some"))}${btn("text", t("req.not_now"))}</div>`,
    })],
    ["Only some: how many", () => phone({
      back: true, title: t("req.detail_title"),
      body: `<p class="p">${t("req.give_body")}</p>`,
      overlay: `<div class="overlay"><div class="sheet"><span class="handle"></span>
        <h2 class="h-md">${t("req.some_title")}</h2>
        <div class="stepper"><span class="sbtn">${ic("remove")}</span><span class="v">5</span><span class="sbtn">${ic("add")}</span></div>
        <span class="muted" style="text-align:center">${t("req.some_of")}</span>
        <div class="between"><span>${t("req.some_credit")}</span><span class="money-lg">${rs(1200)}</span></div>
        <div class="btns">${btn("filled lg", t("req.some_yes", { n: 5 }), "", "full")}${btn("text", t("common.back"), "", "full")}</div>
      </div><div class="gesture" style="background:var(--sb-surface-container-low)"></div></div>`,
    })],
    ["Approved", () => phone({
      title: t("req.title"), sub: t("req.sub"), nav: "requests", badge: 1,
      body: `<div class="card ok"><div class="head">${ic("check_circle", "filled")}${t("req.done_btn")}</div><p class="p">${t("req.done")}</p></div>${clearCard()}`,
    })],
    ["Receiving shop (Bansal Kirana): add to order", () => phone({
      title: t("req.title"), sub: t("req.sub"), nav: "requests", badge: 1,
      body: `<div class="card">
          <div class="meta"><span class="row nowrap">${ic("add_shopping_cart")}${t("req.take_kind")}</span>${tag("warn", "schedule", "17 जनवरी")}</div>
          <p class="p">${t("req.take_body")}</p>
          <div class="amount">${rs(1680)} <small>${t("req.take_total")}</small></div>
          <span class="s muted">${t("req.budget_left")}</span>
          <div class="row">${btn("tonal", t("req.take_yes"))}${btn("outlined", t("req.take_fewer"))}${btn("text", t("req.not_now"))}</div>
        </div>
        <div class="fact s">${ic("lock")}<span>${t("req.privacy")}</span></div>`,
    })],
  ],
  notes: {
    Enter: ["A new request slides in at the top while the app is open (WebSocket, default spatial); the nav badge counts up by one.", "Listen reads the request in the owner's language (Bulbul, prompt 16)."],
    Select: ["Card to detail: shared-element transition.", "Only some: the sheet rises; the stepper number changes without bounce, the credit note updates with it."],
    Success: ["Yes: the button morphs to 'Done' with a check (fast spatial), CONFIRM haptic, then the card collapses to a one-line success note and leaves.", "Not now: the card leaves; the agent remembers and does not ask again this cycle."],
    States: ["Return, Clearance and Add to order each name their verb on the yes button.", "A refused move is information only, with the drafted brand claim; no buttons to press.", "Privacy: the receiving shop sees its own weekly rate only, never the giving shop's name or sales.", "On list cards the yes is always tonal, so it looks the same on every card; the filled yes is used only on the detail page, where it is the one main action."],
  },
};

B["stock"] = {
  title: "07 Stock and expiry",
  lede: "What is on the shelf, how long it lasts at today's selling speed, and what expires first. A JanAI Café helper uses the same screens for the weekly count.",
  frames: [
    ["Stock list", () => phone({
      title: t("stock.title"), nav: "stock", actions: iconbtn("search"),
      body: `${segbtn([["", t("stock.all")], ["", t("stock.expiring")], ["", t("stock.low")]], 0)}
        <div class="seg">
          ${li({ name: t("item.bread"), sub: t("stock.on_shelf", { n: 12 }) + " · " + t("stock.claim"), end: tag("danger", "error", t("stock.days_left", { n: 2 })) })}
          ${li({ name: t("item.horlicks"), sub: t("stock.on_shelf", { n: 9 }) + " · " + t("stock.exp_on", { d: "17 जनवरी" }), end: tag("warn", "trending_down", t("stock.not_selling")) })}
          ${li({ name: t("item.goodday_20"), sub: t("stock.on_shelf", { n: 20 }) + " · " + t("stock.cover", { n: 69 }), end: tag("warn", "schedule", t("stock.days_left", { n: 25 })) })}
          ${li({ name: t("item.maggi"), sub: t("stock.on_shelf", { n: 8 }), end: tag("warn", "inventory", t("stock.cover", { n: 3 })) })}
          ${li({ name: t("item.parle_g_10"), sub: t("stock.on_shelf", { n: 14 }), end: `<span class="s muted">${t("stock.cover", { n: 5 })}</span>` })}
          ${li({ name: t("item.lays"), sub: t("stock.on_shelf", { n: 15 }), end: `<span class="s muted">${t("stock.cover", { n: 7 })}</span>` })}
          ${li({ name: t("item.dairymilk"), sub: t("stock.on_shelf", { n: 18 }), end: `<span class="s muted">${t("stock.cover", { n: 12 })}</span>` })}
        </div>`,
    })],
    ["Item and batch detail", () => phone({
      back: true, title: t("stock.batch_title"),
      body: `<div class="sum" style="display:grid;grid-template-columns:1fr 1fr;gap:8px">
          <div class="kpi"><span class="l">${t("stock.on_shelf_l")}</span><span class="v">9</span></div>
          <div class="kpi"><span class="l">${t("stock.sold30")}</span><span class="v">0</span></div>
          <div class="kpi"><span class="l">${t("stock.expires_l")}</span><span class="v" style="font-size:22px">17 जनवरी</span></div>
          <div class="kpi"><span class="l">${t("stock.mrp")}</span><span class="v">₹250</span></div></div>
        <div class="seg">${li({ lead: "inventory_2", name: t("stock.batch", { d: "17 जनवरी" }), sub: t("stock.on_shelf", { n: 9 }), end: `<span class="amt">9</span>` })}</div>
        <div class="card warn"><div class="head">${ic("local_shipping")}<span>${t("stock.pending_req")}</span></div><div>${btn("filled", t("stock.see_req"))}</div></div>`,
    })],
    ["Helper stock check", () => phone({
      back: true, title: t("stock.check_title"),
      banner: `<div class="banner" style="background:var(--sb-info-container);color:var(--sb-on-info-container)">${ic("support_agent")}<span>${t("stock.helper_mode")}</span></div>`,
      body: `<div class="field"><label>${t("stock.pick_batch")}</label><span class="v">${t("item.parle_g_10")} · ${t("stock.batch", { d: "27 मार्च" })}</span></div>
        <span class="sect">${t("stock.counted")}</span>
        <div class="stepper"><span class="sbtn">${ic("remove")}</span><span class="v">12</span><span class="sbtn">${ic("add")}</span></div>
        <span class="muted" style="text-align:center">${t("stock.app_says")}</span>
        <div class="card warn"><div class="head">${ic("flag")}<span>${t("stock.diff")}</span></div></div>
        <div class="grow"></div>${btn("filled lg", t("stock.save_count"), "", "full")}`,
    })],
  ],
  notes: {
    Enter: ["List sorted by what needs action first: expiring, not selling, running low. No entrance animation."],
    Select: ["Filters are a segmented button (shape morph). Row to detail: shared element on the item name."],
    Success: ["Saved count: the difference flag turns into 'Saved' (default effects) and the row updates in the list."],
    States: ["Expiry is words plus icon plus colour: '2 days left', 'Not selling', 'Lasts ~3 days'.", "Days of cover = units on shelf ÷ this shop's selling rate (seed rates).", "Loading and empty states: see the States board."],
  },
};

B["khata"] = {
  title: "08 Khata",
  lede: "Udhar the way the owner already keeps it: who owes what, since when. Only this shop sees it.",
  frames: [
    ["Customers and dues", () => phone({
      back: true, title: t("khata.title"), actions: iconbtn("search"),
      body: `<div class="card low"><span class="muted">${t("khata.total_due")}</span><span class="money-xl">${rs(3460)}</span></div>
        <div class="seg">
          ${li({ name: "राजेश कुमार", sub: t("khata.since", { d: "3 नवंबर" }), end: `<span class="amt">${rs(1250)}</span>` })}
          ${li({ name: "सुनीता देवी", sub: t("khata.since", { d: "9 नवंबर" }), end: `<span class="amt">${rs(1190)}</span>` })}
          ${li({ name: "गुरप्रीत कौर", sub: t("khata.since", { d: "12 नवंबर" }), end: `<span class="amt">${rs(640)}</span>` })}
          ${li({ name: "हरजीत सिंह", sub: t("khata.since", { d: "21 नवंबर" }), end: `<span class="amt">${rs(380)}</span>` })}
        </div>`,
      overlay: `<span class="fabx">${ic("add")}${t("khata.add")}</span>`,
    })],
    ["Customer ledger", () => phone({
      back: true, title: "राजेश कुमार", actions: iconbtn("call"),
      body: `<div class="between"><span class="muted">${t("khata.due_now")}</span><span class="money-lg">${rs(1250)}</span></div>
        <div class="seg">
          ${li({ name: "3 नवंबर", sub: "पिछला बाकी", end: `<span class="amt">${rs(428)}</span>` })}
          ${li({ name: "14 नवंबर", sub: t("item.atta") + ", फ़ॉर्च्यून तेल 1 लीटर", end: `<span class="amt">${rs(440)}</span>` })}
          ${li({ name: "20 नवंबर", sub: "टाटा टी 250 ग्राम, चीनी 1 किलो × 2", end: `<span class="amt">${rs(250)}</span>` })}
          ${li({ name: "22 नवंबर", sub: t("khata.paid"), end: `<span class="amt" style="color:var(--sb-success)">−${rs(300)}</span>` })}
          ${li({ name: "26 नवंबर", sub: "टूर दाल 1 किलो × 2, अमूल बटर", end: `<span class="amt">${rs(432)}</span>` })}
        </div>
        <div class="grow"></div>
        <div class="btns">${btn("filled lg", t("khata.got_paid"), "", "full")}${btn("outlined", t("khata.remind"), "chat", "full")}</div>
        <div class="row" style="justify-content:center">${sim()}<span class="s muted">${t("khata.whatsapp_sim")}</span></div>`,
    })],
    ["No udhar yet", () => phone({
      back: true, title: t("khata.title"),
      body: `<div class="state" style="padding:32px 20px">${ic("menu_book")}<h2 class="h-md">${t("khata.empty_title")}</h2><p class="p">${t("khata.empty_body")}</p>${btn("filled", t("khata.add"), "add")}</div>`,
    })],
  ],
  notes: {
    Enter: ["Opened from Home (Khata row). List sorted by amount due."],
    Select: ["Row to ledger: shared element on the name and amount."],
    Success: ["Got paid: the due amount cross-fades to the new value (no bounce), CONFIRM haptic."],
    States: ["Reminder goes through the simulated WhatsApp sender (prompt 16), tagged Simulated.", "Customer names are synthetic. Khata never leaves this shop's account."],
  },
};

B["reorder"] = {
  title: "09 Reorder within the weekly budget",
  lede: "On Bansal Kirana's phone: the agent suggests Thursday's order sized to selling speed and capped by the budget. The owner edits lines and sends; nothing is billed until the distributor confirms with them.",
  frames: [
    ["Suggested order", () => reorderFrame(false)],
    ["Edited past the budget", () => reorderFrame(true)],
    ["Sent", () => phone({
      back: true, title: t("reorder.title"),
      body: `<div class="card ok"><div class="head">${ic("check_circle", "filled")}<span class="h-md">${t("reorder.sent_title")}</span></div><p class="p">${t("reorder.sent_body")}</p></div>
        <div class="between"><span>${t("reorder.order_total")}</span><span class="money-lg">${rs(1524)}</span></div>
        <span class="muted">${t("reorder.left_after")}</span>`,
    })],
  ],
  notes: {
    Enter: ["Lines appear in order of urgency (least days of cover first)."],
    Select: ["Steppers change the line amount and the total together; the budget bar grows smoothly (default spatial) and turns to the error colour with words when over."],
    Success: ["Send: button morphs to 'Sent', CONFIRM haptic, then the confirmation page."],
    States: ["Over budget is allowed: the owner decides. The screen says by how much and offers 'Send anyway' instead of a filled button.", "Couldn't send: 'Couldn't send the order. It's saved on this phone.' with retry (outbox).", "Budget ₹8,000 and ₹6,240 spent are Bansal's seed values (PRD journey j)."],
  },
};
function reorderFrame(over) {
  const L = [
    ["bread", 12, 34, 1], ["maggi", 24, 12, 2], ["parle_g_10", 48, 8, 1], ["surf_20", 12, 17, 3], ["tata_salt", 10, 24, 2],
  ];
  if (over) L[0][1] = 20;
  const total = L.reduce((s, l) => s + l[1] * l[2], 0);
  const spentPct = Math.min(100, ((6240 + total) / 8000) * 100);
  return phone({
    back: true, title: t("reorder.title"), sub: t("common.shop_bansal"),
    body: `<div class="card low"><div class="between"><span class="h-sm">${t("reorder.budget")}</span></div>
        <div class="track ${over ? "over" : ""}"><div style="width:${spentPct}%"></div></div>${over ? `<span class="s" style="color:var(--sb-error);font-weight:700">${t("reorder.over_line")}</span>` : `<span class="s muted">${t("reorder.spent")}</span>`}</div>
      <div class="seg">${L.map(([k, q, c, d]) => li({ name: t("item." + k), sub: t("reorder.cost_each", { price: rs(c) }) + " · " + t("reorder.why_line", { n: d }), end: `<span class="mini-step"><span class="sbtn">${ic("remove")}</span><b>${q}</b><span class="sbtn">${ic("add")}</span></span><span class="amt">${rs(q * c)}</span>`, cls: over && k === "bread" ? "sel" : "" })).join("")}</div>
      <div class="between"><span class="h-sm">${t("reorder.order_total")}</span><span class="money-lg">${rs(total)}</span></div>
      ${over ? `<span class="s" style="color:var(--sb-error)">${ic("error")} ${t("reorder.over")}</span>` : `<span class="muted">${t("reorder.left_after")}</span>`}
      ${over ? btn("outlined lg", t("reorder.send_anyway"), "", "full") : btn("filled lg", t("reorder.send"), "send", "full")}`,
  });
}

B["report"] = {
  title: "10 Weekly report",
  lede: "Saturday morning: the week in one page, in words and rupees. No percentages. Demo numbers are labelled synthetic.",
  frames: [
    ["This week", () => {
      const days = [4210, 5340, 3980, 4120, 4460, 4520, 4820];
      const names = ["शनि", "रवि", "सोम", "मंगल", "बुध", "गुरु", "शुक्र"];
      const max = Math.max(...days);
      return phone({
        back: true, title: t("report.title"), sub: t("report.range"), actions: iconbtn("volume_up", "tonal"),
        body: `<div>${tag("sim", "science", t("report.synthetic"))}</div>
          <div class="sum" style="display:grid;grid-template-columns:1fr 1fr;gap:8px">
            <div class="kpi"><span class="l">${t("report.sales")}</span><span class="v">${rs(31450)}</span></div>
            <div class="kpi"><span class="l">${t("report.bills")}</span><span class="v">241</span></div>
            <div class="kpi"><span class="l">${t("report.upi")}</span><span class="v">${rs(25870)}</span></div>
            <div class="kpi"><span class="l">${t("report.cash")}</span><span class="v">${rs(5580)}</span></div></div>
          <div class="chart">${days.map((d, i) => `<div class="b ${i === 6 ? "today" : ""}">${i === 6 ? `<span>${rs(d)}</span>` : ""}<i style="height:${Math.round((d / max) * 100)}px"></i></div>`).join("")}</div>
          <div class="days">${names.map((n) => `<span>${n}</span>`).join("")}</div>
          <span class="sect">${t("report.moved")}</span>
          <div class="seg">${li({ lead: "local_shipping", name: t("report.moved_1") })}${li({ lead: "description", name: t("report.moved_2") })}</div>
          <p class="s muted" style="margin:0">${t("report.asked")}</p>`,
      });
    }],
    ["First week, no report yet", () => phone({
      back: true, title: t("report.title"),
      body: `<div class="state" style="padding:32px 20px">${ic("bar_chart")}<h2 class="h-md">${t("report.empty_title")}</h2><p class="p">${t("report.empty_body")}</p></div>`,
    })],
  ],
  notes: {
    Enter: ["Bars grow from the baseline once on open (default spatial, 30 ms stagger); numbers do not count up.", "Listen reads the summary aloud."],
    Select: ["Tap a bar: that day's total and bill count appear above it."],
    Success: ["None: a read-only page."],
    States: ["Past days use the outline colour; today uses primary and is labelled with its amount, so colour is not the only carrier.", "Only today's bar carries its value (₹, full figure); tapping another bar shows its value. Day names need native review.", "Every figure is synthetic demo data from the seed and says so."],
  },
};

B["settings"] = {
  title: "11 Settings",
  lede: "Language, how bills are made, each permission with a plain way to withdraw it, helper mode, and the demo tools (hidden in a real shop).",
  frames: [
    ["Settings", () => phone({
      back: true, title: t("settings.title"),
      body: `<div class="seg">
          ${li({ lead: "translate", name: t("settings.language"), sub: t("settings.lang_value"), end: ic("chevron_right") })}
          ${li({ lead: "hearing", name: t("settings.mode"), sub: t("settings.mode_value"), end: ic("chevron_right") })}</div>
        <span class="sect">${t("settings.perms")}</span>
        <div class="seg">
          ${li({ lead: "mic", name: t("settings.mic"), sub: t("settings.on"), end: btn("text", t("settings.turn_off")) })}
          ${li({ lead: "notifications", name: t("settings.notif"), sub: t("settings.on"), end: btn("text", t("settings.turn_off")) })}
          ${li({ lead: "shield", name: t("settings.data"), end: ic("chevron_right") })}</div>
        <div class="seg">${li({ lead: "support_agent", name: t("settings.helper"), sub: t("settings.helper_sub"), end: `<span class="switch"></span>` })}</div>
        <div class="seg">${li({ lead: "science", name: t("settings.demo"), end: sim() })}</div>`,
    })],
    ["Withdraw microphone", () => phone({
      back: true, title: t("settings.title"),
      body: `<div class="seg">${li({ lead: "mic", name: t("settings.mic"), sub: t("settings.on") })}</div>`,
      overlay: `<div class="overlay center"><div class="dialog">${ic("mic_off")}<h2 class="h-md">${t("settings.off_title")}</h2><p class="p">${t("settings.off_body")}</p>
        <div class="row" style="justify-content:flex-end">${btn("text", t("settings.off_no"))}${btn("filled", t("settings.off_yes"))}</div></div></div>`,
    })],
    ["Demo tools (Simulated)", () => phone({
      back: true, title: t("settings.demo_title"), actions: `<span style="margin-left:auto;padding-right:8px">${sim()}</span>`,
      body: `<span class="sect">${t("settings.demo_pay")}</span><span class="s muted">${t("settings.demo_pay_sub")}</span>
        <div class="row">${[50, 30, 38, 10].map((a) => btn("outlined", rs(a), "qr_code_2")).join("")}</div>
        <span class="sect">${t("settings.demo_shop")}</span>
        <div class="col">
          <div class="lang on"><span class="radio on"></span><span><b style="font-size:18px">${t("common.shop")}</b></span><span></span></div>
          <div class="lang"><span class="radio"></span><span><b style="font-size:18px">${t("common.shop_bansal")}</b></span><span></span></div>
        </div>
        <div class="card info"><div class="head">${ic("info")}${t("settings.demo_note")}</div></div>`,
    })],
  ],
  notes: {
    Enter: ["Plain list, no motion beyond the page transition."],
    Select: ["Helper switch: thumb grows and slides (fast spatial). Turning helper mode on asks for the helper ID."],
    Success: ["Turning the mic off stops the foreground service at once; the counter shows Manual."],
    States: ["Withdrawing a permission always says what still works.", "Demo tools: the 'Simulated payment' button and the shop picker for the second phone (PRD demo drawer), tagged Simulated."],
  },
};

B["network"] = {
  title: "12 Network lost and back",
  lede: "Online-first, with an outbox: bills and approvals made with no network are saved on the phone and sent when it returns. The owner always sees which ones are waiting.",
  frames: [
    ["Offline: bill saved on this phone", () => phone({
      title: t("counter.title"), nav: "counter", offline: true,
      banner: `<div class="banner warn">${ic("wifi_off")}<span>${t("net.offline")}</span></div>`,
      body: `${modeSwitch(1)}
        <div class="card ok"><div class="head">${ic("check_circle", "filled")}<span class="h-md">${t("bills.cash_yes", { amt: rs(28) }).replace(/^[^,]+,\s*/, "")}</span></div>
          <div>${tag("info", "cloud_upload", t("net.saved_phone"))}</div></div>
        <div class="lines">${qline(1, t("item.tata_salt"), "", "₹28")}</div>`,
    })],
    ["Offline: approval saved", () => phone({
      title: t("req.title"), sub: t("req.sub"), nav: "requests", offline: true, badge: 1,
      banner: `<div class="banner warn">${ic("wifi_off")}<span>${t("net.offline_req")}</span></div>`,
      body: `<div class="card"><div class="meta"><span class="row nowrap">${ic("local_shipping")}${t("req.give_kind")}</span>${tag("info", "cloud_upload", t("net.saved_phone"))}</div>
        <span class="h-sm">${t("item.horlicks")} · 9</span><p class="p" style="margin:0">${t("net.answer_saved")}</p></div>`,
    })],
    ["Back online", () => billsList({ snack: `<div class="snack">${ic("wifi")}<span>${t("net.back")}</span></div>` })],
    ["Couldn't send one", () => billsList({ failed: true, banner: `<div class="banner err">${ic("error")}<span>${t("net.failed")}<span class="act">${t("net.send_again")}</span></span></div>` })],
  ],
  notes: {
    Enter: ["The offline banner pushes content down (default spatial); it never covers the counter.", "Waiting items carry 'Saved on this phone' with an upload icon."],
    Select: ["'Send again' retries in order with the same idempotency key."],
    Success: ["On reconnect the outbox flushes in order; each tag cross-fades from 'Waiting to send' to 'Saved' (default effects), then one snackbar sums it up."],
    States: ["No feature or animation is cut offline (AGENTS §4); only the sending waits.", "Server rejects a bill: 'Couldn't send' in the error colour, with words and a retry."],
  },
};

B["states"] = {
  title: "States: loading, empty, error",
  lede: "The same three patterns on every screen. Loading shows the shape of what comes; empty says what will appear and offers the one next step; errors say what still works.",
  frames: [
    ["Loading (Stock)", () => phone({
      title: t("stock.title"), nav: "stock",
      body: `${segbtn([["", t("stock.all")], ["", t("stock.expiring")], ["", t("stock.low")]], 0)}
        <div class="loadrow"><span class="loadshape"></span><span>${t("stock.loading")}</span></div>
        ${[1, 2, 3, 4, 5].map(() => `<div class="sk" style="height:64px;border-radius:12px"></div>`).join("")}`,
    })],
    ["Empty (Requests)", () => phone({
      title: t("req.title"), sub: t("req.sub"), nav: "requests", badge: 0,
      body: `<div class="state" style="padding:32px 20px">${ic("inbox")}<h2 class="h-md">${t("req.empty_title")}</h2><p class="p">${t("req.empty_body")}</p></div>
        <span class="sect">${t("req.answered")}</span>
        <div class="seg">${li({ lead: "check_circle", name: t("item.horlicks") + " · 9", sub: t("req.give_yes") })}</div>`,
    })],
    ["Error (Requests)", () => phone({
      title: t("req.title"), sub: t("req.sub"), nav: "requests", badge: 0,
      body: `<div class="state error" style="padding:24px 20px">${ic("cloud_off")}<h2 class="h-md">${t("req.err_title")}</h2><p class="p">${t("req.err_body")}</p>${btn("filled", t("common.retry"), "refresh")}</div>`,
    })],
  ],
  notes: {
    Enter: ["Skeletons hold the layout so nothing jumps when data lands; the loading indicator is the M3 Expressive shape morph."],
    Select: ["Retry: the button shows the loading indicator in place of its icon."],
    Success: ["Content cross-fades over the skeleton (default effects)."],
    States: ["Empty and error copy for every screen is in strings.js (keys ending empty_* and err*) and DESIGN.md.", "Error text never animates or shakes."],
  },
};

// Language variants of three key screens.
B["lang-en"] = {
  title: "Languages: English",
  lede: "Home, the one-tap question and Requests in English. Same layout, same tokens; the Hindi versions are on boards 02, 03 and 06.",
  lang: "en",
  frames: [["Home", homeMain], ["One-tap question", counterQuestion], ["Requests", reqInbox]],
  notes: { States: ["Latin text uses the shop type scale (body 16). Hindi and Punjabi never go below 14 and use 1.5 line height.", "Digits are Latin in all three languages."] },
};
B["lang-pa"] = {
  title: "Languages: Punjabi",
  lede: "The same three screens in Punjabi (Gurmukhi). Punjabi needs native review before it ships.",
  lang: "pa",
  frames: [["Home", homeMain], ["One-tap question", counterQuestion], ["Requests", reqInbox]],
  notes: { States: ["Noto Sans Gurmukhi at the Indic sizes. Code-mixed product names keep the same weight as the Gurmukhi around them.", "Needs native review."] },
};

window.BOARDS = B;

function render() {
  const q = new URLSearchParams(location.search);
  document.documentElement.className = q.get("mode") === "dark" ? "dark" : "light";
  const id = q.get("board") || "home";
  const b = B[id];
  const base = q.get("lang") || b.lang || "hi";
  const frames = b.frames.map(([cap, fn]) => { LANG = base; return `<figure><figcaption>${cap}</figcaption>${fn()}</figure>`; }).join("");
  const notes = Object.entries(b.notes).map(([h, items]) => `<section><h3>${h === "Enter" ? "Motion on enter" : h === "Select" ? "Motion on select" : h === "Success" ? "Motion on success" : "States and rules"}</h3><ul>${items.map((x) => `<li>${x}</li>`).join("")}</ul></section>`).join("");
  document.body.innerHTML = `<div class="board"><header><h1>${b.title}</h1><p class="lede">${b.lede}</p></header><div class="frames">${frames}</div><aside class="notes">${notes}<p>Synthetic demo data from backend/app/seed. Hindi and Punjabi need native review.</p></aside></div>`;
  document.title = b.title;
  if (MISSING.size) console.warn("missing strings", [...MISSING].join(", "));
  document.body.dataset.missing = [...MISSING].join(" ");
}
if (document.readyState === "loading") addEventListener("DOMContentLoaded", render); else render();
