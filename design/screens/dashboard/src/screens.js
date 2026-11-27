// Distributor dashboard mock-ups. Design artefact, not app code.
// dashboard.html?screen=<id>&mode=light|dark[&lang=en|hi|pa] renders one full page. The width comes from
// the window (1440, 1280 or 390); the layout is responsive CSS. Copy comes from strings.js.
// Data: the seed's synthetic Route 4 (backend/app/seed/demo_data.py) and PRD journeys e, f, g.
// Eval numbers: backend/evals/results/capture_rules.json and backtest.json.

let LANG = "en";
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
const btn = (kind, text, icon = "", extra = "") => `<button class="btn ${kind} ${extra}">${icon ? ic(icon) : ""}${text}</button>`;
const tbtn = (text, icon = "") => `<span class="textbtn">${icon ? ic(icon) : ""}${text}</span>`;
const synth = () => tag("line", "science", t("common.synthetic"));
const sim = () => tag("sim", "theater_comedy", t("common.simulated"));
const shop = (id) => t("shop." + id);
const item = (id) => t("item." + id);
const rs = (n) => "₹" + n.toLocaleString("en-IN");
const gate = (kind, text) => `<span class="gate ${kind}">${ic({ ok: "check_circle", no: "cancel", part: "adjust", wait: "schedule", skip: "history" }[kind])}${text}</span>`;

const MARK = `<svg viewBox="0 0 48 48" aria-hidden="true"><path class="mark-arch" d="M11 38V23a13 13 0 0 1 26 0v15"/><rect class="mark-box" x="19" y="28" width="10" height="10"/><rect class="mark-base" x="5" y="38" width="38" height="5"/></svg>`;

// ---------- shell ----------
const NAV = [["overview", "space_dashboard"], ["twin", "grid_view"], ["lots", "warning"], ["agent", "account_tree"], ["approvals", "how_to_reg"], ["documents", "description"], ["delivery", "local_shipping"], ["whatif", "tune"], ["impact", "monitoring"], ["settings", "settings"]];
function shell({ active, title, sub = "", actions = "", body, mbar = "" }) {
  const nav = NAV.map(([id, i]) => `<a class="nav ${id === active ? "on" : ""}">${ic(i)}<span class="lbl">${t("nav." + id)}</span>${id === "approvals" ? `<span class="cnt">1</span>` : ""}</a>`).join("");
  return `<div class="app">
    <nav class="side" aria-label="Main">
      <div class="brand">${MARK}<span class="wordmark">Stockbridge</span></div>
      ${nav}
      <div class="grow"></div>
      <div class="side-foot"><span class="routepick"><span>${t("common.route")}</span>${ic("unfold_more")}</span><span class="muted">${t("common.distributor")}</span>${tag("line", "science", t("common.synthetic_data"))}</div>
    </nav>
    <header class="mtop"><span class="iconbtn" aria-label="${t("common.menu")}">${ic("menu")}</span>${MARK}<span class="wordmark">Stockbridge</span>${tag("line", "science", t("common.synthetic"))}</header>
    <main>
      <div class="ph"><div><h1>${title}</h1>${sub ? `<p class="sub">${sub}</p>` : ""}</div><div class="actions">${actions}</div></div>
      ${body}
    </main>
    ${mbar ? `<div class="mbar">${mbar}</div>` : ""}
  </div>`;
}
const search = () => `<span class="search hide-m">${ic("search")}${t("common.search")}</span>`;

// ---------- route data (seed km grid, depot at 0,0) ----------
const SHOPS = {
  sharma: [1.0, 1.2], bansal: [2.1, 0.8], school: [2.6, 2.0], gill: [3.5, 0.4],
  arora: [4.0, 1.5], verma: [0.6, 3.0], sethi: [1.4, 3.6], kaur: [3.0, 3.2],
};
const ROUTE = ["sharma", "verma", "sethi", "school", "bansal", "arora"]; // Tuesday, planner's order
const RISK = { sharma: "risk", gill: "risk", verma: "ok", bansal: "out", school: "ok", arora: "ok", sethi: "ok", kaur: "ok" };
const RISK_G = { risk: "schedule", out: "trending_down", ok: "check", refused: "block" };

// Drawn map: streets through every shop, a park and the canal, the godown square. Not to scale.
function dmap({ W = 760, H = 380, mode = "risk", done = [], cur = -1, changed = [], van = null }) {
  const sx = (x) => 60 + x * ((W - 150) / 4), sy = (y) => H - 40 - y * ((H - 80) / 3.6);
  const xs = [0, ...Object.values(SHOPS).map((p) => p[0])], ys = [0, ...Object.values(SHOPS).map((p) => p[1])];
  let s = `<rect class="water" x="0" y="${sy(2.45)}" width="${W}" height="10"/>`;
  s += `<rect class="park" x="${sx(1.75)}" y="${sy(3.45)}" width="${sx(2.5) - sx(1.75)}" height="${sy(2.75) - sy(3.45)}" rx="10"/>`;
  s += ys.map((y) => `<path class="street" d="M0,${sy(y)} H${W}"/>`).join("") + xs.map((x) => `<path class="street" d="M${sx(x)},0 V${H}"/>`).join("");
  s += `<path class="street minor" d="M${sx(0.1)},${sy(2.1)} L${sx(3.2)},${sy(0.05)}"/><path class="street minor" d="M${sx(2.2)},${sy(3.6)} L${sx(4.3)},${sy(2.2)}"/>`;
  const leg = (a, b) => `M${sx(a[0])},${sy(a[1])} V${sy(b[1])} H${sx(b[0])}`;
  const pts = [[0, 0], ...ROUTE.map((id) => SHOPS[id]), [0, 0]];
  for (let i = 0; i < pts.length - 1; i++) s += `<path class="path ${mode === "route" && done.includes(i) ? "done" : ""}" d="${leg(pts[i], pts[i + 1])}"/>`;
  if (mode === "risk") s += `<path class="path later" d="M${sx(3.5)},${sy(0.4)} V${sy(3.2)} H${sx(3.0)}"/>`; // Thursday: Gill → Kaur
  s += `<g class="depot"><rect x="${sx(0) - 10}" y="${sy(0) - 10}" width="20" height="20" rx="4"/></g><text class="lab2" x="${sx(0) + 16}" y="${sy(0) + 5}">Godown</text>`;
  for (const [id, [x, y]] of Object.entries(SHOPS)) {
    const X = sx(x), Y = sy(y);
    let pin;
    if (mode === "risk") {
      const r = RISK[id];
      pin = `<g class="pin ${r}"><circle cx="${X}" cy="${Y}" r="15"/><text class="g" x="${X}" y="${Y}">${RISK_G[r]}</text></g>`;
    } else {
      const i = ROUTE.indexOf(id);
      if (i < 0) { pin = `<g class="pin off"><circle cx="${X}" cy="${Y}" r="11"/></g>`; }
      else {
        const cls = done.includes(i + 1) ? "done" : i + 1 === cur ? "cur" : changed.includes(i + 1) ? "changed" : "";
        pin = `${i + 1 === cur ? `<circle class="ring" cx="${X}" cy="${Y}" r="26"/>` : ""}<g class="pin stop ${cls}"><circle cx="${X}" cy="${Y}" r="${i + 1 === cur ? 18 : 15}"/><text class="n" x="${X}" y="${Y}">${i + 1}</text></g>`;
      }
    }
    const right = x < 3.6;
    s += pin + `<text class="lab" x="${right ? X + 22 : X - 22}" y="${Y + 5}" text-anchor="${right ? "start" : "end"}">${shop(id)}</text>`;
  }
  if (van) s += `<g class="van"><circle cx="${sx(van[0])}" cy="${sy(van[1])}" r="14"/><text class="g" x="${sx(van[0])}" y="${sy(van[1])}">local_shipping</text></g>`;
  return `<div class="dmap"><svg viewBox="0 0 ${W} ${H}" role="img" aria-label="${t("overview.map_title")}">${s}</svg></div>`;
}
const riskLegend = () => `<div class="legend">${[["risk", "schedule", "risk.at_risk"], ["out", "trending_down", "risk.stockout"], ["ok", "check", "risk.ok"]].map(([c, g, k]) => `<span class="li2"><span class="sw2 ${c}">${g}</span>${t(k)}</span>`).join("")}<span class="li2">${t("risk.legend")}</span></div>`;

// ---------- refusal card ----------
const refusal = (compact = false) => `<section class="refusal" aria-label="${t("trace.refuse")}">
  <span class="ib">${ic("block")}</span>
  <b>${t("refusal.title")}</b>
  <span class="d">${t("refusal.detail")}</span>
  ${compact ? "" : `<span class="w">${t("refusal.why")}</span>`}
  <span class="a">${btn("outlined sm", t("refusal.open_claim"), "description")}</span>
</section>`;

// ---------- trace ----------
// [verb key, kind, icon, text key, time, extra class]
const TRACE_ALL = [
  ["detect", "", "search", "s_detect", "Mon 10:02"],
  ["refuse", "refused", "block", "s_refuse", "10:02"],
  ["plan", "", "account_tree", "s_plan", "10:02"],
  ["ask", "", "send", "s_ask", "10:03"],
  ["answer", "ok", "check_circle", "s_sharma", "10:14"],
  ["answer", "ok", "check_circle", "s_others", "10:24"],
  ["answer", "part", "adjust", "s_bansal", "10:21"],
  ["answer", "no", "cancel", "s_arora", "10:26"],
  ["remember", "", "bookmark", "s_remember", "10:26"],
  ["replan", "replan", "sync", "s_replan", "10:26"],
  ["commit", "commit", "task_alt", "s_commit", "10:31"],
  ["route", "", "local_shipping", "s_route", "10:31"],
  ["answer", "ok", "check_circle", "s_school", "Tue 9:12"],
  ["replan", "replan", "sync", "s_routeupd", "9:12"],
];
const tstep = ([vb, kind, i, tx, tm, extra = ""]) => `<div class="tstep ${kind} ${extra}"><span class="ti">${ic(i)}</span><span class="vb">${t("trace." + vb)}</span><span class="tm">${tm}</span><span class="tx">${t("trace." + tx)}</span></div>`;

// ---------- screens ----------
const S = {};

S.overview = () => shell({
  active: "overview", title: t("overview.title"),
  sub: `${t("common.distributor")} · ${t("common.route")} · ${t("common.today")}, 10:05`,
  actions: `${search()}${btn("outlined", t("nav.whatif"), "tune")}${btn("filled", t("common.run_agent"), "play_arrow")}`,
  mbar: btn("filled", t("common.run_agent"), "play_arrow"),
  body: `${refusal()}
  <div class="kledger">
    <div class="k"><span class="l">${t("overview.k_risk")}</span><span class="v">${rs(5018)}</span><span class="f">${t("overview.k_risk_foot")}</span></div>
    <div class="k"><span class="l">${t("overview.k_moved")}</span><span class="v">41 <small>${t("overview.units_word")}</small></span><span class="f">${t("overview.k_moved_foot")}</span></div>
    <div class="k"><span class="l">${t("overview.k_avoided")}</span><span class="v">${rs(3122)}</span><span class="f">${t("overview.k_avoided_foot")}</span></div>
    <div class="k"><span class="l">${t("overview.k_pending")}</span><span class="v">1</span><span class="f">${t("overview.k_pending_foot")}</span></div>
    <div class="k"><span class="l">${t("overview.k_stockout")}</span><span class="v">2</span><span class="f">${t("overview.k_stockout_foot")}</span></div>
  </div>
  <p class="kcap">${synth()}${t("overview.k_note")}</p>
  <div class="grid2">
    <section class="panel hide-m">
      <div class="hd"><div><h2 class="pt">${t("overview.map_title")}</h2><p class="ps">${t("overview.map_sub")}</p></div>${tbtn(t("nav.twin"), "arrow_forward")}</div>
      ${dmap({ mode: "risk" })}
      ${riskLegend()}
    </section>
    <div class="stack">
      <section class="panel">
        <div class="hd"><h2 class="pt">${t("overview.needs_title")}</h2></div>
        <div class="stack" style="gap:0">
          ${[["schedule", "overview.need_kaur", btn("outlined sm", t("overview.remind"), "notifications")],
             ["inventory_2", "overview.need_gill", btn("text sm", t("overview.flag_next"))],
             ["trending_down", "overview.need_bansal", btn("text sm", t("overview.add_order"))]].map(([i, k, a], n) =>
            `<div class="between" style="padding:10px 0;${n ? "border-top:1px solid var(--sb-outline-variant)" : ""}"><span class="row" style="flex-wrap:nowrap;align-items:flex-start;gap:12px">${ic(i, "muted")}<span class="s14">${t(k)}</span></span>${a}</div>`).join("")}
        </div>
      </section>
      <section class="panel hide-m">
        <div class="hd"><div><h2 class="pt">${t("overview.trace_title")}</h2><p class="ps">${t("overview.last_run")}</p></div>${tbtn(t("trace.full"), "arrow_forward")}</div>
        <div class="tl">${[TRACE_ALL[13], TRACE_ALL[12], TRACE_ALL[9]].map(tstep).join("")}</div>
      </section>
    </div>
  </div>`,
});

// Agent run: the plan as a flow, both owners' gates per move, the trace.
const GIVERS = [
  { id: "h", shop: "sharma", item: "horlicks", batch: "B2307", n: 9, sub: "agent.takeback" },
  { id: "g", shop: "sharma", item: "goodday", batch: "G0418", n: 13, sub: "agent.clearance" },
  { id: "b", shop: "gill", item: "bournvita", batch: "B1981", n: 7, sub: "agent.takeback" },
  { id: "d", shop: "verma", item: "dettol", batch: "D554", n: 19, sub: "agent.takeback" },
  { id: "r", shop: "sharma", item: "bread", batch: "0712", n: 8, sub: "risk.refused", refused: true },
];
const RECV = ["bansal", "school", "arora", "kaur", "sethi"];
function flow(state) {
  const live = state === "live";
  const W = 640, NW = 232, RX = W - NW, gy = (i) => 30 + i * 74, H = 30 + 5 * 74;
  // [giver, receiver, units, kind, label]
  const L = [
    ["h", "bansal", 3, "part", live ? "3 / 7" : "3"],
    ["h", "school", 6, live ? "new" : "ok", live ? "2 + 4?" : "6"],
    ["g", "bansal", 8, "ok", "8"], ["g", "arora", 5, "ok", "5"],
    ["b", "arora", 7, "no", "7 no"], ["b", "kaur", 4, "new", "4?"],
    ["d", "sethi", 19, "ok", "19"],
  ];
  const RS = {
    bansal: ["agent.r_bansal", "part", "adjust"], school: [live ? "agent.r_school_live" : "agent.r_school", live ? "wait" : "ok", live ? "schedule" : "check_circle"],
    arora: ["agent.r_arora", "part", "adjust"], kaur: ["agent.r_kaur", "wait", "schedule"], sethi: ["agent.r_sethi", "ok", "check_circle"],
  };
  let s = `<text class="colh" x="0" y="14">${t("agent.give")}</text><text class="colh" x="${RX}" y="14">${t("agent.receive")}</text>`;
  const outN = {}, inN = {};
  L.forEach(([g, r, n, k, lab]) => {
    const gi = GIVERS.findIndex((x) => x.id === g), ri = RECV.indexOf(r);
    outN[g] = (outN[g] || 0) + 1; inN[r] = (inN[r] || 0) + 1;
    const y1 = gy(gi) + 20 + (outN[g] - 1) * 18, y2 = gy(ri) + 20 + (inN[r] - 1) * 16;
    const w = Math.max(3, n * 1.1);
    s += `<path class="lk ${k}" stroke-width="${w}" d="M${NW},${y1} C${W / 2},${y1} ${W / 2},${y2} ${RX},${y2}"/>`;
    s += `<text class="ll ${k}" x="${RX - 8}" y="${y2 - w / 2 - 4}" text-anchor="end">${lab}</text>`;
  });
  GIVERS.forEach((g, i) => {
    const y = gy(i);
    s += `<g class="node give ${g.refused ? "refused" : ""}"><rect x="0" y="${y}" width="${NW}" height="60" rx="10"/>
      <text class="t1" x="14" y="${y + 24}">${item(g.item)} × ${g.n}</text>
      <text class="t2" x="14" y="${y + 44}">${shop(g.shop)} · ${g.batch}</text>
      ${g.refused ? `<text class="st info" x="${NW - 22}" y="${y + 30}">block</text>` : ""}</g>`;
  });
  RECV.forEach((r, i) => {
    const y = gy(i), [k, st, gl] = RS[r];
    const isNew = r === "kaur" || (live && r === "school");
    s += `<g class="node ${isNew ? "new" : ""}"><rect x="${RX}" y="${y}" width="${NW}" height="60" rx="10"/>
      <text class="t1" x="${RX + 14}" y="${y + 24}">${shop(r)}</text>
      <text class="t2" x="${RX + 14}" y="${y + 44}">${t(k)}</text>
      <text class="st ${st}" x="${RX + NW - 22}" y="${y + 30}">${gl}</text></g>`;
  });
  return `<div class="flow"><svg viewBox="-2 0 ${W + 4} ${H}" role="img" aria-label="${t("agent.flow_title")}">${s}</svg></div>`;
}
function moves(state) {
  const live = state === "live";
  const M = [
    ["horlicks", "B2307", "sharma", "bansal", `<span class="was">7</span>3`, gate("ok", "10:14"), gate("part", t("common.only_n", { n: 3 }) + " · 10:21"), tag("ok", "check", live ? t("agent.both_yes") : t("agent.committed"))],
    ["horlicks", "B2307", "sharma", "school", live ? `2 + 4` : `6`, gate("skip", t("common.not_asked_short")), live ? gate("wait", t("common.waiting") + " · 10:26") : gate("ok", "Tue 9:12"), live ? tag("plain", "schedule", t("agent.wait_recv")) : tag("ok", "check", t("agent.committed"))],
    ["goodday", "G0418", "sharma", "bansal", "8", gate("ok", "10:14"), gate("ok", "10:21"), tag("ok", "check", live ? t("agent.both_yes") : t("agent.committed"))],
    ["goodday", "G0418", "sharma", "arora", "5", gate("ok", "10:14"), gate("ok", "10:26"), tag("ok", "check", live ? t("agent.both_yes") : t("agent.committed"))],
    ["bournvita", "B1981", "gill", "arora", `<span class="was">7</span>`, gate("ok", "10:17"), gate("no", t("common.declined") + " · 10:26"), tag("danger", "close", t("agent.dropped"))],
    ["bournvita", "B1981", "gill", "kaur", "4", gate("skip", t("common.not_asked_short")), gate("wait", t("common.waiting") + " · 10:26"), tag("plain", "schedule", t("agent.wait_recv"))],
    ["dettol", "D554", "verma", "sethi", "19", gate("ok", "10:19"), gate("ok", "10:24"), tag("ok", "check", live ? t("agent.both_yes") : t("agent.committed"))],
  ];
  const rows = M.map(([it, b, g, r, n, gg, rg, st], i) => {
    const ch = (live && i === 1) || i === 5 ? "changed" : "";
    return `<tr class="${ch}"><td><span class="nm">${item(it)}</span><span class="sub">${shop(g)} → ${shop(r)}</span></td><td class="num">${n}</td><td>${gg}</td><td>${rg}</td><td>${st}</td></tr>`;
  }).join("");
  const table = `<table class="moves hide-m"><thead><tr><th>${t("agent.move")}</th><th class="num">${t("agent.units")}</th><th>${t("agent.giver")}</th><th>${t("agent.receiver")}</th><th>${t("agent.state")}</th></tr></thead><tbody>${rows}</tbody></table>`;
  const list = `<div class="movelist">${M.map(([it, b, g, r, n, gg, rg, st], i) => `<div class="mv2 ${(live && i === 1) || i === 5 ? "changed" : ""}"><div class="between"><b>${item(it)} × ${n}</b>${st}</div><span class="s14">${shop(g)} → ${shop(r)}</span><div class="gates">${gg}${rg}</div></div>`).join("")}</div>`;
  return table + list;
}
function agentScreen(state) {
  const live = state === "live";
  const trace = live ? TRACE_ALL.slice(0, 10).concat([["replan", "live", "progress_activity", "s_replanning", "10:26"]]) : TRACE_ALL;
  return shell({
    active: "agent", title: t("agent.title"),
    sub: `${live ? t("agent.sub_live") : t("agent.sub_done")} ${live ? tag("tert", "sync", t("agent.st_replanning")) : tag("ok", "task_alt", t("agent.st_done"))} ${synth()}`,
    actions: live ? `${btn("outlined", t("agent.pause"), "pause")}` : `${btn("outlined", t("agent.docs_ready"), "description")}${btn("filled", t("agent.send_route"), "local_shipping")}`,
    mbar: live ? btn("outlined", t("agent.pause"), "pause") : btn("filled", t("agent.send_route"), "local_shipping"),
    body: `${refusal(true)}
    <div class="grid2">
      <div class="stack" style="gap:20px">
        <section class="panel hide-m">
          <div class="hd"><div><h2 class="pt">${t("agent.flow_title")}</h2><p class="ps">${t("agent.flow_sub")}</p></div>${live ? tag("tert", "sync", t("agent.round2")) : ""}</div>
          <div class="statusbar ${live ? "" : "ok"}">${ic(live ? "sync" : "task_alt")}<span>${live ? t("agent.bar_live") : t("agent.bar_done")}</span><span class="sp">${t("agent.solver")}</span></div>
          ${flow(state)}
        </section>
        <div class="statusbar show-m ${live ? "" : "ok"}">${ic(live ? "sync" : "task_alt")}<span>${live ? t("agent.bar_live") : t("agent.bar_done")}</span></div>
        <section class="panel flush">
          <div class="hd"><div><h2 class="pt">${t("agent.answers_title")}</h2><p class="ps">${t("agent.answers_sub", { n: live ? 10 : 11, of: 12 })}</p></div>${tag("pri", "lock", t("agent.gate_rule"))}</div>
          ${moves(state)}
        </section>
      </div>
      <section class="panel">
        <div class="hd"><div><h2 class="pt">${t("agent.trace_title")}</h2><p class="ps">${t("agent.trace_sub")}</p></div>${live ? tag("pri", "radio_button_checked", t("common.live")) : ""}</div>
        <div class="tl">${trace.map((s, i) => tstep(!live && i >= 12 ? [...s, "new"] : s)).join("")}</div>
      </section>
    </div>`,
  });
}
S.agent = () => agentScreen("live");
S["agent-done"] = () => agentScreen("done");

// Route twin: shops × items, each cell one lot by batch and expiry.
const TWIN = {
  sharma: { horlicks: ["zero", 0, "", "", 0, 0, "twin.picked"], goodday: ["ok", 7, "G0418", "25 Dec", 25, 0.29], bread: ["refused", 12, "0712", "2 Dec", 2, 2.0, "twin.s_refused"], parleg: ["ok", 11, "P1101", "30 Mar", 120, 3.0] },
  bansal: { horlicks: ["ok", 2, "B2311", "29 Jan", 60, 0.43], goodday: ["out", 3, "G0422", "9 Jan", 40, 1.7], bread: ["out", 0, "", "", 0, 3.0] },
  school: { horlicks: ["none", 0, "", "", 0, 0.21] },
  gill: { horlicks: ["none", 0, "", "", 0, 0.05], bournvita: ["risk", 8, "B1981", "2 Jan", 33, 0.05, "twin.s_moving_thu"] },
  arora: { goodday: ["none", 0, "", "", 0, 0.6], bournvita: ["none", 0, "", "", 0, 0.4] },
  verma: { dettol: ["ok", 5, "D554", "21 Jan", 52, 0.1] },
  sethi: { dettol: ["ok", 5, "D561", "30 Mar", 120, 0.5] },
  kaur: { horlicks: ["none", 0, "", "", 0, 0.1], bournvita: ["none", 0, "", "", 0, 0.15], dettol: ["none", 0, "", "", 0, 0.2] },
};
const COLS = ["horlicks", "goodday", "bread", "bournvita", "dettol"];
function twinCell(c) {
  if (!c) return `<td class="none"><span class="vh">${t("twin.not_sold")}</span></td>`;
  const [st, u, b, exp, d, rate, note] = c;
  const g = { risk: "schedule", out: "trending_down", refused: "block", ok: "check", none: "" }[st];
  const rateTxt = rate ? t("twin.rate_n", { n: rate }) : t("twin.sells_none");
  if (!u) return `<td class="${st === "out" ? "out" : "zero"}"><span class="u">${g ? ic(g) : ""}0</span><span class="b">${t("twin.no_stock")}</span><span class="b ${note ? "nt" : ""}">${note ? t(note) : rateTxt}</span></td>`;
  return `<td class="${st}"><span class="u">${ic(g)}${u}<small>${exp}</small></span><span class="b">${b} · ${rateTxt}</span>${note ? `<span class="b nt">${t(note)}</span>` : `<span class="b">${t("twin.cover", { n: Math.round(u / rate) })}</span>`}</td>`;
}
S.twin = () => shell({
  active: "twin", title: t("twin.title"),
  sub: `${t("twin.sub")} ${synth()}`,
  actions: `${search()}${btn("outlined", t("twin.export"), "download")}`,
  body: `<div class="row" style="justify-content:space-between"><div class="legend">${[["risk", "schedule", "twin.legend_risk"], ["out", "trending_down", "twin.legend_out"], ["refused", "block", "twin.legend_refuse"], ["ok", "check", "twin.legend_ok"]].map(([c, g, k]) => `<span class="li2"><span class="sw2 ${c}">${g}</span>${t(k)}</span>`).join("")}</div><span class="src">${ic("bolt")}${t("twin.updated")}</span></div>
  <div class="twin">
    <div class="panel" style="padding:12px">
      <table class="tg"><thead><tr><th class="shop">${t("twin.shop")}</th>${COLS.map((c) => `<th>${item(c)}</th>`).join("")}</tr></thead>
      <tbody>${Object.keys(TWIN).map((id) => `<tr class="${id === "sharma" ? "sel" : ""}"><td class="sh ${id === "sharma" ? "sel" : ""}"><b>${shop(id)}</b><span>${t("shop." + id + "_area")}</span></td>${COLS.map((c) => twinCell(TWIN[id][c])).join("")}</tr>`).join("")}</tbody></table>
    </div>
    <aside class="drawer" aria-label="${shop("sharma")}">
      <div class="between" style="align-items:flex-start"><div><h2 class="pt">${shop("sharma")}</h2><p class="ps">${t("twin.drawer_sub")}</p></div><span class="iconbtn" aria-label="${t("twin.close")}">${ic("close")}</span></div>
      <div class="stack" style="gap:8px"><h3 class="s14 strong" style="margin:0">${t("twin.lots_title")}</h3>
      <table><thead><tr><th>${t("twin.item")}</th><th class="num">${t("twin.units")}</th><th class="num">${t("twin.expires")}</th><th class="num">${t("twin.rate")}</th></tr></thead><tbody>
        ${[["horlicks", "B2307", 0, "17 Jan", "0", tag("ok", "", t("twin.picked"))], ["goodday", "G0418", 7, "25 Dec", "0.29", tag("ok", "", t("twin.s_clear13"))], ["bread", "0712", 12, "2 Dec", "2.0", tag("sim", "", t("twin.s_refused"))], ["parleg", "P1101", 11, "30 Mar", "3.0", ""], ["lays", "C0201", 15, "29 Jan", "2.0", ""], ["maggi", "M0310", 8, "29 Apr", "2.5", ""]]
          .map(([it, b, u, e, r, st]) => `<tr><td><span class="nm">${item(it)}</span><span class="sub">${b} ${st}</span></td><td class="num">${u}</td><td class="num">${e}</td><td class="num">${r}</td></tr>`).join("")}
      </tbody></table></div>
      <div class="stack" style="gap:8px">
        <div class="between"><div><h3 class="s14 strong" style="margin:0">${t("twin.chart_title")}</h3><p class="ps s13">${t("twin.chart_sub")}</p></div>${synth()}</div>
        <div class="bars2" role="img" aria-label="${t("twin.chart_title")}">${[3, 2, 4, 3, 5, 2, 3, 3, 4, 2, 3, 4, 2, 3].map((v, i) => `<span class="b ${i === 13 ? "today" : ""}" style="height:${v * 20}%"></span>`).join("")}</div>
        <div class="axis"><span>17 Nov</span><span>24 Nov</span><span>${t("twin.today_short")}</span></div>
      </div>
      <p class="src">${ic("lock")}${t("twin.privacy")}</p>
    </aside>
  </div>`,
});

// At-risk lots
S.lots = () => {
  const R = [
    ["horlicks", "B2307", "sharma", "9 / 9", "17 Jan", 48, tag("pri", "undo", t("lots.t_take")), t("lots.to_horlicks"), "w_horlicks", 2160],
    ["bournvita", "B1981", "gill", "7 / 8", "2 Jan", 33, tag("pri", "undo", t("lots.t_take")), t("lots.to_bournvita"), "w_bournvita", 1624],
    ["dettol", "D554", "verma", "19 / 24", "21 Jan", 52, tag("pri", "undo", t("lots.t_take")), t("lots.to_dettol"), "w_dettol", 741],
    ["bread", "0712", "sharma", "8 / 12", "2 Dec", 2, tag("sim", "block", t("lots.t_refused")), t("lots.to_bread"), "w_bread", 272],
    ["goodday", "G0418", "sharma", "13 / 20", "25 Dec", 25, tag("warn", "sell", t("lots.t_clear")), t("lots.to_goodday"), "w_goodday", 221],
  ];
  return shell({
    active: "lots", title: t("lots.title"), sub: `${t("lots.sub")} ${synth()}`,
    actions: `${search()}${btn("filled", t("lots.open_plan"), "account_tree")}`,
    body: `<div class="between"><div class="segf">${["f_all", "f_take", "f_clear", "f_refused", "f_far"].map((k, i) => `<span class="${i === 0 ? "on" : ""}">${t("lots." + k)}</span>`).join("")}</div><span class="src">${ic("sort")}${t("lots.sorted")}</span></div>
    <table><thead><tr><th>${t("lots.lot")}</th><th class="num">${t("lots.at_risk_units")}</th><th class="num">${t("lots.expires")}</th><th>${t("lots.treatment")}</th><th style="width:34%">${t("lots.why")}</th><th class="num">${t("lots.value")}</th></tr></thead><tbody>
    ${R.map(([it, b, sh, u, e, d, tr, to, w, v]) => `<tr><td><span class="nm">${item(it)}</span><span class="sub">${b} · ${shop(sh)}</span></td><td class="num">${u}</td><td class="num">${e}<span class="sub">${t("common.days_left", { n: d })}</span></td><td>${tr}<span class="sub" style="margin-top:6px">${to}</span></td><td class="s14">${t("lots." + w)}</td><td class="num strong">${rs(v)}</td></tr>`).join("")}
    <tr class="tot"><td>${t("lots.total")}</td><td class="num">56</td><td></td><td></td><td class="s13 muted">${t("lots.value_note")}</td><td class="num">${rs(5018)}</td></tr>
    </tbody></table>
    <div class="grid2 even">
      <div class="emptyb">${ic("event_upcoming")}<b>${t("lots.f_far")}</b><span class="s14 muted">${t("lots.far_empty")}</span></div>
      <div class="emptyb">${ic("policy")}<b>${t("lots.rules_title")}</b><span class="s14 muted">${t("lots.rules_body")}</span></div>
    </div>`,
  });
};

// Approvals
S.approvals = () => {
  const A = [
    ["kaur", "agent.a_kaur", "Mon 10:26", tag("warn", "schedule", t("common.waiting")), `${t("approvals.app")}<span class="sub">${t("approvals.remind_at")} ${sim()}</span>`, true],
    ["school", "agent.a_school2", "Mon 10:26", tag("ok", "check", t("common.approved")), `${t("approvals.app")}<span class="sub">Tue 9:12 · ${t("approvals.answered_after", { h: "22 h 46 min" })}</span>`],
    ["arora", "agent.a_arora", "10:03", tag("danger", "close", t("common.declined")), `${t("approvals.app")}<span class="sub">10:26</span>`],
    ["arora", "agent.a_arora2", "10:03", tag("ok", "check", t("common.approved")), `${t("approvals.app")}<span class="sub">10:26</span>`],
    ["sethi", "agent.a_sethi", "10:03", tag("ok", "check", t("common.approved")), `${t("approvals.app")}<span class="sub">10:24</span>`],
    ["bansal", "agent.a_bansal", "10:03", tag("tert", "adjust", t("common.only_n", { n: 3 })), `${t("approvals.app")}<span class="sub">10:21</span>`],
    ["bansal", "agent.a_bansal2", "10:03", tag("ok", "check", t("common.approved")), `${t("approvals.app")}<span class="sub">10:21</span>`],
    ["verma", "agent.a_verma", "10:03", tag("ok", "check", t("common.approved")), `${t("approvals.app")}<span class="sub">10:19</span>`],
    ["gill", "agent.a_gill", "10:03", tag("ok", "check", t("common.approved")), `${t("approvals.whatsapp")} ${sim()}<span class="sub">10:17</span>`],
    ["sharma", "agent.a_sharma", "10:03", tag("ok", "check", t("common.approved")), `${t("approvals.app")}<span class="sub">10:14</span>`],
    ["sharma", "agent.a_sharma2", "10:03", tag("ok", "check", t("common.approved")), `${t("approvals.app")}<span class="sub">10:14</span>`],
    ["school", "agent.a_school", "10:03", tag("ok", "check", t("common.approved")), `${t("approvals.app")}<span class="sub">10:09</span>`],
  ];
  return shell({
    active: "approvals", title: t("approvals.title"), sub: `${t("approvals.sub")} ${synth()}`,
    actions: `${search()}${btn("filled", t("approvals.remind_now"), "notifications")}`,
    body: `<div class="segf">${["open_c", "answered_c", "all_c"].map((k, i) => `<span class="${i === 2 ? "on" : ""}">${t("approvals." + k)}</span>`).join("")}</div>
    <div class="grid2" style="grid-template-columns:minmax(0,2.2fr) minmax(0,1fr)">
      <table><thead><tr><th>${t("approvals.shop")}</th><th>${t("approvals.asked")}</th><th class="num">${t("approvals.sent")}</th><th>${t("approvals.answer")}</th><th>${t("approvals.channel")}</th></tr></thead><tbody>
      ${A.map(([s, k, sent, ans, ch, hl]) => `<tr class="${hl ? "sel" : ""}"><td style="white-space:nowrap"><span class="nm">${shop(s)}</span></td><td class="s14">${t(k)}${hl ? `<div class="row" style="margin-top:8px">${btn("outlined sm", t("approvals.call"), "call")}</div>` : ""}</td><td class="num">${sent}</td><td>${ans}</td><td class="s14">${ch}</td></tr>`).join("")}
      </tbody></table>
      <div class="stack" style="gap:20px">
        <section class="panel"><div class="hd"><h2 class="pt">${t("approvals.wa_title")}</h2>${sim()}</div>
          <p class="s14 muted" style="margin:0">${t("approvals.wa_body")}</p>
          <div class="wa"><span class="s13 muted">${shop("kaur")} · Mon 12:26</span><div class="bubble">${t("approvals.wa_preview")}</div><div class="qr"><span>${t("approvals.qr_yes")}</span><span>${t("approvals.qr_some")}</span><span>${t("approvals.qr_no")}</span></div></div>
        </section>
        <section class="panel"><div class="hd"><h2 class="pt">${t("approvals.rules_title")}</h2></div><ul class="rules"><li>${t("approvals.rule1")}</li><li>${t("approvals.rule2")}</li><li>${t("approvals.rule3")}</li></ul></section>
      </div>
    </div>`,
  });
};

// Documents
S.documents = () => {
  const D = [
    ["CN-0412", "credit_note", "sharma", 2160, "draft", true],
    ["CN-0413", "credit_note", "verma", 741, "draft"],
    ["CB-0087", "clearance_bill", "sharma", 130, "draft"],
    ["INV-2291", "invoice", "sethi", 741, "draft"],
    ["INV-2292", "invoice", "school", 1440, "updated"],
    ["INV-2293", "invoice", "bansal", 800, "draft"],
    ["INV-2294", "invoice", "arora", 50, "draft"],
    ["BC-0031", "brand_claim", "sharma", 272, "draft"],
    ["CN-0414", "credit_note", "gill", 928, "waiting"],
  ];
  const st = { draft: `<span class="gate skip">${ic("edit_note")}${t("docs.st_draft")}</span>`, updated: tag("tert", "sync", t("docs.st_updated")), waiting: tag("warn", "schedule", t("docs.st_waiting")) };
  return shell({
    active: "documents", title: t("docs.title"), sub: `${t("docs.sub")} ${synth()}`,
    actions: `${search()}${btn("filled", t("docs.export"), "download")}`,
    body: `<div class="between"><div class="segf">${["d_all", "d_cn", "d_inv", "d_cb", "d_bc"].map((k, i) => `<span class="${i === 0 ? "on" : ""}">${t("docs." + k)}</span>`).join("")}</div><span class="row s14 muted">${ic("upload_file")}${t("docs.tally")} ${sim()}</span></div>
    <div class="grid2 even" style="grid-template-columns:minmax(0,1.2fr) minmax(0,1fr)">
      <table><thead><tr><th>${t("docs.no")}</th><th>${t("docs.type")}</th><th>${t("docs.party")}</th><th class="num">${t("docs.amount")}</th><th>${t("docs.status")}</th></tr></thead><tbody>
      ${D.map(([no, ty, p, a, s, sel]) => `<tr class="${sel ? "sel" : ""}"><td class="num" style="text-align:left"><span class="nm">${no}</span></td><td style="white-space:nowrap">${t("docs." + ty)}</td><td>${shop(p)}</td><td class="num">${rs(a)}</td><td>${st[s]}</td></tr>`).join("")}
      </tbody></table>
      <div class="doc">
        <span class="stamp">${tag("warn", "edit_note", t("common.draft"))}</span>
        <h3>${t("docs.cn_title")}</h3>
        <div class="parties"><span>${t("docs.cn_from")}</span><span>${t("docs.cn_to")}</span></div>
        <span class="s13 muted">${t("docs.cn_date")}</span>
        <table><thead><tr><th>${t("twin.item")}</th><th class="num">${t("twin.units")}</th><th class="num">${t("docs.rate")}</th><th class="num">${t("docs.amount")}</th></tr></thead><tbody>
          <tr><td>${t("docs.cn_line")}</td><td class="num">9</td><td class="num">₹240</td><td class="num">₹2,160</td></tr></tbody></table>
        <span class="s13 muted">${t("docs.cn_reason")}</span>
        <div class="tot"><span>${t("docs.cn_total")}</span><span>₹2,160</span></div>
        <span class="s13 muted">${t("docs.cn_gst")}</span>
        <span class="s13 muted">${t("docs.cn_sign")}</span>
        <div class="row">${btn("outlined sm", t("docs.download"), "picture_as_pdf")}</div>
      </div>
    </div>`,
  });
};

// Delivery
S.delivery = () => {
  const stops = [
    ["sharma", "pickup", `<span class="was">5</span>9 ${item("horlicks")}, 13 ${item("goodday")}`, "CN-0412, CB-0087", tag("ok", "check_circle", t("delivery.s_owner", { t: "9:31" })), t("delivery.count_ok"), ""],
    ["verma", "pickup", `19 ${item("dettol")}`, "CN-0413", tag("ok", "check_circle", t("delivery.s_owner", { t: "9:52" })), t("delivery.count_ok2"), ""],
    ["sethi", "drop", `19 ${item("dettol")}`, "INV-2291", tag("pri", "storefront", t("delivery.s_here")), t("delivery.waiting_owner"), "cur"],
    ["school", "drop", `<span class="was">2</span>6 ${item("horlicks")}`, "INV-2292", tag("tert", "sync", t("delivery.s_changed")), t("delivery.eta_n", { t: "10:21" }), "changed"],
    ["bansal", "drop", `3 ${item("horlicks")}, 8 ${item("goodday")}`, "INV-2293", tag("plain", "schedule", t("delivery.eta_n", { t: "10:34" })), "", ""],
    ["arora", "drop", `5 ${item("goodday")}`, "INV-2294", tag("plain", "schedule", t("delivery.eta_n", { t: "10:49" })), "", ""],
  ];
  return shell({
    active: "delivery", title: t("delivery.title"), sub: `${t("delivery.sub")} ${synth()}`,
    actions: `${btn("outlined", t("delivery.call_driver"), "call")}`,
    body: `<div class="statusbar">${ic("sync")}<span>${t("delivery.changed")}</span><span class="sp hide-m">${t("delivery.changed_by")}</span></div>
    <div class="grid2" style="grid-template-columns:minmax(0,1.45fr) minmax(0,1fr)">
      <table><thead><tr><th class="num" style="text-align:left">#</th><th>${t("delivery.stop")}</th><th>${t("delivery.items")}</th><th>${t("delivery.papers")}</th><th>${t("delivery.status")}</th></tr></thead><tbody>
      ${stops.map(([s, k, it, p, stt, note, cls], i) => `<tr class="${cls}"><td class="num" style="text-align:left"><b>${i + 1}</b></td><td><span class="nm">${shop(s)}</span><span class="sub">${ic(k === "pickup" ? "north" : "south")} ${t("delivery." + k)} · ${t("shop." + s + "_area")}</span></td><td class="s14 tnum">${it}</td><td class="s13 tnum">${p}</td><td>${stt}${note ? `<span class="sub" style="margin-top:4px">${note}</span>` : ""}</td></tr>`).join("")}
      </tbody></table>
      <div class="stack" style="gap:20px">
        <section class="panel"><div class="hd"><div><h2 class="pt">${t("delivery.progress", { done: 2, of: 6 })}</h2><p class="ps">${t("delivery.eta")}</p></div>${tag("pri", "radio_button_checked", t("common.live"))}</div>
          ${dmap({ W: 520, H: 360, mode: "route", done: [0, 1, 2], cur: 3, changed: [4], van: [1.1, 3.6] })}
          <span class="src">${ic("location_on")}${t("delivery.location_on")}</span>
        </section>
        <section class="panel"><span class="row s14">${ic("event", "muted")}${t("delivery.thursday")}</span></section>
      </div>
    </div>`,
  });
};

// What-if
function slider(label, val, pct, scale) {
  return `<div class="slider"><div class="between"><span class="strong">${label}</span><span class="val">${val}</span></div><div class="tr"><span class="bg"></span><span class="fg" style="width:${pct}%"></span><span class="th" style="left:${pct}%"></span></div><div class="sc">${scale.map((x) => `<span>${x}</span>`).join("")}</div></div>`;
}
S.whatif = () => shell({
  active: "whatif", title: t("whatif.title"), sub: `${t("whatif.sub")} ${synth()} ${tag("sim", "", t("common.indicative"))}`,
  actions: `${btn("outlined", t("whatif.reset"), "restart_alt")}${btn("filled", t("whatif.apply"), "play_arrow")}`,
  body: `<div class="grid2" style="grid-template-columns:minmax(0,1fr) minmax(0,1.5fr)">
    <section class="panel" style="gap:24px">
      ${slider(t("whatif.demand"), "−30%", 20, ["−50%", "0", "+50%"])}
      ${slider(t("whatif.delay"), t("whatif.days", { n: 0 }), 0, ["0", "3", "7"])}
      <div class="slider"><span class="strong">${t("whatif.closed")}</span><div class="chipsel"><span>${t("whatif.none")}</span><span class="on">${shop("kaur")}</span><span>${shop("bansal")}</span><span>${shop("sethi")}</span></div></div>
      <p class="s13 muted" style="margin:0">${t("whatif.note")}</p>
    </section>
    <section class="panel">
      <div class="hd"><h2 class="pt">${t("whatif.result_title")}</h2>${synth()}</div>
      <div class="cmp"><div class="bad"><span class="s14 muted">${t("whatif.nothing")}</span><span class="big">${rs(5125)}</span><span class="s14">60 ${t("whatif.units_l")}</span></div><div class="good"><span class="s14 muted">${t("whatif.with_plan")}</span><span class="big">${rs(2164)}</span><span class="s14">22 ${t("whatif.units_l")}</span></div></div>
      <p class="s14" style="margin:0">${t("whatif.changed_line")}</p>
      <h3 class="s14 strong" style="margin:8px 0 0">${t("whatif.by_item")}</h3>
      <div class="hbars">${[["horlicks", 2160, 0], ["bournvita", 1624, 1624], ["dettol", 780, 234], ["bread", 306, 306], ["goodday", 255, 0]].map(([it, a, b]) => `<div class="hb"><span>${item(it)}</span><span class="tk"><i class="a" style="width:${(a / 2160) * 100}%"></i><i class="b" style="width:${Math.max(0.5, (b / 2160) * 100)}%"></i></span><span class="vv">${rs(a)}<br>${rs(b)}</span></div>`).join("")}</div>
      <div class="legend"><span class="li2"><i style="display:inline-block;width:14px;height:10px;border-radius:2px;background:var(--sb-chart-3)"></i>${t("whatif.nothing")}</span><span class="li2"><i style="display:inline-block;width:14px;height:10px;border-radius:2px;background:var(--sb-chart-1)"></i>${t("whatif.with_plan")}</span><span class="li2">${t("whatif.bread_note")}</span></div>
    </section>
  </div>`,
});

// Impact and evals
S.impact = () => shell({
  active: "impact", title: t("impact.title"), sub: t("impact.sub"),
  actions: `${btn("outlined", t("impact.export"), "download")}`,
  body: `<section class="panel"><div class="hd"><h2 class="pt">${t("impact.s_route")}</h2>${synth()}</div><p class="s14" style="margin:0">${t("impact.route_line")}</p></section>
  <div class="grid2 even">
    <section class="panel">
      <div class="hd"><h2 class="pt">${t("impact.s_capture")}</h2>${synth()}</div>
      <span class="src">${ic("description")}${t("impact.s_capture_src")}</span>
      <div class="vsrow"><div><span>${t("impact.silent")} · ${t("impact.no_check")}</span><b>56</b><span>${t("impact.of_n", { n: 224 })}</span></div><div class="good"><span>${t("impact.silent")} · ${t("impact.with_check")}</span><b>1</b><span>${t("impact.of_n", { n: 224 })} · ${t("impact.flagged_n", { n: 22 })}</span></div></div>
      <div class="grid3" style="gap:12px">
        <div class="metric"><span class="mv">0.941</span><span class="ml">${t("impact.f1")}</span></div>
        <div class="metric" style="border-top:0"><span class="mv">0.996</span><span class="ml">${t("impact.precision")}</span></div>
        <div class="metric" style="border-top:0"><span class="mv">0.891</span><span class="ml">${t("impact.recall")}</span></div>
      </div>
      <p class="s13 muted" style="margin:0">${t("impact.capture_note")}</p>
    </section>
    <section class="panel">
      <div class="hd"><h2 class="pt">${t("impact.s_back")}</h2>${synth()}</div>
      <span class="src">${ic("description")}${t("impact.s_back_src")}</span>
      <div class="vsrow"><div><span>${t("impact.expired_value")} · ${t("impact.baseline")}</span><b>${rs(3294)}</b></div><div class="good"><span>${t("impact.expired_value")} · ${t("impact.stockbridge")}</span><b>${rs(562)}</b><span>${t("impact.pct", { n: "82.9" })}</span></div></div>
      <table><tbody>
        <tr><td>${t("impact.lost_sales")}</td><td class="num">${rs(12611)} → ${rs(11823)}</td><td class="num">−6.2%</td></tr>
        <tr><td>${t("impact.moves")}</td><td class="num">0 → 94</td><td></td></tr>
        <tr><td>${t("impact.requests")}</td><td class="num">0 → 188</td><td></td></tr>
        <tr><td>${t("impact.claims")}</td><td class="num">0 → 7</td><td></td></tr>
      </tbody></table>
      <p class="s13 muted" style="margin:0">${t("impact.back_note")}</p>
    </section>
  </div>
  <div class="grid2 even">
    <section class="panel"><div class="hd"><h2 class="pt">${t("impact.s_speech")}</h2>${tag("line", "mic", t("impact.team_clips"))}</div>
      <div class="pend"><span class="row"><b>${t("impact.pending")}</b></span><span>${t("impact.speech_empty")}</span><span class="row">${["f1", "silent", "n_clips"].map((k) => tag("line", "", t("impact.slot_" + k))).join("")}</span></div></section>
    <section class="panel"><div class="hd"><h2 class="pt">${t("impact.s_latency")}</h2>${tag("line", "timer", t("common.measured"))}</div>
      <div class="pend"><span class="row"><b>${t("impact.pending")}</b></span><span>${t("impact.latency_empty")}</span></div></section>
  </div>`,
});

// Settings
S.settings = () => {
  const P = [["p_return", "p_return_d", t("settings.days_v", { n: 30 })], ["p_minsell", "p_minsell_d", t("settings.days_v", { n: 7 })], ["p_clear", "p_clear_d", t("settings.pct_v", { n: 50 })], ["p_horizon", "p_horizon_d", t("settings.days_v", { n: 90 })], ["p_ask", "p_ask_d", t("settings.hours_v", { n: 2 })]];
  const C = [["sharma", "24 Nov", "24 Nov", "c_owner"], ["bansal", "", "25 Nov", "c_owner"], ["school", "26 Nov", "26 Nov", "c_helper"], ["gill", "", "25 Nov", "c_owner"], ["arora", "25 Nov", "25 Nov", "c_owner"], ["verma", "24 Nov", "24 Nov", "c_owner"], ["sethi", "26 Nov", "26 Nov", "c_helper"], ["kaur", "", "", "c_helper"]];
  const on = (d) => d ? tag("ok", "check", t("settings.c_on", { d })) : tag("plain", "do_not_disturb_on", t("settings.c_off"));
  return shell({
    active: "settings", title: t("settings.title"), sub: t("settings.sub"),
    actions: btn("filled", t("settings.save"), "save"),
    body: `<div class="grid2" style="grid-template-columns:minmax(0,1fr) minmax(0,1.5fr)">
      <div class="stack" style="gap:20px">
        <section class="panel"><div class="hd"><h2 class="pt">${t("settings.s_policy")}</h2></div>
          <div>${P.map(([a, b, v]) => `<div class="prow"><b>${t("settings." + a)}</b><span class="d">${t("settings." + b)}</span><span class="fld">${v}${ic("edit")}</span></div>`).join("")}</div>
        </section>
        <section class="panel"><div class="hd"><h2 class="pt">${t("settings.s_users")}</h2></div>
          <table><tbody>${[["Rakesh Gupta", "u_owner", "u_owner_d"], ["Manpreet Singh", "u_staff", "u_staff_d"], ["Simran Kaur", "u_helper", "u_helper_d"]].map(([n, r, d]) => `<tr><td><span class="nm">${n}</span><span class="sub">${t("settings." + d)}</span></td><td>${tag("plain", "", t("settings." + r))}</td></tr>`).join("")}</tbody></table>
          <p class="s13 muted" style="margin:0">${t("settings.u_note")}</p>
        </section>
      </div>
      <section class="panel flush"><div class="hd"><h2 class="pt">${t("settings.s_consent")}</h2></div>
        <table><thead><tr><th>${t("settings.c_shop")}</th><th>${t("settings.c_mic")}</th><th>${t("settings.c_notif")}</th><th>${t("settings.c_by")}</th></tr></thead><tbody>
        ${C.map(([s, m, n, by]) => `<tr><td><span class="nm">${shop(s)}</span>${m ? "" : `<span class="sub">${t("settings.c_manual")}</span>`}</td><td>${on(m)}</td><td>${on(n)}</td><td class="s14">${t("settings." + by)}</td></tr>`).join("")}
        </tbody></table>
        <p class="s13 muted" style="margin:0;padding:14px 20px">${ic("lock")} ${t("settings.c_note")}</p>
      </section>
    </div>`,
  });
};

// States board: empty, loading, error, stale, toast, fallback, running; motion choreography.
S.states = () => shell({
  active: "lots", title: t("states.title"), sub: t("states.sub"),
  body: `<div class="grid2 even">
    <section class="panel"><div class="hd"><h2 class="pt">${t("states.h_empty")}</h2></div><div class="emptyb">${ic("inventory")}<b>${t("states.empty_title")}</b><span class="s14 muted">${t("states.empty_body")}</span>${btn("outlined sm", t("nav.twin"), "grid_view")}</div></section>
    <section class="panel flush"><div class="hd"><div class="row"><span class="loadsq" aria-hidden="true"></span><h2 class="pt">${t("states.loading")}</h2></div></div>${[1, 2, 3, 4].map(() => `<div class="skrow"><span class="sk"></span><span class="sk"></span><span class="sk"></span><span class="sk"></span></div>`).join("")}</section>
    <section class="panel"><div class="hd"><h2 class="pt">${t("states.h_error")}</h2></div>
      <div class="alert">${ic("cloud_off")}<b>${t("states.error_title")}</b><p>${t("states.error_body")}</p>${btn("outlined sm", t("states.retry"), "refresh")}</div>
      <div class="alert warn">${ic("sync_problem")}<b>${t("states.stale")}</b><p>${t("states.stale_body")}</p></div>
    </section>
    <section class="panel"><div class="hd"><h2 class="pt">${t("states.h_success")}</h2></div>
      <div><span class="toast">${ic("check_circle")}${t("states.toast")}<b>${t("states.toast_view")}</b></span></div>
      <div class="statusbar">${ic("sync")}<span>${t("states.run_running")}</span><span class="lbar"></span></div>
    </section>
    <section class="panel"><div class="hd"><h2 class="pt">${t("states.h_fallback")}</h2></div>
      <div class="tl">${tstep(["plan", "part", "alt_route", "s_fallback", "10:02"])}</div>
      <p class="s13 muted" style="margin:0">${t("states.fallback_note")}</p>
    </section>
    <section class="panel"><div class="hd"><h2 class="pt">${t("states.h_motion")}</h2>${tag("line", "motion_photos_on", t("states.reduced"))}</div>
      <table><thead><tr><th>${t("states.m_what")}</th><th>${t("states.m_how")}</th><th>${t("states.m_reduced")}</th></tr></thead><tbody>
      ${["count", "reorder", "reflow", "answer", "trace", "replan_route"].map((k) => `<tr><td class="strong">${t("states.m_" + k)}</td><td class="s13">${t("states.m_" + k + "_how")}</td><td class="s13">${t("states.m_fade")}</td></tr>`).join("")}
      </tbody></table>
    </section>
  </div>`,
});

window.SCREENS = S;

function render() {
  const q = new URLSearchParams(location.search);
  const mode = q.get("mode") === "dark" ? "dark" : "light";
  document.documentElement.className = mode;
  LANG = q.get("lang") || "en";
  document.documentElement.lang = LANG;
  const id = q.get("screen") || "overview";
  document.body.innerHTML = S[id]();
  document.title = "Stockbridge dashboard: " + id;
  if (MISSING.size) console.warn("missing strings", [...MISSING].join(", "));
  document.body.dataset.missing = [...MISSING].join(" ");
}
if (document.readyState === "loading") addEventListener("DOMContentLoaded", render); else render();
