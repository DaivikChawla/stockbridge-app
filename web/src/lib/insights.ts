/**
 * Pure helpers for prompt 29's pages: documents, what-if and evals. Every figure here is a sum or a format of what
 * the API returned; nothing is estimated in the browser (AGENTS.md §5).
 */
import type { components } from "./api/schema";

type S = components["schemas"];
export type DocumentOut = S["DocumentOut"];
export type WhatIfOut = S["WhatIfOut"];
export type WhatIfLot = S["WhatIfLot"];
export type EvalsOut = S["EvalsOut"];
export type EvalMetric = S["EvalMetric"];

// ---------------------------------------------------------------- documents

export const DOC_GROUPS = ["all", "moves", "claims"] as const;
export type DocGroup = (typeof DOC_GROUPS)[number];

export function inGroup(d: DocumentOut, g: DocGroup): boolean {
  if (g === "all") return true;
  return g === "claims" ? d.type === "brand_claim" : d.type !== "brand_claim";
}

/** What the accountant can do with a draft now. "reversal": exported, then its move was cancelled. */
export function docStage(d: DocumentOut): "waiting" | "exported" | "reversal" | "void" {
  if (d.status === "exported") return d.reversal_needed ? "reversal" : "exported";
  return d.status === "void" ? "void" : "waiting";
}

/** Newest first, then by number, as the ledger lists them. */
export function sortDocs(docs: DocumentOut[]): DocumentOut[] {
  return [...docs].sort((a, b) => b.created_at.localeCompare(a.created_at) || a.number.localeCompare(b.number));
}

// ---------------------------------------------------------------- what-if

/** `simulated`: the part of `moved` already approved on a Simulated yes (issue #60); the page labels it. */
export type Ledger = { without: number; moved: number; simulated: number; claim: number; lost: number };
export type WhatIfTotals = { units: Ledger; paise: Ledger; lots: number };

/** Lots that expire within `days` from today (null: every lot in the horizon). */
export function lotsBy(lots: WhatIfLot[], days: number | null): WhatIfLot[] {
  return days == null ? lots : lots.filter((l) => l.days_to_expiry <= days);
}

/** The ledger total for the lots shown: units and paise at cost, straight sums of the API's per-lot figures. */
export function whatIfTotals(lots: WhatIfLot[]): WhatIfTotals {
  const zero = (): Ledger => ({ without: 0, moved: 0, simulated: 0, claim: 0, lost: 0 });
  const units = zero();
  const paise = zero();
  for (const l of lots) {
    const add = (k: keyof Ledger, n: number) => {
      units[k] += n;
      paise[k] += n * l.unit_cost_paise;
    };
    add("without", l.without_qty);
    add("moved", l.moved_qty);
    add("simulated", l.simulated_approved_qty ?? 0);
    add("claim", l.claim_qty);
    add("lost", l.lost_qty);
  }
  return { units, paise, lots: lots.length };
}

/** Day stepper stops: each distinct days-to-expiry among the lots (0 and up), so every step changes the page. */
export function dayStops(lots: WhatIfLot[]): number[] {
  return [...new Set(lots.map((l) => Math.max(0, l.days_to_expiry)))].sort((a, b) => a - b);
}

/** ISO day `n` days after `today` (both calendar days, no time zone). */
export function addDays(today: string, n: number): string {
  const d = new Date(`${today}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() + n);
  return d.toISOString().slice(0, 10);
}

// ---------------------------------------------------------------- evals

/** Where each eval's code lives, for "How it was measured". */
export const EVAL_CODE: Record<string, string> = {
  speech: "backend/evals/eval_speech.py",
  script_text: "backend/evals/eval_speech.py",
  capture: "backend/evals/eval_capture.py",
  backtest: "backend/evals/backtest.py",
};
export const REPO_URL = "https://github.com/DaivikChawla/stockbridge-app/blob/main/";

/** A metric's value as the eval wrote it: no rounding beyond the file's own, units spelt by the caller. */
export function metricParts(m: EvalMetric, locale: "en" | "hi" = "en"): { value: string; unit: EvalMetric["unit"] } | null {
  if (m.value == null) return null;
  const v = m.value;
  const tag = `${locale}-IN-u-nu-latn`;
  switch (m.unit) {
    case "INR":
      return { value: `₹${new Intl.NumberFormat(tag).format(v)}`, unit: m.unit };
    case "percent":
      return { value: `${v > 0 ? "+" : ""}${v}%`, unit: m.unit };
    case "ms":
      return { value: new Intl.NumberFormat(tag, { maximumFractionDigits: 1 }).format(v), unit: m.unit };
    default:
      return { value: String(v), unit: m.unit };
  }
}

/**
 * Rupees in lakh the way the deck quotes them: one decimal from ₹10 lakh up, two below ("₹24.9 lakh", "₹0.94 lakh").
 * Rounded from the same committed value the exact figure shows, never typed by hand.
 */
export function lakh(rupees: number, locale: "en" | "hi" = "en"): string {
  const l = rupees / 100_000;
  const digits = l >= 10 ? 1 : 2;
  return `₹${new Intl.NumberFormat(`${locale}-IN-u-nu-latn`, { minimumFractionDigits: digits, maximumFractionDigits: digits }).format(l)}`;
}

/** A percentage rounded to a whole number as the deck quotes it, with a true minus sign ("−96%"). */
export function wholePercent(v: number): string {
  const r = Math.round(v);
  return `${r < 0 ? "−" : r > 0 ? "+" : ""}${Math.abs(r)}%`;
}

export function metricByKey(evals: EvalsOut | undefined, key: string): EvalMetric | undefined {
  for (const s of evals?.sections ?? []) for (const m of s.metrics) if (m.key === key) return m;
  return undefined;
}
