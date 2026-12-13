"use client";

import {
  Ban,
  Bookmark,
  ChevronDown,
  LifeBuoy,
  ListOrdered,
  MessageSquareText,
  NotebookPen,
  RefreshCw,
  Reply,
  ScanSearch,
  Stamp,
  Truck,
  type LucideIcon,
} from "lucide-react";
import { AnimatePresence, motion, useReducedMotion } from "motion/react";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useFormatter, useLocale, useTranslations } from "next-intl";
import { useId, useMemo, useState } from "react";

import { EmptyState, ErrorState } from "@/components/common/feedback";
import { Panel, PanelHeader } from "@/components/common/panel";
import { Segmented } from "@/components/paper/segmented";
import { Skeleton } from "@/components/ui/skeleton";
import { collapseRuns, FAMILIES, familyOf, traceGroups, traceHasSimulated, type Family, type TraceLineIn } from "@/lib/agent";
import type { TraceLine } from "@/lib/api/types";
import { clock, rupees, type Locale } from "@/lib/format";
import { useRecoveries } from "@/lib/queries";
import { cn } from "@/lib/utils";
import { dashboardSprings } from "@/styles/motion";

import { PageHead } from "../agent/page-head";
import { useLatestCycle, useNames } from "../agent/use-agent";

const ICON: Record<Family, LucideIcon> = {
  detect: ScanSearch,
  refuse: Ban,
  plan: ListOrdered,
  ask: MessageSquareText,
  answer: Reply,
  remember: Bookmark,
  replan: RefreshCw,
  commit: Stamp,
  route: Truck,
};

type Names = ReturnType<typeof useNames>;

/**
 * The day book (prompt 28 item 3; design v2 "the day book"). One job: read what the agent did, in the order it
 * did it, grouped by round. Printed facts in ink; each line's verb in the agent's red hand.
 */
export function DaybookPage() {
  const t = useTranslations("daybook");
  const locale = useLocale() as Locale;
  const format = useFormatter();
  const a = useLatestCycle();
  const names = useNames(a.routeId);
  const params = useSearchParams();
  const router = useRouter();
  const path = usePathname();
  const cycle = a.cycle.data;
  const trace = useMemo(() => cycle?.trace ?? [], [cycle]);

  const show = params.get("show");
  const filter: Family | "all" = (FAMILIES as readonly string[]).includes(show ?? "") ? (show as Family) : "all";
  const counts = useMemo(() => {
    const c = new Map<string, number>();
    for (const l of trace) {
      const f = familyOf(l.step);
      if (f) c.set(f, (c.get(f) ?? 0) + 1);
    }
    return c;
  }, [trace]);
  const groups = useMemo(
    () =>
      traceGroups(trace)
        .map((g) => ({ ...g, lines: g.lines.filter((l) => filter === "all" || familyOf(l.step) === filter) }))
        .filter((g) => g.lines.length > 0),
    [trace, filter],
  );

  return (
    <div className="mx-auto flex max-w-screen-lg flex-col gap-6 pt-6">
      <PageHead
        title={t("title")}
        subtitle={
          <>
            {a.latest
              ? t("run", {
                  time: format.dateTime(new Date(a.latest.started_at ?? a.latest.created_at), {
                    weekday: "short",
                    hour: "numeric",
                    minute: "2-digit",
                  }),
                })
              : t("subtitle")}
          </>
        }
      />
      {a.isAccountant ? (
        <Panel>
          <EmptyState icon={NotebookPen} title={t("hiddenRole")} />
        </Panel>
      ) : a.cycles.isLoadingError || a.cycle.isLoadingError || names.isError ? (
        <Panel>
          <ErrorState onRetry={() => void Promise.all([a.retry(), names.retry()])} />
        </Panel>
      ) : a.cycles.isPending || (!!a.latest && !cycle) || !names.ready ? (
        <Panel className="p-5">
          <Skeleton className="h-96 w-full" />
        </Panel>
      ) : trace.length === 0 ? (
        <Panel>
          <EmptyState icon={NotebookPen} title={t("empty")} />
        </Panel>
      ) : (
        <>
          <Segmented
            label={t("filterLabel")}
            value={filter}
            options={[
              { value: "all" as const, label: t("all"), count: trace.length },
              // A deep link to a family with no lines yet keeps its option, so the radio group stays reachable.
              ...FAMILIES.filter((f) => counts.get(f) || f === filter).map((f) => ({
                value: f,
                label: t(`family.${f}`),
                count: counts.get(f) ?? 0,
              })),
            ]}
            onChange={(v) => {
              const q = new URLSearchParams(params.toString());
              if (v === "all") q.delete("show");
              else q.set("show", v);
              const s = q.toString();
              router.replace(s ? `${path}?${s}` : path, { scroll: false });
            }}
          />
          {traceHasSimulated(trace) ? (
            // Said once for the whole feed, not on every line (ADR-042).
            <Panel className="px-5 py-3">
              <p className="text-body-medium text-on-surface-variant">{t("simulatedNote")}</p>
            </Panel>
          ) : null}
          {groups.length === 0 ? (
            <Panel className="px-5 py-4">
              <p className="text-body-large text-on-surface-variant">{t("emptyFilter")}</p>
            </Panel>
          ) : (
            groups.map((g) => (
              <Panel key={`${g.round}-${g.lines[0].index}`} aria-label={g.round ? t("round", { round: g.round }) : t("noRound")}>
                <h2 className="border-b border-outline-variant px-5 py-3 font-wide text-title-large font-extrabold text-on-surface">
                  {g.round ? t("round", { round: g.round }) : t("noRound")}
                </h2>
                <ol>
                  <AnimatePresence initial={false}>
                    {/* All lines: runs of one kind fold into one line that expands. A filter shows every line. */}
                    {(filter === "all" ? collapseRuns(g.lines) : g.lines.map((line) => ({ kind: "line" as const, line }))).map((item) =>
                      item.kind === "line" ? (
                        <Line key={item.line.index} line={item.line} locale={locale} names={names} />
                      ) : (
                        <Run key={`run-${item.lines[0].index}`} family={item.family} lines={item.lines} locale={locale} names={names} />
                      ),
                    )}
                  </AnimatePresence>
                </ol>
              </Panel>
            ))
          )}
        </>
      )}
      {a.isAccountant ? null : <Recoveries routeId={a.routeId} locale={locale} />}
    </div>
  );
}

const STAGES = new Set(["parse", "stt", "capture", "sync", "checksum"]);

/** Recoveries (task 31 failure drills): what failed and how the system carried on. Newest first, no words or amounts. */
function Recoveries({ routeId, locale }: { routeId: string | null; locale: Locale }) {
  const t = useTranslations("daybook.recoveries");
  const q = useRecoveries(routeId);
  // A row with no known stage and no endpoints says nothing ("Recovered from to ."): leave it out.
  const rows = (q.data ?? []).filter((r) => STAGES.has(r.stage) || (r.fell_back_from && r.to));
  return (
    <Panel aria-labelledby="recoveries-title">
      <PanelHeader id="recoveries-title" title={t("title")} subtitle={t("subtitle")} />
      {q.isLoadingError ? (
        <ErrorState onRetry={() => void q.refetch()} />
      ) : q.isPending ? (
        <Skeleton className="m-5 h-16 rounded-card" />
      ) : rows.length === 0 ? (
        <p className="px-5 pb-5 text-body-large text-on-surface-variant">{t("empty")}</p>
      ) : (
        <ol>
          {rows.map((r) => (
            <li
              key={r.seq}
              className="grid grid-cols-[auto_minmax(0,1fr)] gap-x-4 border-t border-rule px-5 py-4"
            >
              <span className="mt-1 flex size-10 items-center justify-center rounded-medium bg-surface-container-high text-on-surface">
                <LifeBuoy aria-hidden className="size-5" />
              </span>
              <div className="min-w-0">
                <p className="max-w-prose text-body-large text-on-surface">
                  {STAGES.has(r.stage)
                    ? t(`stage.${r.stage as "parse"}`)
                    : t("stage.other", { from: r.fell_back_from, to: r.to })}
                </p>
                <p className="mt-1 text-label-large text-on-surface-variant">
                  <time dateTime={r.occurred_at}>
                    {t("where", { shop: r.shop_name ?? "", time: clock(r.occurred_at, locale) })}
                  </time>
                </p>
              </div>
            </li>
          ))}
        </ol>
      )}
    </Panel>
  );
}

function Line({ line, locale, names }: { line: TraceLine; locale: Locale; names: Names }) {
  const t = useTranslations("daybook");
  const reduce = useReducedMotion();
  const [open, setOpen] = useState(false);
  const id = useId();
  const family = familyOf(line.step);
  const Icon = family ? ICON[family] : NotebookPen;
  const facts = factsOf(line, t, locale, names);
  return (
    <motion.li
      layout={!reduce}
      initial={reduce ? false : { opacity: 0, y: -6 }}
      animate={{ opacity: 1, y: 0 }}
      transition={dashboardSprings.spatialDefault}
      className="grid grid-cols-[auto_minmax(0,1fr)] gap-x-4 border-b border-rule px-5 py-4 last:border-b-0"
    >
      <span className="mt-1 flex size-10 items-center justify-center rounded-medium bg-surface-container-high text-on-surface">
        <Icon aria-hidden className="size-5" />
      </span>
      <div className="min-w-0">
        <div className="flex flex-wrap items-baseline justify-between gap-x-3">
          <span className="text-title-medium text-on-surface">{family ? t(`family.${family}`) : line.step}</span>
          <time dateTime={line.at} className="font-code text-label-large text-on-surface-variant">
            {Number.isNaN(Date.parse(line.at)) ? line.at : clock(line.at, locale)}
          </time>
        </div>
        <p className="mt-1 max-w-prose text-body-large text-on-surface">{line.msg}</p>
        {facts.length > 0 ? (
          <>
            <button
              type="button"
              aria-expanded={open}
              aria-controls={id}
              onClick={() => setOpen((o) => !o)}
              className="mt-1 inline-flex h-touch-target items-center gap-1 rounded-small text-label-large text-primary outline-none focus-visible:ring-2 focus-visible:ring-ring"
            >
              <ChevronDown aria-hidden className={cn("size-5 transition-transform duration-(--sb-duration-short)", open && "rotate-180")} />
              {open ? t("hideDetails") : t("details")}
            </button>
            {open ? (
              <ul id={id} className="mt-1 flex flex-col border-l-2 border-rule pl-4">
                {facts.map((f) => (
                  <li key={f} className="py-1 text-body-medium text-on-surface-variant tabular-figures">
                    {f}
                  </li>
                ))}
              </ul>
            ) : null}
          </>
        ) : null}
      </div>
    </motion.li>
  );
}

/** A run of lines of one kind (9 questions, 9 answers) as one line; expanding it lists every line in order. */
function Run({ family, lines, locale, names }: { family: Family; lines: TraceLineIn[]; locale: Locale; names: Names }) {
  const t = useTranslations("daybook");
  const reduce = useReducedMotion();
  const [open, setOpen] = useState(false);
  const id = useId();
  const Icon = ICON[family];
  const first = lines[0].at;
  const last = lines.at(-1)!.at;
  const time = (at: string) => (Number.isNaN(Date.parse(at)) ? at : clock(at, locale));
  // Answers and deadlines share a family: count them apart, so a timeout never reads as an owner's reply.
  const expired = lines.filter((l) => l.step === "expire").length;
  const summary =
    family === "ask"
      ? t("group.ask", { count: lines.length })
      : family === "answer"
        ? [lines.length - expired > 0 ? t("group.answer", { count: lines.length - expired }) : null, expired > 0 ? t("group.expired", { count: expired }) : null]
            .filter(Boolean)
            .join(" · ")
        : t("group.other", { count: lines.length });
  return (
    <motion.li
      layout={!reduce}
      initial={reduce ? false : { opacity: 0, y: -6 }}
      animate={{ opacity: 1, y: 0 }}
      transition={dashboardSprings.spatialDefault}
      className="border-b border-rule last:border-b-0"
    >
      <div className="grid grid-cols-[auto_minmax(0,1fr)] gap-x-4 px-5 py-4">
        <span className="mt-1 flex size-10 items-center justify-center rounded-medium bg-surface-container-high text-on-surface">
          <Icon aria-hidden className="size-5" />
        </span>
        <div className="min-w-0">
          <div className="flex flex-wrap items-baseline justify-between gap-x-3">
            <span className="text-title-medium text-on-surface">{t(`family.${family}`)}</span>
            <time dateTime={first} className="font-code text-label-large text-on-surface-variant">
              {time(first) === time(last) ? time(first) : t("groupTimes", { from: time(first), to: time(last) })}
            </time>
          </div>
          <p className="mt-1 max-w-prose text-body-large text-on-surface">{summary}</p>
          <button
            type="button"
            aria-expanded={open}
            aria-controls={id}
            onClick={() => setOpen((o) => !o)}
            className="mt-1 inline-flex h-touch-target items-center gap-1 rounded-small text-label-large text-primary outline-none focus-visible:ring-2 focus-visible:ring-ring"
          >
            <ChevronDown aria-hidden className={cn("size-5 transition-transform duration-(--sb-duration-short)", open && "rotate-180")} />
            {open ? t("groupHide") : t("groupShow", { count: lines.length })}
          </button>
        </div>
      </div>
      {open ? (
        <ol id={id} className="border-t border-rule bg-surface-container-low">
          {lines.map((l) => (
            <Line key={l.index} line={l} locale={locale} names={names} />
          ))}
        </ol>
      ) : null}
    </motion.li>
  );
}

type Moved = { qty?: unknown; item_id?: unknown; from_shop?: unknown; to_shop?: unknown };

/** The readable facts behind a line (never raw JSON): solve time, the moves, the value, the drafts. */
function factsOf(
  line: TraceLine,
  t: ReturnType<typeof useTranslations<"daybook">>,
  locale: Locale,
  names: Names,
): string[] {
  const d = (line.data ?? {}) as Record<string, unknown>;
  const out: string[] = [];
  if (typeof d.solve_ms === "number") {
    const solver = d.solver === "cp_sat" || d.solver === "greedy" ? t(`solver.${d.solver}`) : t("solver.cp_sat");
    out.push(t("factSolve", { ms: d.solve_ms, solver }));
  }
  if (Array.isArray(d.moves)) {
    for (const m of d.moves as Moved[]) {
      if (typeof m.qty !== "number" || typeof m.item_id !== "string") continue;
      out.push(
        t("factMove", {
          qty: m.qty,
          item: names.item(m.item_id),
          from: typeof m.from_shop === "string" ? names.shop(m.from_shop) : "",
          to: typeof m.to_shop === "string" ? names.shop(m.to_shop) : "",
        }),
      );
    }
  }
  if (typeof d.value_at_risk_paise === "number") out.push(t("factValue", { amount: rupees(d.value_at_risk_paise, locale) }));
  if (Array.isArray(d.documents) && d.documents.length) out.push(t("factDocuments", { count: d.documents.length }));
  return out;
}
