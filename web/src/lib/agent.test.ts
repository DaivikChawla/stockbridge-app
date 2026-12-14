import { describe, expect, it } from "vitest";

import type { AgentCycleDetail } from "@/lib/api/types";

import asking from "./__fixtures__/cycle-asking.json";
import done from "./__fixtures__/cycle-done.json";
import waiting from "./__fixtures__/cycle-waiting.json";
import {
  approvalRows,
  bookTotals,
  riskRows,
  buildBook,
  familyOf,
  FAMILIES,
  notAskedAgain,
  roundRows,
  stampFor,
  traceGroups,
  collapseRuns,
  traceHasSimulated,
} from "./agent";

// Real cycles from the seeded demo route (synthetic), captured from a local API with simulated answers.
const ASKING = asking as unknown as AgentCycleDetail;
const WAITING = waiting as unknown as AgentCycleDetail;
const DONE = done as unknown as AgentCycleDetail;

const lot = (c: AgentCycleDetail, item: string) => buildBook(c).find((l) => l.itemId === item)!;

describe("buildBook", () => {
  it("has one entry per at-risk lot, refused lots included", () => {
    const book = buildBook(DONE);
    expect(book.map((l) => l.itemId)).toEqual(["horlicks_500", "bournvita_500", "dettol_75", "bread_400", "goodday_20"]);
    const bread = lot(DONE, "bread_400");
    expect(bread.status).toBe("claim");
    expect(bread.folds).toEqual([]);
    expect(bread.claimDocumentId).toMatch(/[0-9a-f-]{36}/);
    expect(bread.give).toBeNull();
  });

  it("keeps every round's folds in order, with the struck plan and the Only N stamp", () => {
    const h = lot(DONE, "horlicks_500");
    expect(h.folds.map((f) => [f.round, f.planned, f.qty, f.stamp.kind])).toEqual([
      [1, 6, 4, "only"],
      [1, 3, 3, "yes"],
      [2, 2, 2, "yes"],
    ]);
    expect(h.folds[0].stamp).toMatchObject({ kind: "only", qty: 4, simulated: true });
    expect(h.placed).toBe(9);
    expect(h.status).toBe("stamped");
    // The holder's first real yes stays on the carton; round 2 only carried it forward.
    expect(h.give).toMatchObject({ kind: "yes" });
    expect(h.itemLabel).toBe("Horlicks 500 g");
  });

  it("shows a refusal and a lot still short after the re-plan", () => {
    const b = lot(DONE, "bournvita_500");
    expect(b.folds.map((f) => [f.status, f.stamp.kind])).toEqual([
      ["cancelled", "refused"],
      ["approved", "yes"],
    ]);
    expect(b.placed).toBe(4);
    expect(b.unsold).toBe(7);
    expect(b.status).toBe("unplaced");
  });

  it("waits while an owner hasn't answered", () => {
    const d = lot(WAITING, "dettol_75");
    expect(d.status).toBe("waiting");
    expect(d.waitingOwners).toBe(1);
    expect(d.folds[0].stamp.kind).toBe("waiting");
    expect(d.folds[0].qty).toBe(19); // planned, until approved
    const fresh = lot(ASKING, "horlicks_500");
    expect(fresh.give).toEqual({ kind: "waiting" });
  });
});

describe("totals and rounds", () => {
  it("adds approved moves at our price and the claim value from the at-risk rows", () => {
    const t = bookTotals(DONE);
    const expected = DONE.moves
      .filter((m) => m.status === "approved")
      .reduce((n, m) => n + m.approved_qty * m.unit_price_paise, 0);
    expect(t.approvedPaise).toBe(expected);
    expect(t.claimPaise).toBe(27_200); // bread: 8 × ₹34, in paise
    expect(bookTotals(ASKING).approvedPaise).toBe(0);
  });

  it("values the same moved units at cost, per lot, for approved and still-waiting moves (D4)", () => {
    const perUnit = (c: AgentCycleDetail) =>
      new Map(riskRows(c).filter((r) => r.unsold > 0).map((r) => [r.lot_id, (r.value_at_risk * 100) / r.unsold]));
    const done = perUnit(DONE);
    const approvedCost = DONE.moves
      .filter((m) => m.status === "approved")
      .reduce((n, m) => n + Math.round(m.approved_qty * (done.get(m.lot_id) ?? 0)), 0);
    expect(bookTotals(DONE).approvedCostPaise).toBe(approvedCost);
    expect(approvedCost).toBeGreaterThan(0);
    // While owners are asked nothing is approved yet; the waiting value counts proposed moves only.
    const asking = bookTotals(ASKING);
    const proposed = ASKING.moves.filter((m) => m.status === "proposed");
    expect(asking.plannedPaise).toBe(proposed.reduce((n, m) => n + m.planned_qty * m.unit_price_paise, 0));
    expect(asking.plannedPaise).toBeGreaterThan(0);
    expect(asking.approvedCostPaise).toBe(0);
  });

  it("has one row per round with measured solve time and what changed", () => {
    const rows = roundRows(DONE);
    expect(rows.map((r) => r.round)).toEqual([1, 2]);
    expect(rows[0]).toMatchObject({ moves: 5, asked: 7, declined: 1, partial: 1, carried: 0 }); // 9 questions, 7 owners
    expect(rows[1]).toMatchObject({ moves: 2, asked: 2, carried: 2, triggers: 2 }); // Mahaveer's no, Manjunatha's 4 of 6
    expect(rows[0].triggers).toBe(0);
    expect(rows[1].solveMs).toBe(DONE.proposals.find((p) => p.round === 2)!.solve_ms);
    expect(notAskedAgain(DONE)).toBe(2);
  });
});

describe("approvalRows", () => {
  it("lists every request with its stamp, answer time and channel", () => {
    const rows = approvalRows(DONE);
    expect(rows).toHaveLength(DONE.requests.length);
    const carried = rows.filter((r) => !r.asked);
    expect(carried.map((r) => r.stamp.kind)).toEqual(["carried", "carried"]);
    expect(carried.every((r) => r.round === 2 && r.kind === "give" && r.answeredAt === null)).toBe(true);
    const answered = rows.filter((r) => r.asked);
    expect(answered.every((r) => r.answeredAt && r.simulated)).toBe(true);
    expect(rows.some((r) => r.stamp.kind === "refused")).toBe(true);
    expect(rows.every((r) => !r.whatsapp && r.reminders === 0)).toBe(true);
  });

  it("a take for more names what the shop already agreed to earlier in the run (p49)", () => {
    const t0 = DONE.requests.find((r) => r.kind === "take")!;
    const more = { ...t0, id: "00000000-0000-0000-0000-0000000049aa", message_params: { ...t0.message_params, already_agreed: 3 } };
    const rows = approvalRows({ ...DONE, requests: [...DONE.requests, more] });
    expect(rows.find((r) => r.id === more.id)!.alreadyAgreed).toBe(3);
    expect(rows.filter((r) => r.id !== more.id).every((r) => r.alreadyAgreed === 0)).toBe(true);
  });

  it("leaves a failed stop's new-van-day questions out: they are not offers (task c3)", () => {
    const r0 = DONE.requests[0];
    const ask = { ...r0, id: "00000000-0000-0000-0000-00000000c3c3", kind: "reschedule" as const, status: "pending" };
    const rows = approvalRows({ ...DONE, requests: [...DONE.requests, ask] });
    expect(rows).toHaveLength(DONE.requests.length);
    expect(rows.some((r) => r.id === ask.id)).toBe(false);
  });

  it("works without the trace (the accountant)", () => {
    const rows = approvalRows({ ...DONE, trace: [], at_risk: [] });
    // The two carried round-2 gives have no answer of their own: still "not asked again", and their yes is simulated.
    expect(rows.filter((r) => !r.asked).map((r) => r.stamp)).toEqual([
      { kind: "carried", simulated: true },
      { kind: "carried", simulated: true },
    ]);
    expect(rows.filter((r) => r.asked)).toHaveLength(rows.length - 2);
    expect(buildBook({ ...DONE, trace: [], at_risk: [] })).toEqual([]);
  });
});

describe("stampFor", () => {
  const base = ASKING.requests[0];
  it("maps every status to a stamp", () => {
    expect(stampFor({ ...base, status: "pending" }).kind).toBe("waiting");
    expect(stampFor({ ...base, status: "expired" }).kind).toBe("no_answer");
    expect(stampFor({ ...base, status: "cancelled" }).kind).toBe("withdrawn");
    expect(stampFor({ ...base, status: "partial", accepted_qty: 3 })).toEqual({ kind: "only", qty: 3 });
    expect(stampFor({ ...base, status: "accepted", simulated: true })).toEqual({ kind: "yes", simulated: true });
  });
});

describe("day book", () => {
  it("covers every family a judge reads in one full cycle", () => {
    const seen = new Set(DONE.trace.map((t) => familyOf(t.step)));
    for (const f of FAMILIES) expect(seen, f).toContain(f);
    expect([familyOf("deliver"), familyOf("explain")]).toEqual(["route", "ask"]); // written after the run (handoff, messages)
    expect(familyOf("something_new")).toBeNull();
  });

  it("keeps the agent's order and puts roundless lines under the round before them", () => {
    const groups = traceGroups(DONE.trace);
    expect(groups.map((g) => g.round)).toEqual([1, 2]);
    const flat = groups.flatMap((g) => g.lines.map((l) => l.index));
    expect(flat).toEqual(DONE.trace.map((_, i) => i));
    expect(groups[0].lines.some((l) => l.step === "route")).toBe(true);
    expect(groups.at(-1)!.lines.at(-1)!.step).toBe("done");
  });

  it("folds runs of one family into a single item and drops no line (task 33c)", () => {
    const line = (step: string, index: number) => ({ at: "", step, msg: step, round: 1, data: {}, index });
    const lines = ["detect", "ask", "fallback", "ask", "remind", "approve", "approve", "plan"].map(line);
    const items = collapseRuns(lines);
    expect(items.map((i) => (i.kind === "run" ? `run:${i.family}:${i.lines.length}` : i.line.step))).toEqual([
      "detect",
      "run:ask:4",
      "approve",
      "approve",
      "plan",
    ]);
    const back = items.flatMap((i) => (i.kind === "run" ? i.lines : [i.line])).map((l) => l.index);
    expect(back).toEqual(lines.map((l) => l.index));
    for (const g of traceGroups(DONE.trace)) {
      expect(collapseRuns(g.lines).flatMap((i) => (i.kind === "run" ? i.lines : [i.line]))).toEqual(g.lines);
    }
  });

  it("knows when the trace holds simulated lines", () => {
    expect(traceHasSimulated([{ at: "", step: "fallback", msg: "", round: 1, data: {} }])).toBe(true);
    expect(traceHasSimulated([{ at: "", step: "approve", msg: "", round: 1, data: { simulated: true } }])).toBe(true);
    expect(traceHasSimulated([{ at: "", step: "approve", msg: "", round: 1, data: {} }])).toBe(false);
  });
});
