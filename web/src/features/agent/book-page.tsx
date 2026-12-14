"use client";

import { BookOpen, CircleCheck, CircleDashed, LoaderCircle, Play, RotateCcw, TriangleAlert, Truck } from "lucide-react";
import { motion, useReducedMotion } from "motion/react";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useFormatter, useLocale, useTranslations } from "next-intl";
import Link from "next/link";
import { Fragment, useCallback, useMemo, useState, type ReactNode } from "react";

import { CountUp } from "@/components/common/count-up";
import { EmptyState, ErrorState } from "@/components/common/feedback";
import { Panel, PanelHeader } from "@/components/common/panel";
import { Tag } from "@/components/common/tag";
import { Carton } from "@/components/paper/carton";
import { FateTag, type Fate } from "@/components/paper/fate";
import { Hand } from "@/components/paper/hand";
import { RubberStamp } from "@/components/paper/stamp";
import { Pack } from "@/components/paper/pack";
import { StrikeRewrite } from "@/components/paper/strike";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import {
  BUSY,
  bookTotals,
  buildBook,
  LIVE_MOVES,
  notAskedAgain,
  roundRows,
  type BookLot,
  type Fold,
  type LotStatus,
} from "@/lib/agent";
import type { AgentCycleDetail, AgentCycleOut, RouteTwinOut } from "@/lib/api/types";
import { clock, longDate, rupees, type Locale } from "@/lib/format";
import { useDocument, useRoute, useRoutePlan, useTwin, useUsers } from "@/lib/queries";
import { cn } from "@/lib/utils";
import { dashboardSprings, paper } from "@/styles/motion";

import { PageHead } from "./page-head";
import { ResetDemo } from "./reset-demo";
import { RunAgent } from "./run-agent";
import { SimulateSheet } from "./simulate-sheet";
import { useLatestCycle, useNames } from "./use-agent";

const FATE: Record<LotStatus, Fate> = {
  stamped: "sells",
  waiting: "close",
  planning: "close",
  unplaced: "expire",
  claim: "claim",
};

type Names = ReturnType<typeof useNames>;

/**
 * The route book (prompt 28, the dashboard's hero; design v2 "master book plus the carton"). One job: watch one
 * agent cycle. Lots in this run on the left; the chosen lot's carton unfolds on the right with each owner's stamp;
 * how the plan changed underneath. Every figure comes from the cycle (lib/agent.ts).
 */
export function BookPage() {
  const t = useTranslations("book");
  const locale = useLocale() as Locale;
  const a = useLatestCycle();
  const cycle = a.cycle.data;
  const route = useRoute(a.routeId);
  const hasPlan = !!cycle && bookTotals(cycle).approvedPaise > 0;
  const plan = useRoutePlan(hasPlan ? a.routeId : null);
  const users = useUsers(a.isAdmin);
  const driver = users.data?.find((u) => u.id === plan.data?.driver_user_id)?.name;
  const twin = useTwin(a.routeId);
  const names = useNames(a.routeId);
  const params = useSearchParams();
  const router = useRouter();
  const path = usePathname();
  const book = useMemo(() => (cycle ? buildBook(cycle) : []), [cycle]);
  const wanted = params.get("lot");
  const selected = book.find((l) => l.lotId === wanted) ?? book.find((l) => l.status === "waiting") ?? book[0];
  const reduce = useReducedMotion();
  const select = useCallback(
    (lotId: string) => {
      router.replace(`${path}?lot=${lotId}`, { scroll: false });
      // Below the two-column layout the carton sits under the list: take the eye to it.
      if (window.matchMedia("(max-width: 1023px)").matches) {
        requestAnimationFrame(() =>
          document.getElementById("lot-title")?.scrollIntoView({ behavior: reduce ? "auto" : "smooth", block: "start" }),
        );
      }
    },
    [router, path, reduce],
  );

  const failed = a.cycles.isLoadingError || a.cycle.isLoadingError || names.isError;
  // Any answer from the dashboard's demo panel: the totals and "not asked again" say Simulated (AGENTS.md §5).
  const simulatedRun = !!cycle?.requests.some((r) => r.simulated);
  const loading = a.cycles.isPending || (!!a.latest && a.cycle.isPending) || !names.ready;

  return (
    <div className="mx-auto flex max-w-screen-2xl flex-col gap-6 pt-6">
      <PageHead
        title={t("title", { route: route.data?.name ?? "" })}
        subtitle={
          <>
            {twin.data ? t("subtitle", { date: longDate(twin.data.today, locale), shops: names.count }) : null}
            {driver ? ` · ${t("driving", { driver })}` : null}
          </>
        }
      />
      {a.isAdmin && !a.cycles.isPending ? (
        <StartHere
          cycle={cycle}
          latest={a.latest}
          routeId={a.routeId}
          twin={twin.data}
          demo={a.demo}
          shopName={names.shop}
          locale={locale}
          stopsCount={plan.data?.stops.length}
        />
      ) : null}

      {a.isAccountant ? (
        <Panel>
          <EmptyState icon={BookOpen} title={t("hiddenRole")} />
        </Panel>
      ) : failed ? (
        <Panel>
          <ErrorState onRetry={() => void Promise.all([a.retry(), names.retry()])} />
        </Panel>
      ) : loading ? (
        <div className="grid gap-6 lg:grid-cols-[minmax(0,2fr)_minmax(0,3fr)]">
          <Panel className="p-5">
            <Skeleton className="h-80 w-full" />
          </Panel>
          <Panel className="p-5">
            <Skeleton className="h-80 w-full" />
          </Panel>
        </div>
      ) : !a.latest || !cycle ? (
        <Panel>
          <EmptyState icon={BookOpen} title={t("stageNone")} />
        </Panel>
      ) : (
        <>
          <Panel className="flex flex-wrap items-end justify-between gap-x-8 gap-y-4 px-5 py-4">
            <Stage cycle={cycle} />
            <Totals cycle={cycle} locale={locale} simulated={simulatedRun} />
          </Panel>
          {book.length === 0 ? (
            <Panel>
              <EmptyState icon={CircleCheck} title={BUSY.has(cycle.status) ? t("stageRunning") : t("lotsEmpty")} />
            </Panel>
          ) : (
            <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,2fr)_minmax(0,3fr)]">
              <LotList book={book} selected={selected?.lotId} onSelect={select} names={names} />
              <div className="flex min-w-0 flex-col gap-6">
                {selected ? (
                  <Panel className="p-5">
                    <LotDetail lot={selected} names={names} twin={twin.data} />
                  </Panel>
                ) : null}
                <Rounds cycle={cycle} locale={locale} />
              </div>
            </div>
          )}
        </>
      )}
    </div>
  );
}

/**
 * What Stockbridge is, in one sentence, and the one next step for the state the route is in (task 33c, D6). The next
 * step is always the main button; a disabled "Waiting" never is. Every number comes from the twin or the cycle.
 */
function StartHere({
  cycle,
  latest,
  routeId,
  twin,
  demo,
  shopName,
  locale,
  stopsCount,
}: {
  cycle?: AgentCycleDetail;
  latest?: AgentCycleOut;
  routeId: string | null;
  twin?: RouteTwinOut;
  demo: boolean;
  shopName: (id: string) => string;
  locale: Locale;
  stopsCount?: number;
}) {
  const t = useTranslations("book");
  const status = cycle?.status ?? latest?.status;
  const state = !latest
    ? "before"
    : status === "pending" || status === "running"
      ? "running"
      : status === "waiting_answers"
        ? "waiting"
        : status === "failed"
          ? "failed"
          : "done";
  const pending = (cycle?.requests ?? []).filter((r) => r.status === "pending");
  const owners = new Set(pending.map((r) => r.shop_id)).size;
  const approved = cycle ? bookTotals(cycle).approvedPaise : 0;
  const atRisk = twin?.lots.filter((l) => l.risk).length ?? 0;
  const runAgent = (primary: boolean, again = false) => (
    <RunAgent routeId={routeId} latest={cycle ?? latest} primary={primary} again={again} />
  );

  // A run whose detail has not loaded yet: say nothing rather than guess "nothing approved".
  if (latest && !cycle) return null;

  let sentence: string;
  let main: ReactNode;
  if (state === "before") {
    sentence = atRisk
      ? t("startBefore", { lots: atRisk, amount: rupees(twin?.value_at_risk_paise ?? 0, locale) })
      : t("startBeforeNone");
    main = runAgent(true);
  } else if (state === "running") {
    sentence = t("startRunning");
    main = runAgent(false);
  } else if (state === "waiting") {
    sentence = t(demo ? "startWaitingDemo" : "startWaiting", { owners, questions: pending.length });
    main = null;
  } else if (state === "failed") {
    sentence = t("startFailed");
    main = (
      <>
        {runAgent(true)}
        {demo ? <ResetDemo /> : null}
      </>
    );
  } else if (approved > 0) {
    // A finished run: the next step is the van route, then (in the demo) starting again. Running the agent once more
    // is a new run that asks owners afresh, so it is a quiet, clearly labelled link, never the main button (p49).
    sentence = t("startDone");
    main = (
      <>
        <Button asChild>
          <Link href="/delivery">
            <Truck aria-hidden />
            {stopsCount !== undefined ? t("seeRouteStops", { stops: stopsCount }) : t("seeRoute")}
          </Link>
        </Button>
        <Link
          href="/documents"
          className="inline-flex h-touch-target items-center rounded-small px-2 text-label-large text-primary underline underline-offset-4 outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          {t("seeDrafts")}
        </Link>
        <Link
          href="/evals"
          className="inline-flex h-touch-target items-center rounded-small px-2 text-label-large text-on-surface-variant underline underline-offset-4 outline-none hover:text-on-surface focus-visible:ring-2 focus-visible:ring-ring"
        >
          {t("seeResults")}
        </Link>
        {demo ? <ResetDemo /> : null}
        {runAgent(false, true)}
      </>
    );
  } else {
    sentence = t("startDoneNone");
    main = demo ? (
      <>
        <ResetDemo primary />
        {runAgent(false, true)}
      </>
    ) : (
      runAgent(true, true)
    );
  }

  return (
    <section aria-labelledby="start-here" className="flex flex-col gap-3 rounded-card border border-outline-variant bg-card px-5 py-4">
      <p className="max-w-prose text-body-large text-on-surface">{t("product")}</p>
      <div className="flex flex-wrap items-center justify-between gap-x-6 gap-y-3 border-t border-rule pt-3">
        <p id="start-here" className="min-w-0 max-w-prose text-title-medium text-on-surface">
          <span className="font-semibold">{t("startLabel")}:</span> {sentence}
        </p>
        {/* The answer sheet keeps one place in the tree in every state, so a re-plan never closes it mid-answer. */}
        <div className="flex flex-wrap items-start gap-3">
          <Fragment key="main">{main}</Fragment>
          {demo ? <SimulateSheet key="answer" cycle={cycle} shopName={shopName} primary={state === "waiting"} /> : null}
        </div>
      </div>
    </section>
  );
}

/** Where the run is, from the cycle detail itself (never a list that may lag behind the last answer). */
function Stage({ cycle }: { cycle: AgentCycleDetail }) {
  const t = useTranslations("book");
  const waiting = new Set(cycle.requests.filter((r) => r.status === "pending").map((r) => r.shop_id)).size;
  const s = cycle.status;
  const simulated = cycle.requests.some((r) => r.simulated);
  const expired = cycle.requests.some((r) => r.status === "expired");
  const [Icon, text] =
    s === "pending"
      ? [LoaderCircle, t("stagePending")]
      : s === "running"
        ? [LoaderCircle, t("stageRunning")]
        : s === "waiting_answers"
          ? [CircleDashed, t("stageWaiting", { count: waiting })]
          : s === "failed"
            ? [TriangleAlert, t("stageFailed")]
            : [CircleCheck, simulated ? t("stageDoneDemo") : expired ? t("stageDoneExpired") : t("stageDone")];
  return (
    <p role="status" aria-live="polite" className="flex items-center gap-2 text-title-large text-on-surface">
      <Icon aria-hidden className={cn("size-6", s === "running" || s === "pending" ? "motion-safe:animate-spin" : "")} />
      {text}
    </p>
  );
}

/** The two ledger totals, double-ruled like a ledger's closing line. */
function Totals({ cycle, locale, simulated }: { cycle: AgentCycleDetail; locale: Locale; simulated: boolean }) {
  const tc = useTranslations("common");
  const t = useTranslations("book");
  const { approvedPaise, approvedCostPaise, plannedPaise, plannedCostPaise, claimPaise } = bookTotals(cycle);
  const money = useCallback((n: number) => rupees(n, locale), [locale]);
  // At our transfer price here; the what-if page counts the same units at cost, so both are named (D4).
  const costNote =
    approvedCostPaise > 0
      ? ` · ${t("transferCost", { transfer: rupees(approvedPaise, locale), cost: rupees(approvedCostPaise, locale) })}`
      : "";
  const cells = [
    // Approved moves, then what still waits for owners (both while some lots are answered and some are not), D4.
    ...(approvedPaise > 0
      ? [
          {
            label: t("approved"),
            sub: `${simulated ? t("approvedSubSimulated") : t("approvedSub")}${costNote}`,
            value: approvedPaise,
            tone: "text-on-surface",
            simulated,
          },
        ]
      : []),
    ...(plannedPaise > 0
      ? [
          {
            label: t("waitingValue"),
            sub: t("plannedSub", { planned: rupees(plannedPaise, locale), cost: rupees(plannedCostPaise, locale) }),
            value: plannedPaise,
            tone: "text-on-surface",
            simulated: false,
          },
        ]
      : []),
    { label: t("claims"), sub: t("claimsSub"), value: claimPaise, tone: "text-carbon", simulated: false },
  ];
  return (
    <dl className="flex flex-wrap gap-x-10 gap-y-4">
      {cells.map((c) => (
        <div key={c.label} className="flex flex-col items-start gap-1 sm:items-end">
          <dt className="text-title-small text-on-surface-variant">{c.label}</dt>
          <dd className={cn("border-b-4 border-double border-current pb-1 font-wide text-display-small font-extrabold", c.tone)}>
            <CountUp value={c.value} format={money} />
          </dd>
          <dd className="text-body-small text-on-surface-variant">{c.sub}</dd>
          {c.simulated ? (
            <dd>
              <Tag className="border-dashed">{tc("simulated")}</Tag>
            </dd>
          ) : null}
        </div>
      ))}
    </dl>
  );
}

function LotList({
  book,
  selected,
  onSelect,
  names,
}: {
  book: BookLot[];
  selected?: string;
  onSelect: (id: string) => void;
  names: Names;
}) {
  const t = useTranslations("book");
  return (
    <Panel aria-labelledby="lots-title">
      <PanelHeader id="lots-title" title={t("lotsTitle")} />
      <ul className="flex flex-col">
        {book.map((lot) => {
          const on = lot.lotId === selected;
          const receivers = new Set(lot.folds.filter((f) => f.status !== "cancelled").map((f) => f.toShopId)).size;
          return (
            <li key={lot.lotId} className="border-t border-outline-variant">
              <button
                type="button"
                aria-pressed={on}
                onClick={() => onSelect(lot.lotId)}
                className={cn(
                  "flex w-full items-center gap-4 px-5 py-4 text-left outline-none transition-colors duration-(--sb-duration-short) hover:bg-on-surface/4 focus-visible:ring-2 focus-visible:ring-ring",
                  on && "bg-surface-container-low ring-2 ring-on-surface ring-inset",
                )}
              >
                <Pack itemId={lot.itemId} />
                <span className="flex min-w-0 flex-1 flex-col gap-1.5">
                  <span className="text-title-medium text-on-surface">{lot.itemLabel ?? names.item(lot.itemId)}</span>
                  <span className="text-body-small text-on-surface-variant">
                    <span className="font-code text-label-large text-on-surface">{lot.batch}</span>
                    {" · "}
                    {receivers > 0
                      ? t("toShops", { holder: names.shop(lot.holderId), count: receivers })
                      : t("atHolder", { holder: names.shop(lot.holderId) })}
                  </span>
                  <span className="flex flex-wrap items-center gap-2">
                    <FateTag fate={FATE[lot.status]} />
                    <span className="text-label-large text-on-surface">{statusLine(t, lot)}</span>
                  </span>
                </span>
                <span className="flex shrink-0 flex-col items-end">
                  <span className="font-wide text-headline-medium font-extrabold text-on-surface tabular-figures">
                    {lot.unsold}
                  </span>
                  <span className="text-body-small text-on-surface-variant">{t("units", { count: lot.unsold })}</span>
                </span>
              </button>
            </li>
          );
        })}
      </ul>
    </Panel>
  );
}

function statusLine(t: ReturnType<typeof useTranslations<"book">>, lot: BookLot): string {
  switch (lot.status) {
    case "stamped":
      return t("statusStamped");
    case "waiting":
      return t("statusWaiting", { count: lot.waitingOwners });
    case "claim":
      return t("statusClaim");
    case "unplaced":
      return t("statusUnplaced", { count: lot.unsold - lot.placed });
    default:
      return t("statusPlanning");
  }
}

function LotDetail({ lot, names, twin }: { lot: BookLot; names: Names; twin?: RouteTwinOut }) {
  const t = useTranslations("book");
  const holder = names.shop(lot.holderId);
  const item = lot.itemLabel ?? names.item(lot.itemId);
  const refused = lot.status === "claim";
  const short = lot.unsold - lot.placed;
  const reduce = useReducedMotion();
  const [unfolds, setUnfolds] = useState(0); // "Unfold again" replays the carton for whoever is watching
  return (
    <section aria-labelledby="lot-title" className="flex flex-col gap-4">
      <header className="flex flex-wrap items-start justify-between gap-3">
        <Pack itemId={lot.itemId} size="lg" />
        <div className="min-w-0 flex-1">
          <p className="text-body-medium text-on-surface-variant">
            <span className="font-code text-label-large text-on-surface">{lot.batch}</span>
            {" · "}
            {t("cartonSub", { count: lot.unsold, holder })}
          </p>
          <h2 id="lot-title" className="font-wide text-headline-medium font-extrabold text-on-surface">
            {item}
          </h2>
        </div>
        <div className="flex w-full flex-wrap items-center gap-3 sm:w-auto sm:flex-col sm:items-end">
          <FateTag fate={FATE[lot.status]} />
          {!refused && lot.folds.length > 0 && !reduce ? (
            <Button variant="outline" onClick={() => setUnfolds((n) => n + 1)}>
              <RotateCcw aria-hidden />
              {t("unfoldAgain")}
            </Button>
          ) : null}
        </div>
      </header>

      <Hand>
        {t("handDies", { count: lot.unsold, holder })}{" "}
        {refused
          ? null
          : short <= 0
            ? t("handPlaced")
            : lot.waitingOwners > 0
              ? t("handWaiting")
              : t("handShort", { count: short })}
      </Hand>

      {refused ? (
        <Refusal lot={lot} twin={twin} />
      ) : (
        <>
          {lot.give ? (
            <div className="flex items-center gap-3">
              <span className="text-title-small text-on-surface-variant">{t("holderGives", { holder })}</span>
              <RubberStamp stamp={lot.give} size="sm" />
            </div>
          ) : null}
          {lot.folds.length > 0 ? (
            <Carton
              unfoldKey={`${lot.lotId}-${unfolds}`}
              label={t("cartonLabel", { item, count: lot.unsold })}
              panels={lot.folds.map((f, i) => ({ id: f.moveId, node: <FoldPanel fold={f} index={i} names={names} /> }))}
            />
          ) : null}
        </>
      )}
    </section>
  );
}

/** Replay: one round per carton-unfold spring, slow enough to read each line as it lands. */
const REPLAY_STEP_S = paper.unfold.panelSpringMs / 1000;

function FoldPanel({ fold, index, names }: { fold: Fold; index: number; names: Names }) {
  const t = useTranslations("book");
  const n = index + 1;
  const cut = LIVE_MOVES.has(fold.status) && fold.approved !== fold.planned;
  const [cutAtFirstPaint] = useState(cut); // the fold stays mounted, so a cut that lands while open strikes live
  const cancelled = fold.status === "cancelled";
  return (
    <div className="flex h-full flex-col gap-1">
      <p className="font-code text-label-large text-on-surface-variant">
        {fold.round > 1 ? t("foldNew", { n, round: fold.round }) : t("fold", { n })}
      </p>
      <p className="font-wide text-display-small font-extrabold text-on-surface tabular-figures">
        {cut ? (
          <StrikeRewrite animate={!cutAtFirstPaint} from={fold.planned} to={fold.approved} label={t("foldStruck", { from: fold.planned, to: fold.approved })} />
        ) : (
          <span className={cn(cancelled && "text-on-surface-variant line-through decoration-munim")}>{fold.qty}</span>
        )}
      </p>
      <p className="text-body-small text-on-surface-variant">{t("units", { count: fold.qty })}</p>
      <p className="text-title-small text-on-surface">{names.shop(fold.toShopId)}</p>
      <div className="mt-auto flex justify-center pt-3">
        {/* md: large text, so stamp ink on kraft meets AA (3:1); sm would need 4.5:1 */}
        <RubberStamp stamp={fold.stamp} size="md" />
      </div>
    </div>
  );
}

/** Why a lot is refused: the policy's own numbers, then the carbon claim slip. */
function Refusal({ lot, twin }: { lot: BookLot; twin?: RouteTwinOut }) {
  const t = useTranslations("book");
  const locale = useLocale() as Locale;
  const doc = useDocument(lot.claimDocumentId);
  const rows = [
    t("refusedDays", { days: Math.max(0, lot.daysToExpiry) }),
    twin ? t("refusedVan", { days: twin.policy.lead_days ?? 0 }) : null,
    twin ? t("refusedNeed", { days: twin.policy.min_sell_days ?? 0 }) : null,
  ].filter((x): x is string => !!x);
  return (
    <div className="grid gap-4 md:grid-cols-2">
      <Panel aria-labelledby="refused-title" className="bg-surface-container-low p-5">
        <h3 id="refused-title" className="text-title-large text-on-surface">
          {t("refusedTitle")}
        </h3>
        <ul className="mt-2 flex flex-col">
          {rows.map((r) => (
            <li key={r} className="border-b border-rule py-2 text-body-large text-on-surface">
              {r}
            </li>
          ))}
        </ul>
        <p className="mt-3 text-title-medium text-on-surface">{t("refusedHand")}</p>
      </Panel>
      <section
        aria-label={doc.data ? t("claimSlip", { number: doc.data.number }) : undefined}
        className="rounded-card border-2 border-dashed border-carbon bg-surface-container-low p-5 text-carbon"
      >
        {doc.data ? (
          <>
            <div className="flex items-start justify-between gap-3">
              <p className="flex flex-col">
                <span className="text-title-medium">{t("claimSlipTitle")}</span>
                <span className="font-code text-headline-small">{doc.data.number}</span>
              </p>
              <Tag>{t("claimStatus")}</Tag>
            </div>
            <p className="mt-3 font-wide text-headline-medium font-extrabold tabular-figures">
              {rupees(doc.data.amount_paise, locale)}
            </p>
            <p className="mt-1 text-body-medium">{t("claimAmount", { amount: rupees(doc.data.amount_paise, locale) })}</p>
            <Link
              href={`/documents?doc=${doc.data.id}`}
              className="mt-3 inline-flex items-center text-label-large text-primary underline underline-offset-4 outline-none focus-visible:ring-2 focus-visible:ring-ring"
            >
              {t("openDraft")}
            </Link>
          </>
        ) : doc.isLoadingError ? (
          <ErrorState onRetry={() => void doc.refetch()} className="p-0" />
        ) : (
          <Skeleton className="h-24 w-full" />
        )}
      </section>
    </div>
  );
}

/** How the plan changed: one ledger line per round, with the solve time the planner measured. */
function Rounds({ cycle, locale }: { cycle: AgentCycleDetail; locale: Locale }) {
  const t = useTranslations("book");
  const format = useFormatter();
  const reduce = useReducedMotion();
  const rows = roundRows(cycle);
  const carried = notAskedAgain(cycle);
  const [replay, setReplay] = useState(0); // "Replay v1 to vN": the rounds are written again, one by one
  if (rows.length === 0) return null;
  return (
    <Panel aria-labelledby="rounds-title">
      <PanelHeader
        id="rounds-title"
        title={t("roundsTitle")}
        action={
          rows.length > 1 && !reduce ? (
            <Button variant="outline" onClick={() => setReplay((n) => n + 1)}>
              <Play aria-hidden />
              {t("replay", { last: rows.length })}
            </Button>
          ) : null
        }
      />
      <ol className="flex flex-col gap-2 px-5">
        {rows.map((r, i) => {
          const last = i === rows.length - 1;
          return (
            <motion.li
              key={`${r.round}-${replay}`}
              layout={!reduce}
              initial={reduce ? false : { opacity: 0, y: 8 }}
              animate={{ opacity: 1, y: 0 }}
              transition={replay > 0 ? { ...dashboardSprings.spatialDefault, delay: i * REPLAY_STEP_S } : dashboardSprings.spatialDefault}
              className={cn(
                "flex flex-wrap items-baseline gap-x-4 gap-y-1 rounded-small px-3 py-3",
                last ? "ring-2 ring-on-surface" : "border-b border-rule",
              )}
            >
              <span className="w-10 font-wide text-title-large font-extrabold text-on-surface">{t("version", { round: r.round })}</span>
              <span className="w-20 font-code text-label-large text-on-surface-variant">
                {r.at ? clock(r.at, locale) : ""}
              </span>
              <span className="order-last min-w-0 basis-full text-body-large text-on-surface sm:order-none sm:basis-0 sm:flex-1">
                {r.round === 1
                  ? t("roundFirst", { moves: r.moves, asked: r.asked })
                  : t("roundNext", { answers: r.triggers, moves: r.moves })}
              </span>
              <span className="ml-auto text-label-medium text-on-surface-variant tabular-figures">
                {t("roundMs", { ms: format.number(r.solveMs) })}
              </span>
            </motion.li>
          );
        })}
      </ol>
      <div className="mt-2 flex items-center justify-between gap-4 border-t border-outline-variant px-5 py-4">
        <div>
          <p className="text-title-medium text-on-surface">{t("carriedTotal")}</p>
          <p className="text-body-small text-on-surface-variant">{t("carriedSub")}</p>
        </div>
        <span className="border-b-4 border-double border-on-surface font-wide text-headline-large font-extrabold text-on-surface tabular-figures">
          {carried}
        </span>
      </div>
    </Panel>
  );
}
