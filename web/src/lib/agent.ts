/**
 * Pure views over one agent cycle (GET /v1/agent-cycles/{id}) for the route book, approvals and the day book
 * (prompt 28). Nothing here invents a number: every figure is read or summed from the cycle. Unit-tested in
 * agent.test.ts.
 */
import type { AgentCycleDetail, MoveOut, RequestOut, TraceLine } from "@/lib/api/types";

/** The rubber stamp an owner's answer leaves (design v2: Yes, Only N, Waiting, Refused). */
export type StampKind = "yes" | "only" | "waiting" | "refused" | "no_answer" | "withdrawn" | "carried";
export type Stamp = { kind: StampKind; qty?: number; simulated?: boolean };

/** The treatment the agent chose for an at-risk lot (twin.at_risk `mode`). */
export type Treatment = "take_back" | "clearance" | "claim" | "expired";

/** The cycle's `at_risk` rows (twin.at_risk, typed loosely by the API). */
export type RiskRow = {
  lot_id: string;
  shop_id: string;
  item_id: string;
  batch: string;
  qty: number;
  unsold: number;
  days_to_expiry: number;
  value_at_risk: number; // rupees
  mode: Treatment;
};

/** Moves that both owners approved (service.LIVE_MOVES). */
export const LIVE_MOVES = new Set(["approved", "picked_up", "delivered"]);

export function riskRows(cycle: AgentCycleDetail): RiskRow[] {
  return (cycle.at_risk as unknown as RiskRow[]).filter((r) => r && typeof r.lot_id === "string");
}

/** request_id → the trace lines about it (ask, remind, fallback, answers), in the order they were written. */
function linesByRequest(trace: TraceLine[]): Map<string, TraceLine[]> {
  const out = new Map<string, TraceLine[]>();
  for (const t of trace) {
    const id = (t.data as { request_id?: unknown } | undefined)?.request_id;
    if (typeof id !== "string") continue;
    out.set(id, [...(out.get(id) ?? []), t]);
  }
  return out;
}

/**
 * Was this request put to its owner? A give the agent carried into a later round has no answer of its own (it reused
 * an earlier yes); without a trace (the accountant) that is the only sign.
 */
function wasAsked(cycle: AgentCycleDetail, r: RequestOut, ls: TraceLine[]): boolean {
  if (r.kind === "give" && r.status === "accepted" && !r.answered_at) return false;
  return cycle.trace.length === 0 || ls.some((t) => t.step === "ask");
}

/** The stamp for one request. `asked` false means the agent reused an earlier yes and did not ask again. */
export function stampFor(r: RequestOut, opts: { asked?: boolean } = {}): Stamp {
  const simulated = r.simulated || undefined;
  switch (r.status) {
    case "pending":
      return { kind: "waiting" };
    case "accepted":
      return opts.asked === false ? { kind: "carried", simulated } : { kind: "yes", simulated };
    case "partial":
      return { kind: "only", qty: r.accepted_qty ?? undefined, simulated };
    case "declined":
      return { kind: "refused", simulated };
    case "expired":
      return { kind: "no_answer" };
    default:
      return { kind: "withdrawn" }; // cancelled: the holder said no, the offer changed, or it was superseded
  }
}

export type Fold = {
  moveId: string;
  round: number;
  toShopId: string;
  planned: number;
  approved: number;
  status: string;
  stamp: Stamp;
  /** The quantity to show: what was approved once the move is live, else what was planned. */
  qty: number;
};

export type LotStatus = "stamped" | "waiting" | "claim" | "unplaced" | "planning";

export type BookLot = {
  lotId: string;
  itemId: string;
  itemLabel: string | null;
  batch: string;
  holderId: string;
  treatment: Treatment;
  unsold: number;
  daysToExpiry: number;
  valuePaise: number;
  give: Stamp | null;
  folds: Fold[];
  /** Units on approved moves. */
  placed: number;
  waitingOwners: number;
  claimDocumentId: string | null;
  status: LotStatus;
};

/**
 * The route book: one entry per at-risk lot of the cycle, with its folds (one per move, every round, in order)
 * and the stamps. Refused lots (claim, expired) have no folds and carry the claim draft's id from the trace.
 */
export function buildBook(cycle: AgentCycleDetail): BookLot[] {
  const rounds = new Map(cycle.proposals.map((p) => [p.id, p.round]));
  const lines = linesByRequest(cycle.trace);
  // Without a trace (the accountant), every request counts as asked.
  const asked = (r: RequestOut) => wasAsked(cycle, r, lines.get(r.id) ?? []);
  // A holder's smaller yes supersedes a take with a new one on the same move: the newest live one wins.
  const takeFor = new Map<string, RequestOut>();
  for (const r of [...cycle.requests].sort((a, b) => a.created_at.localeCompare(b.created_at) || a.id.localeCompare(b.id))) {
    if (r.kind !== "take" || !r.move_id) continue;
    if (r.cancel_reason === "superseded" && takeFor.has(r.move_id)) continue;
    takeFor.set(r.move_id, r);
  }
  const claimDoc = new Map<string, string>();
  for (const t of cycle.trace) {
    const d = t.data as { lot_id?: unknown; document_id?: unknown } | undefined;
    if (t.step === "refuse" && typeof d?.lot_id === "string" && typeof d.document_id === "string") {
      claimDoc.set(d.lot_id, d.document_id);
    }
  }

  return riskRows(cycle).map((risk) => {
    const moves = cycle.moves
      .filter((m) => m.lot_id === risk.lot_id)
      .map((m) => ({ m, round: rounds.get(m.proposal_id) ?? 1 }))
      .sort((a, b) => a.round - b.round || a.m.id.localeCompare(b.m.id));
    const folds: Fold[] = moves.map(({ m, round }) => {
      const take = takeFor.get(m.id);
      const live = LIVE_MOVES.has(m.status);
      return {
        moveId: m.id,
        round,
        toShopId: m.to_shop_id,
        planned: m.planned_qty,
        approved: m.approved_qty,
        status: m.status,
        stamp: take ? stampFor(take) : { kind: "waiting" },
        qty: live ? m.approved_qty : m.planned_qty,
      };
    });
    const gives = cycle.requests
      .filter((r) => r.kind === "give" && r.lot_id === risk.lot_id)
      .sort((a, b) => (rounds.get(a.proposal_id) ?? 0) - (rounds.get(b.proposal_id) ?? 0));
    const lastGive = gives.at(-1);
    // The holder's stamp: their latest real question (a carried "not asked again" row only repeats an earlier yes;
    // a withdrawn round-one give gives way to the round that asked again).
    const firstAsked = [...gives].reverse().find((g) => asked(g)) ?? lastGive;
    const give = firstAsked ? stampFor(firstAsked, { asked: asked(firstAsked) }) : null;
    const pendingOwners = new Set(
      cycle.requests.filter((r) => r.lot_id === risk.lot_id && r.status === "pending").map((r) => r.shop_id),
    );
    const placed = folds.filter((f) => LIVE_MOVES.has(f.status)).reduce((n, f) => n + f.approved, 0);
    const refused = risk.mode === "claim" || risk.mode === "expired";
    const status: LotStatus = refused
      ? "claim"
      : pendingOwners.size > 0
        ? "waiting"
        : folds.length === 0
          ? cycle.status === "done" || cycle.status === "failed"
            ? "unplaced"
            : "planning"
          : placed >= risk.unsold
            ? "stamped"
            : "unplaced";
    const label = (lastGive?.message_params as { item?: unknown } | undefined)?.item;
    return {
      lotId: risk.lot_id,
      itemId: risk.item_id,
      itemLabel: typeof label === "string" ? label : null,
      batch: risk.batch,
      holderId: risk.shop_id,
      treatment: risk.mode,
      unsold: risk.unsold,
      daysToExpiry: risk.days_to_expiry,
      valuePaise: risk.value_at_risk * 100,
      give: refused ? null : give,
      folds,
      placed,
      waitingOwners: pendingOwners.size,
      claimDocumentId: claimDoc.get(risk.lot_id) ?? null,
      status,
    };
  });
}

/**
 * The book's ledger totals, all in paise:
 * - approved: moves both owners said yes to, at our transfer price;
 * - planned: moves still waiting for an answer, at our transfer price;
 * - approvedCost / plannedCost: the same units at their cost (the what-if page values stock at cost, so the two
 *   pages agree once every yes is in). Cost per unit is the lot's value at risk over its unsold units;
 * - claim: stock going to brand claims, at cost.
 */
export function bookTotals(cycle: AgentCycleDetail): {
  approvedPaise: number;
  approvedCostPaise: number;
  plannedPaise: number;
  plannedCostPaise: number;
  claimPaise: number;
} {
  const rows = riskRows(cycle);
  const unitCost = new Map(rows.filter((r) => r.unsold > 0).map((r) => [r.lot_id, (r.value_at_risk * 100) / r.unsold]));
  const cost = (m: MoveOut, qty: number) => Math.round(qty * (unitCost.get(m.lot_id) ?? 0));
  const live = cycle.moves.filter((m: MoveOut) => LIVE_MOVES.has(m.status));
  const proposed = cycle.moves.filter((m: MoveOut) => m.status === "proposed");
  const approvedPaise = live.reduce((n, m) => n + m.approved_qty * m.unit_price_paise, 0);
  const approvedCostPaise = live.reduce((n, m) => n + cost(m, m.approved_qty), 0);
  const plannedPaise = proposed.reduce((n, m) => n + m.planned_qty * m.unit_price_paise, 0);
  const plannedCostPaise = proposed.reduce((n, m) => n + cost(m, m.planned_qty), 0);
  const claimPaise = rows
    .filter((r) => r.mode === "claim" || r.mode === "expired")
    .reduce((n, r) => n + r.value_at_risk * 100, 0);
  return { approvedPaise, approvedCostPaise, plannedPaise, plannedCostPaise, claimPaise };
}

export type RoundRow = {
  round: number;
  at: string | null;
  solveMs: number;
  solver: string;
  moves: number;
  asked: number;
  declined: number;
  partial: number;
  /** Lots whose holder already said yes, so the agent did not ask again this round. */
  carried: number;
  /** The noes and smaller yeses (answers to the round before) that made the agent plan this round. */
  triggers: number;
};

/** "How the plan changed": one row per planning round, from the proposals and the trace. */
export function roundRows(cycle: AgentCycleDetail): RoundRow[] {
  return [...cycle.proposals]
    .sort((a, b) => a.round - b.round)
    .map((p) => {
      const inRound = cycle.trace.filter((t) => t.round === p.round);
      const plan = inRound.find((t) => t.step === "plan");
      const carriedLots = new Set(
        inRound
          .filter((t) => t.step === "memory" && p.round > 1)
          .map((t) => (t.data as { lot_id?: unknown } | undefined)?.lot_id)
          .filter((x): x is string => typeof x === "string"),
      );
      return {
        round: p.round,
        at: plan?.at ?? null,
        solveMs: p.solve_ms,
        solver: p.solver,
        moves: cycle.moves.filter((m) => m.proposal_id === p.id).length,
        asked: new Set(
          inRound
            .filter((t) => t.step === "ask")
            .map((t) => (t.data as { shop_id?: unknown } | undefined)?.shop_id)
            .filter((x): x is string => typeof x === "string"),
        ).size,
        declined: inRound.filter((t) => t.step === "decline").length,
        partial: inRound.filter((t) => t.step === "partial").length,
        carried: carriedLots.size,
        triggers: cycle.trace.filter(
          (t) => t.round === p.round - 1 && (t.step === "decline" || t.step === "partial" || t.step === "expire"),
        ).length,
      };
    });
}

/** Owners who already said yes and were not asked again in a later round (distinct lots). */
export function notAskedAgain(cycle: AgentCycleDetail): number {
  return roundRows(cycle).reduce((n, r) => n + r.carried, 0);
}

export type ApprovalRow = {
  id: string;
  round: number;
  shopId: string;
  kind: "give" | "take";
  item: string | null;
  qty: number;
  /** A take for more: units this shop already agreed to take of the item earlier in the run (not asked again). */
  alreadyAgreed: number;
  stamp: Stamp;
  askedAt: string;
  answeredAt: string | null;
  asked: boolean;
  whatsapp: boolean;
  reminders: number;
  simulated: boolean;
};

/** A give or take offer. A failed stop's new-van-day question (`reschedule`, task c3) is not one. */
export function isOffer(r: RequestOut): r is RequestOut & { kind: "give" | "take" } {
  return r.kind === "give" || r.kind === "take";
}

/** Who was asked, how, whether reminded, and what they said (from the request records; the trace adds counts). */
export function approvalRows(cycle: AgentCycleDetail): ApprovalRow[] {
  const rounds = new Map(cycle.proposals.map((p) => [p.id, p.round]));
  const lines = linesByRequest(cycle.trace);
  return cycle.requests
    .filter(isOffer)
    .map((r) => {
      const ls = lines.get(r.id) ?? [];
      const asked = wasAsked(cycle, r, ls);
      const { item, already_agreed: already } = r.message_params as { item?: unknown; already_agreed?: unknown };
      const reminders = ls.filter((t) => t.step === "remind").length;
      return {
        id: r.id,
        round: rounds.get(r.proposal_id) ?? 1,
        shopId: r.shop_id,
        kind: r.kind,
        item: typeof item === "string" ? item : null,
        qty: r.qty,
        alreadyAgreed: r.kind === "take" && typeof already === "number" && already > 0 ? already : 0,
        stamp: stampFor(r, { asked }),
        askedAt: r.created_at,
        answeredAt: r.answered_at ?? null,
        asked,
        whatsapp: !!r.whatsapp_at || ls.some((t) => t.step === "fallback"),
        reminders: Math.max(reminders, r.reminded_at ? 1 : 0),
        simulated: !!r.simulated,
      };
    })
    .sort((a, b) => a.round - b.round || a.askedAt.localeCompare(b.askedAt) || a.id.localeCompare(b.id));
}

/** The day book's families: what a judge reads (prompt 28 item 3), mapped from the backend's step names. */
export const FAMILIES = ["detect", "refuse", "plan", "ask", "answer", "remember", "replan", "commit", "route"] as const;
export type Family = (typeof FAMILIES)[number];

const FAMILY_OF: Record<string, Family> = {
  detect: "detect",
  refuse: "refuse",
  plan: "plan",
  ask: "ask",
  remind: "ask",
  fallback: "ask",
  approve: "answer",
  partial: "answer",
  decline: "answer",
  expire: "answer",
  memory: "remember",
  replan: "replan",
  recover: "replan",
  commit: "commit",
  done: "commit",
  route: "route",
  deliver: "route", // a stop the owner confirmed
  explain: "ask", // an owner's question about an offer
};

export function familyOf(step: string): Family | null {
  return FAMILY_OF[step] ?? null;
}

export type TraceGroup = { round: number | null; lines: (TraceLine & { index: number })[] };

/**
 * Trace lines in the order the agent wrote them, grouped under each round. A line without a round (route, done)
 * belongs to the round before it; lines before any round (a recovery) form their own group.
 */
export function traceGroups(trace: TraceLine[]): TraceGroup[] {
  const groups: TraceGroup[] = [];
  let current: number | null = null;
  trace.forEach((t, index) => {
    if (typeof t.round === "number") current = t.round;
    const last = groups.at(-1);
    if (last && last.round === current) last.lines.push({ ...t, index });
    else groups.push({ round: current, lines: [{ ...t, index }] });
  });
  return groups;
}

export type TraceLineIn = TraceGroup["lines"][number];
export type TraceItem = { kind: "line"; line: TraceLineIn } | { kind: "run"; family: Family; lines: TraceLineIn[] };

/** Runs at least this long fold into one line that expands (task 33c, D13): 9 "Asked" lines read as one. */
export const RUN_MIN = 3;

/**
 * A round's lines with each run of {@link RUN_MIN} or more consecutive lines of the same family folded into one
 * item. Nothing is dropped: a run keeps every line, in order, for when it is expanded.
 */
export function collapseRuns(lines: TraceLineIn[]): TraceItem[] {
  const out: TraceItem[] = [];
  let i = 0;
  while (i < lines.length) {
    const family = familyOf(lines[i].step);
    let j = i + 1;
    while (family && j < lines.length && familyOf(lines[j].step) === family) j++;
    if (family && j - i >= RUN_MIN) out.push({ kind: "run", family, lines: lines.slice(i, j) });
    else for (const line of lines.slice(i, j)) out.push({ kind: "line", line });
    i = j;
  }
  return out;
}

/** The trace has lines the demo faked: a WhatsApp message or an answer given from the dashboard's demo panel. */
export function traceHasSimulated(trace: TraceLine[]): boolean {
  return trace.some((l) => {
    const d = (l.data ?? {}) as { simulated?: unknown; simulated_channel?: unknown };
    return l.step === "fallback" || d.simulated === true || typeof d.simulated_channel === "string";
  });
}

/** A cycle that has not finished: the run button waits, the book shows progress. */
export const BUSY = new Set(["pending", "running", "waiting_answers"]);
