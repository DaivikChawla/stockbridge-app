// Delivery app mock-up boards. Design artefact, not app code.
// delivery.html?board=<id>&mode=light|dark[&lang=en|hi|pa] renders one board: the screen's states side by side
// plus motion and state notes. Copy comes from strings.js; the route is the seed's synthetic demo route
// (backend/app/seed/demo_data.py, PRD journeys e, f, g). The driver sees items, counts, places and times only.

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
const ic = (n, cls = "") => `<span class="icon ${cls}" aria-hidden="true">${n}</span>`;
const tag = (kind, icon, text) => `<span class="tag ${kind}">${icon ? ic(icon) : ""}${text}</span>`;
const iconbtn = (i, cls = "") => `<span class="iconbtn ${cls}">${ic(i)}</span>`;
const btn = (kind, text, icon, extra = "") => `<button class="btn ${kind} ${extra}">${icon ? ic(icon) : ""}${text}</button>`;

// ---------- the route (synthetic, seed km grid; depot at 0,0) ----------
// Before the re-plan: Sharma picks up 5 Horlicks (3 Bansal + 2 School Road). After: 9 (3 + 6).
const STOPS = [
  { id: "sharma", kind: "pickup", at: [1.0, 1.2], min: 7, km: 2.2, items: (v) => [["horlicks", v === "after" ? 9 : 5, "B2307", v === "after" ? 5 : null], ["goodday", v === "removed" ? 8 : 13, "G0418", v === "removed" ? 13 : null]], papers: [["credit_note", "CN-0412"], ["clearance_bill", "CB-0087"]] },
  { id: "verma", kind: "pickup", at: [0.6, 3.0], min: 7, km: 2.2, items: () => [["dettol", 19, "D554"]], papers: [["credit_note", "CN-0413"]] },
  { id: "sethi", kind: "drop", at: [1.4, 3.6], min: 5, km: 1.4, items: () => [["dettol", 19, "D554"]], papers: [["invoice", "INV-2291"]] },
  { id: "school", kind: "drop", at: [2.6, 2.0], min: 9, km: 2.8, items: (v) => [["horlicks", v === "after" ? 6 : 2, "B2307", v === "after" ? 2 : null]], papers: [["invoice", "INV-2292"]] },
  { id: "bansal", kind: "drop", at: [2.1, 0.8], min: 6, km: 1.7, items: () => [["horlicks", 3, "B2307"], ["goodday", 8, "G0418"]], papers: [["invoice", "INV-2293"]] },
  { id: "arora", kind: "drop", at: [4.0, 1.5], min: 8, km: 2.6, items: () => [["goodday", 5, "G0418"]], papers: [["invoice", "INV-2294"]] },
];
const itemsText = (s, v) => s.items(v).map(([k, n, , was]) => `${was != null ? `<span class="was">${was}</span> ` : ""}${n} ${t("item." + k)}`).join(", ");
const kindLabel = (s) => `<span class="kind">${ic(s.kind === "pickup" ? "north" : "south")}${t("common." + s.kind)}</span>`;

// ---------- chrome ----------
function statusBar(offline, time = "9:20") {
  return `<div class="status"><span>${time}</span><span class="icons">${ic("location_on")}${ic("signal_cellular_alt")}${ic(offline ? "wifi_off" : "wifi")}${ic("battery_5_bar")}</span></div>`;
}
function appbar({ title, sub, back, actions = "" }) {
  return `<div class="appbar">${back ? `<span class="iconbtn back">${ic("arrow_back")}</span>` : ""}<span class="title">${title}${sub ? `<span class="sub">${sub}</span>` : ""}</span>${actions}</div>`;
}
function phone({ title = "", sub, back, actions, banner = "", body, bodyClass = "", overlay = "", offline = false, noAppbar = false, time }) {
  return `<div class="phone nonav" lang="${LANG}">
    ${statusBar(offline, time)}${banner}
    ${noAppbar ? "" : appbar({ title, sub, back, actions })}
    <div class="body ${bodyClass}">${body}</div>
    <div class="gesture"></div>
    ${overlay}
  </div>`;
}
const more = () => iconbtn("more_vert");
const offlineBanner = () => `<div class="banner warn">${ic("cloud_off")}<span>${t("net.offline")}</span></div>`;

// ---------- drawn route ----------
// done: stop indexes finished; cur: current index; changed / removed: indexes; van: [x,y] km.
function rmap({ h = 250, done = [], cur = 0, changed = [], removed = [], van = null, tools = true } = {}) {
  const W = 380, sx = (x) => 26 + x * 70, sy = (y) => h - 26 - y * ((h - 52) / 3.6);
  const pts = [[0, 0], ...STOPS.map((s) => s.at), [0, 0]];
  const leg = (a, b) => `M${sx(a[0])},${sy(a[1])} V${sy(b[1])} H${sx(b[0])}`;
  // Streets: through every stop, plus two minor ones and a park (illustration only).
  const xs = [0, ...STOPS.map((s) => s.at[0])], ys = [0, ...STOPS.map((s) => s.at[1])];
  let svg = `<rect class="park" x="${sx(2.75)}" y="${sy(3.5)}" width="${sx(3.9) - sx(2.75)}" height="${sy(2.6) - sy(3.5)}" rx="10"/>`;
  svg += ys.map((y) => `<path class="street" d="M0,${sy(y)} H${W}"/>`).join("") + xs.map((x) => `<path class="street" d="M${sx(x)},0 V${h}"/>`).join("");
  svg += `<path class="street minor" d="M${sx(0.2)},${sy(2.2)} L${sx(3.3)},${sy(0.1)}"/><path class="street minor" d="M${sx(1.8)},0 L${sx(4.4)},${sy(0.6)}"/>`;
  for (let i = 0; i < pts.length - 1; i++) {
    const si = i - 1; // leg i ends at stop i (index i in STOPS = i)
    if (removed.includes(i) || removed.includes(i - 1)) continue;
    const isDone = done.includes(i) || (i === 0 && done.length);
    svg += `<path class="path ${isDone ? "done" : ""}" d="${leg(pts[i], pts[i + 1])}"/>`;
    void si;
  }
  if (removed.length) { // re-join around a removed stop
    const r = removed[0];
    svg += `<path class="path" d="${leg(pts[r], pts[r + 2])}"/>`;
  }
  svg += `<g class="depot"><rect x="${sx(0) - 9}" y="${sy(0) - 9}" width="18" height="18" rx="4"/></g>`;
  STOPS.forEach((s, i) => {
    if (removed.includes(i)) return;
    const cls = done.includes(i) ? "done" : i === cur ? "cur" : changed.includes(i) ? "changed" : "";
    const r = i === cur ? 19 : 16;
    if (i === cur && changed.includes(i)) svg += `<circle class="ring" cx="${sx(s.at[0])}" cy="${sy(s.at[1])}" r="${r + 5}"/>`;
    svg += `<g class="pin ${cls}"><circle cx="${sx(s.at[0])}" cy="${sy(s.at[1])}" r="${r}"/><text x="${sx(s.at[0])}" y="${sy(s.at[1]) + 1}">${done.includes(i) ? "✓" : i + 1}</text></g>`;
  });
  if (van) svg += `<g class="van"><circle cx="${sx(van[0])}" cy="${sy(van[1])}" r="9"/></g>`;
  return `<div class="rmap" style="height:${h}px" role="img" aria-label="${t("route.map_label")}"><svg viewBox="0 0 ${W} ${h}" preserveAspectRatio="none">${svg}</svg>
    ${tools ? `<div class="maptools">${iconbtn("my_location")}${iconbtn("unfold_less")}</div>` : ""}<span class="attrib">MapLibre · OpenStreetMap</span></div>`;
}

// ---------- stop rows ----------
function stopRow(i, { v = "before", state = "", tagHtml = "", expanded = false } = {}) {
  const s = STOPS[i];
  if (expanded) {
    return `<div class="stop cur"><span class="seq">${i + 1}</span><span class="nm">${t("shop." + s.id)}</span>
      <span class="what">${kindLabel(s)} · ${itemsText(s, v)}</span>
      ${s.items(v).some((x) => x[3] != null) ? `<span class="meta2">${tag("plain", "sync", t("replan.changed_tag"))}</span>` : ""}
      <span class="meta2">${ic("schedule")}${t("route.eta", { min: s.min, km: s.km })} · ${t("shop." + s.id + "_addr")}</span>
      <div class="acts">${btn("filled lg", t("route.arrived"), "where_to_vote")}${btn("outlined lg", t("route.navigate"), "directions")}</div></div>`;
  }
  const seq = state === "done" ? ic("check") : state === "retry" ? ic("replay") : i + 1;
  return `<div class="stop ${state}"><span class="seq">${seq}</span><span class="nm">${t("shop." + s.id)}</span>
    <span class="end">${tagHtml}</span><span class="what">${kindLabel(s)} · ${itemsText(s, v)}</span></div>`;
}
const stopList = (rows) => `<div class="stops">${rows.join("")}</div>`;

function routeScreen({ v = "before", done = [], cur = 0, banner = "", mapH = 230, changed = [], tags = {}, removed = [], offline = false, overlay = "", time, extraTop = "", hideMap = false, retry = [], collapse = false } = {}) {
  let rows = STOPS.map((s, i) => {
    if (done.includes(i)) return stopRow(i, { v, state: "done", tagHtml: tags[i] || "" });
    if (retry.includes(i)) return stopRow(i, { v, state: "retry", tagHtml: tags[i] || tag("warn", "replay", t("route.retry_later")) });
    if (removed.includes(i)) return stopRow(i, { v, state: "removed", tagHtml: tag("plain", "remove_circle", t("replan.removed_tag")) });
    if (i === cur) return stopRow(i, { v, expanded: true });
    if (changed.includes(i)) return stopRow(i, { v, state: "changed", tagHtml: tag("plain", "sync", t("replan.changed_tag")) });
    return stopRow(i, { v, tagHtml: tags[i] || "" });
  });
  if (collapse && done.length) {
    rows = [`<div class="stop done"><span class="seq">${ic("check")}</span><span class="nm">${t("route.done_collapsed", { n: done.length })}</span><span class="end">${ic("expand_more")}</span><span class="what">${done.map((i) => t("shop." + STOPS[i].id)).join(", ")}</span></div>`, ...rows.filter((_, i) => !done.includes(i))];
  }
  return phone({
    title: t("route.title"), sub: t("route.progress", { done: done.length, of: 6 - removed.length }), actions: more(), offline, time,
    banner: offline ? offlineBanner() : "",
    body: `${extraTop}${banner}${hideMap ? "" : rmap({ h: mapH, done, cur, changed, removed, van: STOPS[cur] ? [STOPS[cur].at[0] - 0.5, STOPS[cur].at[1] - 0.4] : null })}${stopList(rows)}`,
    overlay,
  });
}

// ---------- stop detail pieces ----------
const iline = ([k, n, b, was], cls = "") => `<div class="iline ${was != null ? "changed" : ""} ${cls}"><span class="n">${t("item." + k)}</span><span class="q">${was != null ? `<span class="was s">${was}</span> ` : ""}${n}</span><span class="b">${t("item.batch", { b })}</span></div>`;
const papers = (s, given = []) => `<h2 class="sect">${t("doc.hand_over")}</h2><div class="papers">${s.papers.map(([k, no], i) =>
  `<div class="paper-row"><span class="lead">${ic("description")}</span><span class="nm">${t("doc." + k, { no })}</span><span class="end"><span class="check ${given.includes(i) ? "on" : ""}">${given.includes(i) ? ic("check") : ""}</span></span><span class="sub">${t("doc.copy_note")}</span></div>`).join("")}</div>`;
const stopHead = (i) => {
  const s = STOPS[i];
  return { back: true, title: t("shop." + s.id), sub: `${t("common.stop_n", { n: i + 1, of: 6 })} · ${t("common." + s.kind)}`, actions: iconbtn("call") };
};
const countCard = ([k, n, b], { value = n, batch = "ok", planned = true, mini = false, counted = true } = {}) => `<div class="count ${mini ? "mini" : ""}">
  <div class="between"><span class="n">${t("item." + k)}</span>${planned ? `<span class="s muted">${t("stop.planned", { n })}</span>` : ""}</div>
  <div class="stepper big"><span class="sbtn">${ic("remove")}</span><span class="v">${value}</span><span class="sbtn">${ic("add")}</span></div>
  ${batch === "ask" ? `<div class="batchq"><p class="p">${t("stop.batch_q", { b })}</p><div class="btns two">${btn("tonal", t("stop.batch_same"), "check")}${btn("outlined", t("stop.batch_diff"))}</div></div>`
    : batch === "ok" ? `<div class="row s">${tag("ok", "check_circle", t("stop.batch_ok"))}<span class="muted">${t("item.batch", { b })}</span></div>` : ""}
  <span class="counted"><span class="check ${counted ? "on" : ""}">${counted ? ic("check") : ""}</span>${t("stop.counted")}</span>
</div>`;

// ---------- boards ----------
const B = {};

B["today"] = {
  title: "01 Today: route summary",
  lede: "The first screen of the day. How many stops, what to pick up and drop, which papers to hand over, then one big Start. Location is asked once, before the first route, and only for the time on the route.",
  frames: [
    ["First run: location consent", () => phone({
      noAppbar: true, time: "8:50",
      body: `<div style="height:16px"></div><span class="consent-ic">${ic("location_on")}</span>
        <h1 class="h-lg">${t("settings.loc_title")}</h1>
        <p class="p">${t("settings.loc_body")}</p>
        <div class="facts">
          <div class="fact">${ic("schedule")}<span>${t("settings.loc_f1")}</span></div>
          <div class="fact">${ic("storefront")}<span>${t("settings.loc_f2")}</span></div>
          <div class="fact">${ic("toggle_off")}<span>${t("settings.loc_f3")}</span></div>
        </div>
        <div class="grow"></div>
        <p class="s muted" style="margin:0">${t("settings.loc_no_note")}</p>
        <div class="btns">${btn("filled xl", t("settings.loc_yes"), "", "full")}${btn("text", t("settings.loc_no"), "", "full")}</div>`,
    })],
    ["Ready to start", todayMain],
    ["Loading", () => phone({
      title: t("today.title"), sub: t("common.date"), actions: more(), time: "8:55",
      body: `<div class="loadrow"><span class="loadshape"></span><span>${t("today.loading")}</span></div>
        <div class="sk" style="height:56px"></div>
        <div class="sum">${[1, 2, 3, 4].map(() => `<div class="sk" style="height:96px;border-radius:16px"></div>`).join("")}</div>
        ${[1, 2, 3].map(() => `<div class="sk" style="height:68px;border-radius:12px"></div>`).join("")}`,
    })],
    ["No route today", () => phone({
      title: t("today.title"), sub: t("common.date"), actions: more(), time: "8:55",
      body: `<div class="state" style="padding:32px 20px">${ic("event_available")}<h2 class="h-md">${t("today.empty_title")}</h2><p class="p">${t("today.empty_body")}</p><p class="p" style="font-weight:600">${t("today.empty_next")}</p></div>
        <div class="grow"></div>${btn("outlined xl", t("today.call"), "call", "full")}`,
    })],
    ["Couldn't load: saved route", () => phone({
      title: t("today.title"), sub: t("common.date"), actions: more(), offline: true, time: "8:58",
      banner: `<div class="banner err">${ic("cloud_off")}<span><b>${t("today.err_title")}</b><br>${t("today.err_body")}</span><span class="act">${t("common.retry")}</span></div>`,
      body: `${todaySummary()}<div>${tag("plain", "history", t("today.saved_at"))}</div><div class="grow"></div>${btn("filled xl", t("today.start"), "play_arrow", "full")}`,
    })],
  ],
  notes: {
    Enter: ["Summary tiles fade and rise in a short stagger (effects default, then spatial default); numbers never bounce.", "Start is the only filled button. It morphs into the route screen's current-stop card (shared element) when tapped."],
    Select: ["Start: confirm haptic, then the route opens with the map drawing the line from the godown to stop 1 (spatial slow)."],
    Success: ["Stops appear in the order the planner set; the order is the agent's, the driver never sorts."],
    States: ["Location consent only once, with the refusal path working (AGENTS §5).", "Loading: skeletons hold the layout. Empty: when the next route is. Error: the route saved on the phone, with its time; the driver can start offline (PRD g step 1).", "No prices, sales or rates anywhere in this app."],
  },
};
function todaySummary() {
  return `<div class="card low" style="gap:4px"><span class="h-md">${t("today.stops", { n: 6 })}</span><span class="p muted">${t("today.stops_sub", { p: 2, d: 4, km: 18 })}</span></div>
    <div class="sum">
      <div class="t">${ic("north")}<span class="v">37</span><span class="l">${t("today.to_pickup")}</span></div>
      <div class="t">${ic("south")}<span class="v">37</span><span class="l">${t("today.to_drop")}</span></div>
      <div class="t wide">${ic("description")}<span class="col tight"><b style="font-size:17px">${t("today.papers")}</b><span class="l">${t("today.papers_sub", { n: 7 })}</span></span></div>
    </div>`;
}
function todayMain() {
  const order = STOPS.map((s, i) => `<div class="stop"><span class="seq">${i + 1}</span><span class="nm">${t("shop." + s.id)}</span><span class="end"></span><span class="what">${kindLabel(s)} · ${itemsText(s, "before")}</span></div>`);
  return phone({
    title: t("today.title"), sub: `${t("common.date")} · ${t("common.route_name")}`, actions: more(), time: "9:05",
    body: `${todaySummary()}
      <div class="between"><h2 class="sect">${t("today.order")}</h2>${iconbtn("volume_up", "tonal")}</div>
      ${stopList([...order.slice(0, 2), `<div class="stop"><span class="seq">${ic("more_horiz")}</span><span class="nm">${t("route.more_stops", { n: 4 })}</span><span class="end">${ic("chevron_right")}</span></div>`])}
      <div class="grow"></div>
      <p class="s muted" style="margin:0">${t("today.live_note")}</p>
      ${btn("filled xl", t("today.start"), "play_arrow", "full")}`,
  });
}

B["route"] = {
  title: "02 Route: map and stops in order",
  lede: "Map on top (MapLibre in the app; a drawn route here, no map tiles), the stops below in the planner's order. The current stop is expanded with the two things the driver needs: I've arrived, and Directions, which hands off to Google Maps.",
  frames: [
    ["On the way to stop 1", () => routeScreen({ v: "before", done: [], cur: 0, time: "9:12" })],
    ["Mid-route: stop 4 now, done stops folded", () => routeScreen({ v: "after", done: [0, 1, 2], cur: 3, mapH: 210, time: "10:05", collapse: true,
      tags: { 0: tag("ok", "check_circle", t("common.done")), 1: tag("ok", "check_circle", t("common.done")), 2: tag("ok", "check_circle", t("common.done")) } })],
    ["Directions: hand-off to Google Maps", () => routeScreen({ v: "after", done: [0, 1, 2], cur: 3, mapH: 210, time: "10:05",
      tags: { 0: tag("ok", "check_circle", t("common.done")), 1: tag("ok", "check_circle", t("common.done")), 2: tag("ok", "check_circle", t("common.done")) },
      overlay: `<div class="overlay"><div class="sheet"><span class="handle"></span>
        <h2 class="h-md">${t("shop.school")}</h2><p class="p muted">${t("shop.school_addr")} · ${t("route.eta", { min: 9, km: 2.8 })}</p>
        ${btn("filled xl", t("route.navigate"), "directions", "full")}<p class="s muted r" style="margin:-8px 0 0;text-align:center">${t("route.navigate_sub")}</p>
        ${btn("outlined lg", t("route.call_shop"), "call", "full")}
      </div><div class="gesture" style="background:var(--sb-surface-container-low)"></div></div>` })],
  ],
  notes: {
    Enter: ["The van dot eases along the line (spatial slow); stop pins scale in one after another.", "The current stop card is the shared element from Today's Start."],
    Select: ["Tapping a stop row expands it in place (container transform, spatial default); the map pans to the pin.", "Directions opens Google Maps with the shop's location (intent, no SDK); the app comes back to the same stop."],
    Success: ["A finished stop's pin turns to a tick in the success colour and its row drops to the low surface; the next stop expands (spatial default)."],
    States: ["Numbered pins are the stop order, not decoration: the same number as in the list.", "Stops the driver must come back to show 'Retry later' (warning colour, word and icon).", "Map off: the list fills the screen; the order and actions stay the same."],
  },
};

B["stop-pickup"] = {
  title: "03 Stop: pick-up at Sharma General Store",
  lede: "Count what you take, check the batch, send the count. The owner confirms on their own phone (the shop app shows “Driver counted 9 Horlicks. Confirm?”). Only the owner's tap moves stock. Papers to hand over are on the same screen.",
  frames: [
    ["Arrived", () => phone({
      ...stopHead(0), time: "9:20",
      body: `<p class="p">${t("stop.arrive_body")}</p>
        <div class="lines">${STOPS[0].items("after").map((x) => iline(x)).join("")}</div>
        ${papers(STOPS[0])}
        <div class="grow"></div>
        ${btn("outlined lg", t("stop.report"), "report", "full")}
        ${btn("filled xl", t("stop.start_count"), "checklist", "full")}`,
    })],
    ["Count and batch", () => phone({
      ...stopHead(0), time: "9:27",
      body: `<h2 class="h-sm">${t("stop.count_title")}</h2>
        ${countCard(["horlicks", 9, "B2307"], { batch: "ask", counted: false })}
        ${countCard(["goodday", 13, "G0418"], { batch: "ok", mini: true })}
        <div class="grow"></div>
        <p class="s muted" style="margin:0;text-align:center">${t("stop.count_first")}</p>
        ${btn("off xl", t("stop.send_count"), "send", "full")}`,
    })],
    ["Waiting for the owner", () => phone({
      ...stopHead(0), time: "9:31",
      body: `<div class="wait"><span class="handoff">${ic("phone_android")}</span><h2 class="h-md">${t("stop.wait_title")}</h2><p class="p">${t("stop.wait_body")}</p>${tag("plain", "schedule", t("stop.wait_sent"))}</div>
        <div class="lines">${iline(["horlicks", 9, "B2307"])}${iline(["goodday", 13, "G0418"])}</div>
        <div class="grow"></div>
        ${btn("outlined lg", t("stop.change_count"), "edit", "full")}
        ${btn("text", t("stop.use_code"), "pin", "full")}`,
    })],
    ["Owner confirmed", () => phone({
      ...stopHead(0), time: "9:33",
      body: `<div class="card ok"><div class="head">${ic("check_circle", "filled")}${t("stop.confirmed_title")}</div><p class="p">${t("stop.confirmed_body")}</p></div>
        <h2 class="h-sm">${t("stop.hand_check")}</h2>
        ${papers(STOPS[0], [0, 1])}
        <div class="grow"></div>
        ${btn("filled xl", t("stop.next_stop"), "arrow_forward", "full")}`,
    })],
  ],
  notes: {
    Enter: ["Item lines arrive with the stop card (shared element from the route row)."],
    Select: ["Stepper: each tap is a light haptic and the number rolls (effects fast, no bounce: it is a count).", "Batch 'Yes, same' morphs into the 'Batch checked' tag (shape morph, spatial fast)."],
    Success: ["Owner confirm arrives by WebSocket (`stop.confirmed`): the phone icon morphs to the round success shape, confirm haptic, the card cross-fades to the success container.", "Ticking a paper fills its box (spatial fast)."],
    States: ["The changed Horlicks line shows the old number struck through until the stop is done.", "Different batch: the line flags for the office; the count can still be sent.", "Owner's phone not here: the code path (stop-drop board).", "Count sent but not confirmed: the stop stays open; Change count resends with a new version (ARCHITECTURE §6).", "No answer in 3 minutes: a line offers Call Sharma ji and Owner is not there (exceptions board).", "Privacy at the counter: a stop screen shows only that stop. Route changes and other shops' names appear on the Route screen only, never over a stop the owner may be looking at."],
  },
};

B["stop-drop"] = {
  title: "03 Stop: drop at Bansal Kirana",
  lede: "The same steps the other way: give, count with the owner, owner confirms. When the owner's phone is not at the shop, a 4-digit code read out by the owner is the fallback (needs a backend endpoint).",
  frames: [
    ["Count what you give", () => phone({
      ...stopHead(4), time: "10:31",
      body: `<p class="p">${t("stop.arrive_drop_body")}</p>
        ${countCard(["horlicks", 3, "B2307"], { batch: "none" })}
        ${countCard(["goodday", 8, "G0418"], { batch: "none" })}
        <div class="grow"></div>
        ${btn("outlined lg", t("stop.report"), "report", "full")}
        ${btn("filled xl", t("stop.send_count"), "send", "full")}`,
    })],
    ["Confirm with a code", () => phone({
      ...stopHead(4), time: "10:36",
      body: `<div class="wait" style="padding-bottom:0"><h2 class="h-md">${t("stop.drop_wait_title")}</h2><p class="p">${t("stop.drop_wait_body")}</p></div>`,
      overlay: `<div class="overlay"><div class="sheet"><span class="handle"></span>
        <h2 class="h-md">${t("stop.code_title")}</h2><p class="p">${t("stop.code_body")}</p>
        <span class="s muted">${t("stop.code_field")}</span>
        <div class="code"><span>4</span><span>7</span><span class="on"></span><span></span></div>
        <div class="keypad">${["1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", ic("backspace")].map((k) => `<span class="key">${k}</span>`).join("")}</div>
        ${btn("filled xl", t("stop.code_confirm"), "", "full")}
      </div><div class="gesture" style="background:var(--sb-surface-container-low)"></div></div>`,
    })],
    ["Delivered", () => phone({
      ...stopHead(4), time: "10:38",
      body: `<div class="wait"><span class="handoff ok">${ic("check", "filled")}</span><h2 class="h-md">${t("stop.delivered_title")}</h2><p class="p">${t("stop.delivered_body")}</p></div>
        ${papers(STOPS[4], [0])}
        <div class="grow"></div>
        ${btn("filled xl", t("stop.next_arora"), "arrow_forward", "full")}`,
    })],
  ],
  notes: {
    Enter: ["Same as pick-up; the arrow on the stop kind points down for drops, up for pick-ups (icon and word)."],
    Select: ["Code digits fill left to right (effects fast). A wrong code shakes nothing: the field turns to the error colour with words."],
    Success: ["Delivered: the shape morphs from the phone square to the success circle with a confirm haptic; the next stop's name is on the one filled button."],
    States: ["No batch question on drops: the van carries the batch the pick-up already checked.", "Code: not in openapi.json yet (DESIGN.md Open). Until it exists the app hides the code link and owner not there → Retry later (exceptions board)."],
  },
};

B["replan"] = {
  title: "04 Live change: the route re-plans",
  lede: "Bansal Kirana accepted only 3 Horlicks; School Road Store approved 4 more. The planner re-plans in under a second and the driver's list changes in place, with the reason in one line and old numbers struck through. Journey g, steps 2 and 3.",
  frames: [
    ["Before (9:12)", () => routeScreen({ v: "before", done: [], cur: 0, time: "9:12" })],
    ["Change arrives (9:14)", () => routeScreen({ v: "after", done: [], cur: 0, changed: [0, 3], mapH: 170, time: "9:14",
      banner: `<div class="rbanner">${ic("sync")}<b>${t("replan.banner_title")}</b><p>${t("replan.banner_body")}</p><div class="act">${btn("tonal", t("replan.got_it"))}${iconbtn("volume_up")}</div></div>` })],
    ["What changed", () => phone({
      back: true, title: t("replan.banner_title"), sub: t("replan.at"), time: "9:15",
      body: `<p class="p">${t("replan.banner_body")}</p>
        <h2 class="sect">${t("replan.what")}</h2>
        <div class="stops">
          <div class="stop changed"><span class="seq">1</span><span class="nm">${t("shop.sharma")}</span><span class="end">${tag("plain", "sync", t("replan.changed_tag"))}</span><span class="what">${t("replan.sharma_line")}</span></div>
          <div class="stop changed"><span class="seq">4</span><span class="nm">${t("shop.school")}</span><span class="end">${tag("plain", "sync", t("replan.changed_tag"))}</span><span class="what">${t("replan.school_line")}</span></div>
          <div class="stop"><span class="seq">5</span><span class="nm">${t("shop.bansal")}</span><span class="end"></span><span class="what">${t("replan.bansal_line")}</span></div>
        </div>
        <div class="grow"></div>
        ${btn("outlined lg", t("replan.listen"), "volume_up", "full")}
        ${btn("filled xl", t("replan.got_it"), "", "full")}`,
    })],
    ["Variant: a refusal before pick-up", () => routeScreen({ v: "removed", done: [], cur: 0, removed: [5], mapH: 170, time: "9:16",
      banner: `<div class="rbanner">${ic("sync")}<b>${t("replan.banner_title")}</b><p>${t("replan.removed_body")} ${t("replan.removed_line")}</p><div class="act">${btn("tonal", t("replan.got_it"))}${iconbtn("volume_up")}</div></div>` })],
  ],
  motion: [
    ["0 ms", "`route.updated` arrives", "Medium haptic (one). The banner pushes in from the top of the list; nothing above it moves (spatial default, 0.8 / 380)."],
    ["+80 ms", "Changed rows", "Rows whose counts changed cross-fade to the tertiary container (effects default). Each row is a shared element keyed by stop id, so a row that moves slides to its new place (spatial default, may overshoot a little); rows that keep their place stay still."],
    ["+160 ms", "Numbers", "Old count gets the strike-through, the new count rolls up digit by digit (effects fast). Numbers never bounce."],
    ["+200 ms", "Map", "Changed pins get the tertiary ring; a removed stop's pin shrinks out and the line re-joins (spatial slow)."],
    ["Got it", "Settle", "Banner collapses (spatial fast); the changed tint stays on the rows until each stop is done, so a glance later still shows what is new."],
    ["Reduced motion", "Fallback", "No slide or roll: a 150 ms cross-fade to the new list, the banner and tint still show what changed."],
  ],
  notes: {
    Enter: ["See the motion strip: one haptic, banner, changed rows, numbers, map, in that order."],
    Select: ["Banner Listen reads the reason aloud in the app language (the same template as the owner messages, prompt 16)."],
    Success: ["Got it collapses the banner; the current stop never moves while the driver is at it."],
    States: ["Only committed changes reach the driver: the planner sends a route change after both owners said yes (ARCHITECTURE §6), so there is no 'waiting for approval' state in this app.", "The reason names the shop and the number, never a price or another shop's sales.", "A change for a stop already done is not applied; the office gets a note.", "Removed after pick-up: those units go back to the godown (Day end shows them).", "Offline: the change arrives on reconnect (Offline board)."],
  },
};

B["exceptions"] = {
  title: "05 Exceptions: closed, owner away, count, refusal",
  lede: "Report a problem opens four choices. Each one ends the same way: the report goes to Gupta Distributors at once and the driver goes on. Maps to POST /v1/stops/{id}/fail (shop_closed, owner_absent, other) and the delivery `discrepancy` status.",
  frames: [
    ["Report a problem", () => phone({
      ...stopHead(2), time: "9:58",
      body: `<p class="p">${t("stop.arrive_drop_body")}</p><div class="lines">${STOPS[2].items().map((x) => iline(x)).join("")}</div>`,
      overlay: `<div class="overlay"><div class="sheet"><span class="handle"></span>
        <h2 class="h-md">${t("ex.sheet_title")}</h2>
        <div class="choices">
          <div class="choice"><span class="lead">${ic("storefront")}</span><b>${t("ex.closed")}</b><small>${t("ex.closed_sub")}</small></div>
          <div class="choice"><span class="lead">${ic("person_off")}</span><b>${t("ex.absent")}</b><small>${t("ex.absent_sub")}</small></div>
          <div class="choice"><span class="lead">${ic("rule")}</span><b>${t("ex.mismatch")}</b><small>${t("ex.mismatch_sub")}</small></div>
          <div class="choice"><span class="lead">${ic("do_not_disturb_on")}</span><b>${t("ex.refuse")}</b><small>${t("ex.refuse_sub")}</small></div>
        </div>
        ${btn("text", t("ex.cancel"), "", "full")}
      </div><div class="gesture" style="background:var(--sb-surface-container-low)"></div></div>`,
    })],
    ["Shop closed", () => phone({
      ...stopHead(2), time: "9:59",
      body: `<div class="wait"><span class="handoff">${ic("storefront")}</span><h2 class="h-md">${t("ex.closed_title")}</h2><p class="p">${t("ex.closed_body")}</p></div>
        <div class="col">
          <div class="lang on" style="min-height:64px"><span class="radio on"></span><b style="font-size:17px;line-height:25px">${t("ex.closed_choice_a")}</b><span></span></div>
          <div class="lang" style="min-height:64px"><span class="radio"></span><b style="font-size:17px;line-height:25px">${t("ex.closed_choice_b")}</b><span></span></div>
        </div>
        ${btn("outlined lg", t("ex.photo"), "photo_camera", "full")}
        <div class="grow"></div>
        ${btn("filled xl", t("ex.send_report"), "send", "full")}`,
    })],
    ["Count doesn't match", () => phone({
      ...stopHead(0), time: "9:28",
      body: `<div class="card warn"><div class="head">${ic("warning")}${t("ex.mm_title")}</div><p class="p">${t("ex.mm_body")}</p></div>
        <div class="vs"><div class="mine"><span>${t("ex.mm_counted")}</span><b>7</b></div><div><span>${t("ex.mm_planned")}</span><b>9</b></div></div>
        <div class="field"><label>${t("ex.mm_why")}</label><span class="v" style="font-size:17px">${t("ex.mm_reason")}</span></div>
        <p class="s muted" style="margin:0">${t("ex.mm_note")}</p>
        <div class="grow"></div>
        ${btn("filled xl", t("ex.mm_send"), "send", "full")}`,
    })],
    ["Owner says no, then sent", () => phone({
      ...stopHead(5), time: "10:52",
      body: `<h2 class="h-md">${t("ex.refuse_title")}</h2><p class="p">${t("ex.refuse_body")}</p>
        <div class="col">
          ${[["r_no_space", 1], ["r_changed_mind", 0], ["r_quality", 0], ["r_other", 0]].map(([k, on]) => `<div class="lang ${on ? "on" : ""}" style="min-height:56px"><span class="radio ${on ? "on" : ""}"></span><b style="font-size:17px;line-height:25px">${t("ex." + k)}</b><span></span></div>`).join("")}
        </div>
        <p class="s muted" style="margin:0">${t("ex.refuse_keep")}</p>
        <div class="grow"></div>${btn("filled xl", t("ex.to_dayend"), "arrow_forward", "full")}`,
      overlay: `<div class="snack" style="bottom:112px">${ic("check_circle")}<span>${t("ex.sent_title")}. ${t("common.sent_to")}</span></div>`,
    })],
  ],
  notes: {
    Enter: ["The problem sheet rises over the stop (spatial default); the stop's items stay visible behind the scrim."],
    Select: ["A choice morphs rounder and fills (shape morph, spatial fast). Send report shows the loading shape in place of its icon."],
    Success: ["Snackbar 'Report sent. Sent to Gupta Distributors' (effects default); the stop row changes to Retry later or Not done with icon and words.", "Mismatch: the count goes to the owner with both numbers; the dashboard flags the difference (ARCHITECTURE §6)."],
    States: ["Owner not there: same flow as closed with 'Owner is not there'; stock stays on the van (PRD g step 5).", "Refusal is sent as reason 'other' with the picked text; a dedicated reason is listed in DESIGN.md Open.", "No blame words. The driver never argues; the office talks to the owner.", "Offline: the report is saved on the phone and sent on reconnect."],
  },
};

B["dayend"] = {
  title: "06 Day end: summary and sync",
  lede: "What was done, what goes back to the godown, and whether everything reached the office. Finish day turns off location sharing.",
  frames: [
    ["All sent", () => phone({
      back: true, title: t("dayend.title"), sub: t("common.date"), time: "13:45",
      body: `<div class="card low" style="gap:4px"><span class="h-md">${t("dayend.all_done")}</span><span class="p muted">${t("dayend.summary")}</span></div>
        <div class="sum">
          <div class="t">${ic("north")}<span class="v">41</span><span class="l">${t("dayend.picked")}</span></div>
          <div class="t">${ic("south")}<span class="v">36</span><span class="l">${t("dayend.dropped")}</span></div>
          <div class="t wide">${ic("description")}<span class="col tight"><b style="font-size:17px">${t("dayend.papers_given")}</b><span class="l">6 / 7 · ${t("dayend.paper_missing")}</span></span></div>
        </div>
        <h2 class="sect">${t("dayend.back_godown")}</h2>
        <div class="seg">${`<div class="li has-lead"><span class="lead">${ic("undo")}</span><span class="name">${t("dayend.back_line")}</span></div>`}</div>
        <div class="sync ok">${ic("cloud_done")}<b>${t("dayend.sync_ok")}</b><span class="s">${t("dayend.sync_ok_sub")}</span></div>
        <div class="grow"></div>
        <p class="s muted" style="margin:0">${t("dayend.thanks")}</p>
        ${btn("filled xl", t("dayend.finish"), "flag", "full")}`,
    })],
    ["Still sending", () => phone({
      back: true, title: t("dayend.title"), sub: t("common.date"), offline: true, time: "13:45",
      banner: offlineBanner(),
      body: `<div class="card low" style="gap:4px"><span class="h-md">${t("dayend.all_done")}</span><span class="p muted">${t("dayend.summary")}</span></div>
        <div class="sync pending">${ic("cloud_upload")}<b>${t("dayend.sync_wait")}</b><span class="s">${t("dayend.sync_wait_sub")}</span></div>
        <div class="seg">
          <div class="li has-lead"><span class="lead">${ic("south")}</span><span class="name">${t("dayend.q_bansal")}</span><span class="end">${tag("sim", "cloud_upload", t("common.waiting_send"))}</span></div>
          <div class="li has-lead"><span class="lead">${ic("report")}</span><span class="name">${t("dayend.q_arora")}</span><span class="end">${tag("sim", "cloud_upload", t("common.waiting_send"))}</span></div>
        </div>
        <div class="grow"></div>
        ${btn("outlined xl", t("dayend.finish_wait"), "", "full")}`,
    })],
  ],
  notes: {
    Enter: ["Numbers count up once from 0 (effects slow, no overshoot)."],
    Select: ["Finish day: confirm haptic; location sharing stops and the status-bar location icon goes away."],
    Success: ["When the last waiting item sends, its tag cross-fades to the success row (effects default) and the filled Finish day returns."],
    States: ["Picked 41 (9 Horlicks, 13 Good Day, 19 Dettol), dropped 36: 5 Good Day go back after Arora said no. Synthetic.", "Finish anyway is outlined: the outbox keeps sending in the background (AGENTS §4)."],
  },
};

B["offline"] = {
  title: "07 Offline: actions queued",
  lede: "The network drops in the Adalat Bazaar lanes. The driver keeps working: counts and reports are saved on the phone and sent in order when the network is back. Nothing is cut offline; only the sending waits.",
  frames: [
    ["Count saved on the phone", () => phone({
      ...stopHead(4), offline: true, time: "10:34",
      banner: offlineBanner(),
      body: `<div class="wait"><span class="handoff">${ic("save")}</span><h2 class="h-md">${t("net.count_saved")}</h2><p class="p">${t("net.count_saved_body")}</p>${tag("sim", "cloud_upload", t("net.will_send"))}</div>
        <div class="lines">${iline(["horlicks", 3, "B2307"])}${iline(["goodday", 8, "G0418"])}</div>
        <div class="grow"></div>
        ${btn("filled xl", t("stop.next_arora"), "arrow_forward", "full")}`,
    })],
    ["Route while offline", () => routeScreen({ v: "after", done: [0, 1, 2, 3], cur: 5, mapH: 200, offline: true, time: "10:40", collapse: true,
      tags: { 0: tag("ok", "check_circle", t("common.done")), 1: tag("ok", "check_circle", t("common.done")), 2: tag("ok", "check_circle", t("common.done")), 3: tag("ok", "check_circle", t("common.done")), 4: tag("sim", "cloud_upload", t("common.waiting_send")) } })],
    ["Back online", () => routeScreen({ v: "after", done: [0, 1, 2, 3, 4], cur: 5, mapH: 200, time: "10:47", collapse: true,
      tags: { 0: tag("ok", "check_circle", t("common.done")), 1: tag("ok", "check_circle", t("common.done")), 2: tag("ok", "check_circle", t("common.done")), 3: tag("ok", "check_circle", t("common.done")), 4: tag("ok", "check_circle", t("common.done")) },
      overlay: `<div class="snack" style="bottom:200px">${ic("cloud_done")}<span>${t("net.back")}</span><b>${t("net.view")}</b></div>` })],
    ["Variant: a change that came while offline", () => phone({
      title: t("route.title"), sub: t("route.progress", { done: 3, of: 6 }), actions: more(), time: "10:12",
      body: `<div class="rbanner">${ic("sync")}<b>${t("net.plan_arrived")}</b><p>${t("net.plan_arrived_body")}</p><div class="act">${btn("tonal", t("replan.got_it"))}</div></div>
        ${stopList([stopRow(3, { v: "after", state: "changed", tagHtml: tag("plain", "sync", t("replan.changed_tag")) }), stopRow(4, { v: "after" }), stopRow(5, { v: "after" })])}
        <div class="seg"><div class="li has-lead err"><span class="lead">${ic("error")}</span><span class="name">${t("net.failed")}</span><span class="end">${btn("tonal", t("net.send_again"))}</span><span class="sub">${t("net.failed_line")}</span></div></div>`,
    })],
  ],
  notes: {
    Enter: ["The offline banner pushes the content down (spatial default); it never covers the current stop's buttons."],
    Select: ["Actions work the same offline. 'Send count' saves to the outbox with an idempotency key and shows 'Will send when online'."],
    Success: ["On reconnect the outbox sends in order; each 'Waiting to send' tag cross-fades to Done (effects default), then one snackbar sums it up.", "A plan change that came while offline is shown after the outbox has sent, so the driver's count is never overwritten by a newer plan (ARCHITECTURE §6)."],
    States: ["Couldn't send (the server rejected it): error colour, words and Send again.", "Location points are buffered and sent too; the dashboard shows a gap, not a jump."],
  },
};

B["lang-en"] = {
  title: "Languages: English",
  lede: "Today, Route and the pick-up count in English. Same layout and tokens; Hindi is the default (boards 01 to 07).",
  lang: "en",
  frames: [["Today", todayMain], ["Route", () => routeScreen({ v: "before", done: [], cur: 0, time: "9:12" })], ["Count", () => B["stop-pickup"].frames[1][1]()]],
  notes: { States: ["Latin text at body 16 to 18. Digits are Latin in every language."] },
};
B["lang-pa"] = {
  title: "Languages: Punjabi",
  lede: "The same three screens in Punjabi (Gurmukhi). Many drivers on Patiala routes read Gurmukhi first. Needs native review before it ships.",
  lang: "pa",
  frames: [["Today", todayMain], ["Route", () => routeScreen({ v: "before", done: [], cur: 0, time: "9:12" })], ["Count", () => B["stop-pickup"].frames[1][1]()]],
  notes: { States: ["Noto Sans Gurmukhi at the Indic sizes (min 14, line height 1.5).", "Needs native review."] },
};

window.BOARDS = B;

function render() {
  const q = new URLSearchParams(location.search);
  document.documentElement.className = q.get("mode") === "dark" ? "dark" : "light";
  const id = q.get("board") || "today";
  const b = B[id];
  const base = q.get("lang") || b.lang || "hi";
  let frames = b.frames.map(([cap, fn]) => { LANG = base; return `<figure><figcaption>${cap}</figcaption>${fn()}</figure>`; }).join("");
  if (b.motion) frames += `<figure><figcaption>Motion: the live re-order</figcaption><div class="motion">${b.motion.map(([tm, h, d]) => `<div class="mstep"><span class="tm">${tm}</span><span><b>${h}</b><span class="muted">${d}</span></span></div>`).join("")}</div></figure>`;
  const notes = Object.entries(b.notes).map(([h, items]) => `<section><h3>${h === "Enter" ? "Motion on enter" : h === "Select" ? "Motion on select" : h === "Success" ? "Motion on success" : "States and rules"}</h3><ul>${items.map((x) => `<li>${x}</li>`).join("")}</ul></section>`).join("");
  document.body.innerHTML = `<div class="board"><header><h1>${b.title}</h1><p class="lede">${b.lede}</p></header><div class="frames">${frames}</div><aside class="notes">${notes}<p>Synthetic demo route from backend/app/seed. Hindi and Punjabi need native review.</p></aside></div>`;
  document.title = b.title;
  if (MISSING.size) console.warn("missing strings", [...MISSING].join(", "));
  document.body.dataset.missing = [...MISSING].join(" ");
}
if (document.readyState === "loading") addEventListener("DOMContentLoaded", render); else render();
