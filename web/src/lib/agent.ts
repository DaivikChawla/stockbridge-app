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
const ANSWER_STEPS = new Set(["approve", "partial", "decline", "expire"]);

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

/** Requests answered through the dashboard's Simulated panel (the trace marks them). */
export function simulatedRequests(trace: TraceLine[]): Set<string> {
  const out = new Set<string>();
  for (const t of trace) {
    const d = t.data as { request_id?: unknown; simulated?: unknown } | undefined;
    if (d?.simulated === true && typeof d.request_id === "string") out.add(d.request_id);
  }
  return out;
}

/** The stamp for one request. `asked` false means the agent reused an earlier yes and did not ask again. */
export function stampFor(r: RequestOut, opts: { asked?: boolean; simulated?: boolean } = {}): Stamp {
  const simulated = opts.simulated || undefined;
  switch (r.status) {
    case "pending":
      return { kind: "waiting" };
    case "accepted":
      return opts.asked === false ? { kind: "carried" } : { kind: "yes", simulated };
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
  const sim = simulatedRequests(cycle.trace);
  const asked = (r: RequestOut) => (lines.get(r.id) ?? []).some((t) => t.step === "ask");
  const takeFor = new Map<string, RequestOut>();
  for (const r of cycle.requests) if (r.kind === "take" && r.move_id) takeFor.set(r.move_id, r);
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
        stamp: take ? stampFor(take, { simulated: sim.has(take.id) }) : { kind: "waiting" },
        qty: live ? m.approved_qty : m.planned_qty,
      };
    });
    const gives = cycle.requests
      .filter((r) => r.kind === "give" && r.lot_id === risk.lot_id)
      .sort((a, b) => (rounds.get(a.proposal_id) ?? 0) - (rounds.get(b.proposal_id) ?? 0));
    const lastGive = gives.at(-1);
    // The holder's stamp: the first real answer stays on the carton; a later "not asked again" row only carries it.
    const firstAsked = gives.find((g) => asked(g) && g.status !== "pending") ?? lastGive;
    const give = firstAsked ? stampFor(firstAsked, { asked: asked(firstAsked), simulated: sim.has(firstAsked.id) }) : null;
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
          ? "planning"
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

/** The book's two ledger totals: value on approved moves (at our price) and value going to brand claims. */
export function bookTotals(cycle: AgentCycleDetail): { approvedPaise: number; claimPaise: number } {
  const approvedPaise = cycle.moves
    .filter((m: MoveOut) => LIVE_MOVES.has(m.status))
    .reduce((n, m) => n + m.approved_qty * m.unit_price_paise, 0);
  const claimPaise = riskRows(cycle)
    .filter((r) => r.mode === "claim" || r.mode === "expired")
    .reduce((n, r) => n + r.value_at_risk * 100, 0);
  return { approvedPaise, claimPaise };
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
        asked: inRound.filter((t) => t.step === "ask").length,
        declined: inRound.filter((t) => t.step === "decline").length,
        partial: inRound.filter((t) => t.step === "partial").length,
        carried: carriedLots.size,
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
  stamp: Stamp;
  askedAt: string;
  answeredAt: string | null;
  asked: boolean;
  whatsapp: boolean;
  reminders: number;
  simulated: boolean;
};

/** Who was asked, how, how often reminded, and what they said (requests plus their trace lines). */
export function approvalRows(cycle: AgentCycleDetail): ApprovalRow[] {
  const rounds = new Map(cycle.proposals.map((p) => [p.id, p.round]));
  const lines = linesByRequest(cycle.trace);
  const sim = simulatedRequests(cycle.trace);
  return [...cycle.requests]
    .map((r) => {
      const ls = lines.get(r.id) ?? [];
      const asked = ls.some((t) => t.step === "ask") || cycle.trace.length === 0;
      const answerLine = ls.find((t) => ANSWER_STEPS.has(t.step));
      const item = (r.message_params as { item?: unknown }).item;
      return {
        id: r.id,
        round: rounds.get(r.proposal_id) ?? 1,
        shopId: r.shop_id,
        kind: r.kind,
        item: typeof item === "string" ? item : null,
        qty: r.qty,
        stamp: stampFor(r, { asked, simulated: sim.has(r.id) }),
        askedAt: r.created_at,
        answeredAt: r.answered_at ?? (r.status === "expired" ? (answerLine?.at ?? null) : null),
        asked,
        whatsapp: ls.some((t) => t.step === "fallback"),
        reminders: ls.filter((t) => t.step === "remind").length,
        simulated: sim.has(r.id),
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

/** A cycle that has not finished: the run button waits, the book shows progress. */
export const BUSY = new Set(["pending", "running", "waiting_answers"]);
