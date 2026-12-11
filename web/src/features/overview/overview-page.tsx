"use client";

import { AnimatePresence, motion } from "motion/react";
import { ArrowRight, Ban, BookOpen, Store } from "lucide-react";
import dynamic from "next/dynamic";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useFormatter, useLocale, useTranslations } from "next-intl";
import { useCallback, useMemo } from "react";

import { CountUp } from "@/components/common/count-up";
import { EmptyState, ErrorState } from "@/components/common/feedback";
import { Panel, PanelHeader } from "@/components/common/panel";
import { SyntheticTag, Tag } from "@/components/common/tag";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import type { AgentCycleDetail, AgentCycleOut, MoveOut, RouteTwinOut, TwinLot } from "@/lib/api/types";
import { sessionStore } from "@/lib/auth";
import { clock, longDate, rupees, shortDate, type Locale } from "@/lib/format";
import { useCycle, useCycles, useMoves, useRoute, useRouteId, useShops, useTwin } from "@/lib/queries";
import { buildGrid, kpis, unsoldOf } from "@/lib/twin";
import { dashboardSprings } from "@/styles/motion";

/** MapLibre touches window: load it in the browser only, with a skeleton in its place meanwhile. */
const RouteMap = dynamic(() => import("./route-map").then((m) => m.RouteMap), {
  ssr: false,
  loading: () => <Skeleton className="aspect-[4/3] w-full rounded-medium md:aspect-[16/10]" />,
});

export function OverviewPage() {
  const t = useTranslations("overview");
  const tr = useTranslations();
  const locale = useLocale() as Locale;
  const router = useRouter();
  const session = sessionStore.use();
  const routeId = useRouteId();
  const route = useRoute(routeId);
  const shops = useShops(routeId);
  const twin = useTwin(routeId);
  const moves = useMoves(routeId);
  const cycles = useCycles(routeId);
  const latest = cycles.data?.[0];
  const cycle = useCycle(latest?.id);
  const isAdmin = session?.me.user.role === "distributor_admin";

  const grid = useMemo(() => (twin.data ? buildGrid(twin.data) : null), [twin.data]);
  const openShop = useCallback((id: string) => router.push(`/twin?shop=${id}`), [router]);
  const pins = useMemo(
    () =>
      (shops.data ?? []).map((shop) => {
        const state = grid?.shopState(shop.id) ?? null;
        return { shop, state, label: state ? tr(`state.${state}`) : "" };
      }),
    [shops.data, grid, tr],
  );

  const failed = route.isLoadingError || twin.isLoadingError || shops.isLoadingError || moves.isLoadingError || cycles.isLoadingError || cycle.isLoadingError;
  const retry = () => {
    void route.refetch();
    void twin.refetch();
    void shops.refetch();
    void moves.refetch();
    void cycles.refetch();
    if (latest) void cycle.refetch();
  };

  return (
    <div className="mx-auto flex max-w-screen-2xl flex-col gap-6 pt-6">
      <header className="flex flex-wrap items-end justify-between gap-4 border-b border-outline-variant pb-5">
        <div>
          <h1 className="text-headline-medium text-on-surface">{t("title")}</h1>
          {route.data ? (
            <p className="mt-1 text-body-large text-on-surface-variant">
              {t("subtitle", {
                distributor: session?.me.distributor.name ?? "",
                route: route.data.name,
                date: twin.data ? longDate(twin.data.today, locale) : "",
              })}
            </p>
          ) : (
            <Skeleton className="mt-2 h-6 w-80" />
          )}
        </div>
        <OpenBook isAdmin={isAdmin} />
      </header>

      {failed ? (
        <Panel>
          <ErrorState onRetry={retry} />
        </Panel>
      ) : (
        <>
          <AnimatePresence initial={false}>
            {twin.data ? <RefusalCard twin={twin.data} locale={locale} /> : null}
          </AnimatePresence>
          <KpiStrip twin={twin.data} moves={moves.data} cycle={cycle.data} locale={locale} />
          <div className="grid gap-6 lg:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
            <Panel aria-labelledby="map-title">
              <PanelHeader
                id="map-title"
                title={t("mapTitle")}
                subtitle={t("mapSubtitle")}
                action={
                  <Button asChild variant="ghost">
                    <Link href="/twin">
                      <ArrowRight aria-hidden />
                      {t("openTwin")}
                    </Link>
                  </Button>
                }
              />
              <div className="px-5 pb-5">
                {route.data && shops.data ? (
                  shops.data.length ? (
                    <RouteMap route={route.data} pins={pins} onOpenShop={openShop} />
                  ) : (
                    <EmptyState icon={Store} title={t("noShops")} body={t("noShopsBody")} />
                  )
                ) : (
                  <Skeleton className="aspect-[4/3] w-full rounded-medium md:aspect-[16/10]" />
                )}
              </div>
            </Panel>
            <AgentPanel loading={cycles.isPending || (!!latest && cycle.isPending)} latest={latest} trace={cycle.data?.trace ?? []} hidden={!isAdmin} locale={locale} />
          </div>
        </>
      )}
    </div>
  );

}

function KpiStrip({ twin, moves, cycle, locale }: { twin?: RouteTwinOut; moves?: MoveOut[]; cycle?: AgentCycleDetail; locale: Locale }) {
  const t = useTranslations("overview");
  const tc = useTranslations("common");
  const synthetic = !!sessionStore.use()?.me.distributor.synthetic;
  if (!twin || !moves) {
    return <Skeleton className="h-36 w-full rounded-card" aria-label={tc("loading")} />;
  }
  const k = kpis(twin, moves, cycle);
  // The accountant gets no rates (ADR-019), so at-risk and stock-outs are unknown, not zero.
  const hidden = !twin.rates_shown;
  const money = (n: number) => rupees(n, locale);
  const count = (n: number) => String(n);
  const cells = [
    { label: t("kpiAtRisk"), value: k.atRiskPaise, fmt: money, sub: t("kpiAtRiskSub", { count: k.atRiskLots }), hidden },
    {
      label: t("kpiMoving"),
      value: k.movingUnits,
      fmt: count,
      unit: tc("unitsWord", { count: k.movingUnits }),
      sub: k.simulatedMoves ? t("kpiMovingSubSimulated", { count: k.movingMoves }) : t("kpiMovingSub", { count: k.movingMoves }),
    },
    {
      // Our own data only: the agreed moves' approved quantity at the price the receiving shop pays (ADR-025 flag).
      label: t("kpiAgreed"),
      value: k.agreedPaise,
      fmt: money,
      sub: t("kpiAgreedSub", { from: shortDate(k.window[0], locale), to: shortDate(k.window[1], locale) }),
      simulated:
        k.simulatedPaise === 0
          ? undefined
          : k.simulatedPaise === k.agreedPaise
            ? t("kpiAgreedAllSimulated")
            : t("kpiAgreedSimulated", { amount: money(k.simulatedPaise) }),
    },
    { label: t("kpiWaiting"), value: k.waiting, fmt: count, sub: t("kpiWaitingSub", { count: k.waiting }) },
    {
      label: t("kpiStockOuts"),
      value: k.stockOuts,
      fmt: count,
      sub: t("kpiStockOutsSub", { count: k.stockOuts, shops: k.stockOutShops.slice(0, 2).join(", ") }),
      hidden,
    },
  ];
  return (
    <div className="flex flex-col gap-2">
      <dl className="grid grid-cols-2 overflow-hidden rounded-card border border-outline-variant bg-surface-container-lowest md:grid-cols-3 xl:grid-cols-5">
        {cells.map((c, i) => (
          <div
            key={c.label}
            className={`flex flex-col gap-1 border-outline-variant p-4 md:p-5 ${i === 0 ? "col-span-2 md:col-span-1" : ""} border-b md:border-r xl:border-b-0`}
          >
            <dt className="text-title-small text-on-surface-variant">{c.label}</dt>
            {"hidden" in c && c.hidden ? (
              <dd className="text-body-medium text-on-surface-variant">{t("kpiHidden")}</dd>
            ) : (
              <>
                <dd className="text-headline-medium text-on-surface">
                  <CountUp value={c.value} format={c.fmt} />
                  {c.unit ? <span className="ml-1.5 text-title-medium text-on-surface-variant">{c.unit}</span> : null}
                </dd>
                <dd className="text-body-small text-on-surface-variant">{c.sub}</dd>
                {"simulated" in c && c.simulated ? (
                  <dd className="flex flex-wrap items-center gap-1.5 text-body-small text-on-surface-variant">
                    <Tag className="border-dashed">{tc("simulated")}</Tag>
                    {c.simulated}
                  </dd>
                ) : null}
              </>
            )}
          </div>
        ))}
      </dl>
      {synthetic ? (
        <p className="flex flex-wrap items-center gap-2 text-body-small text-on-surface-variant">
          <SyntheticTag />
          {tc("syntheticNote")}
        </p>
      ) : null}
    </div>
  );
}

/** The overview points to the route book, where the agent runs (one Run agent button on the dashboard). */
function OpenBook({ isAdmin }: { isAdmin: boolean }) {
  const t = useTranslations("overview");
  if (!isAdmin) return <p className="text-body-medium text-on-surface-variant">{t("rolesNoRun")}</p>;
  return (
    // On phones the one action is pinned at the bottom of the screen (DESIGN.md, Overview at 390 px).
    <div className="fixed inset-x-4 bottom-4 z-20 flex flex-col items-stretch md:static md:items-end">
      <Button asChild>
        <Link href="/agent">
          <BookOpen aria-hidden />
          {t("openBook")}
        </Link>
      </Button>
    </div>
  );
}

/** The refused lot sits on top, visible without opening the trace (PRD MUST). */
function RefusalCard({ twin, locale }: { twin: RouteTwinOut; locale: Locale }) {
  const t = useTranslations();
  const lot: TwinLot | undefined = twin.lots.find((l) => l.risk === "claim");
  if (!lot) return null;
  const shop = twin.shops.find((s) => s.shop_id === lot.shop_id)?.name ?? "";
  return (
    <motion.section
      layout
      initial={{ opacity: 0 }}
      animate={{ opacity: 1 }}
      exit={{ opacity: 0 }}
      transition={dashboardSprings.effectsDefault}
      // The refusal as the carbon claim slip it becomes (design v2): a dashed carbon edge on white, not a tinted banner.
      className="flex items-start gap-4 rounded-card border-2 border-dashed border-carbon bg-surface-container-lowest p-5 text-on-surface"
    >
      <Ban aria-hidden className="mt-0.5 size-6 shrink-0 text-carbon" />
      <div className="min-w-0">
        <h2 className="text-title-large text-carbon">{t("overview.refusalTitle", { days: lot.days_to_expiry })}</h2>
        <p className="mt-1 text-body-large">
          {t("overview.refusalBody", {
            item: `${lot.item_name} ${lot.pack}`,
            batch: lot.batch_code,
            shop,
            units: t("common.units", { count: lot.unsold_before_expiry == null ? lot.qty : unsoldOf(lot) }),
            date: shortDate(lot.expiry_on, locale),
          })}
        </p>
        <p className="mt-1 text-body-medium text-on-surface-variant">{t("overview.refusalWhy")}</p>
      </div>
    </motion.section>
  );
}

function AgentPanel({
  loading,
  latest,
  trace,
  hidden,
  locale,
}: {
  loading: boolean;
  latest?: AgentCycleOut;
  trace: { at: string; step: string; msg: string }[];
  /** The accountant gets no trace (ADR-019): say so, never "it hasn't run". */
  hidden: boolean;
  locale: Locale;
}) {
  const t = useTranslations("overview");
  const format = useFormatter();
  const lines = trace.slice(-6).reverse();
  return (
    <Panel aria-labelledby="agent-title">
      <PanelHeader
        id="agent-title"
        title={t("agentTitle")}
        action={
          latest ? (
            <Button asChild variant="ghost">
              <Link href="/daybook">
                <ArrowRight aria-hidden />
                {t("fullTrace")}
              </Link>
            </Button>
          ) : undefined
        }
        subtitle={
          latest
            ? t("agentLast", { time: format.dateTime(new Date(latest.started_at ?? latest.created_at), { weekday: "short", hour: "numeric", minute: "2-digit" }) })
            : undefined
        }
      />
      <div className="px-5 pb-5">
        {loading ? (
          <div className="space-y-3">
            <Skeleton className="h-12 w-full" />
            <Skeleton className="h-12 w-full" />
          </div>
        ) : !latest || lines.length === 0 ? (
          <p className="text-body-medium text-on-surface-variant">{t(latest && hidden ? "agentHidden" : "agentNone")}</p>
        ) : (
          <ol className="flex flex-col">
            <AnimatePresence initial={false}>
              {lines.map((l) => (
                <motion.li
                  key={`${l.at}-${l.step}-${l.msg}`}
                  layout
                  initial={{ opacity: 0, y: -8 }}
                  animate={{ opacity: 1, y: 0 }}
                  transition={dashboardSprings.spatialDefault}
                  className="border-b border-outline-variant py-3 last:border-b-0"
                >
                  <div className="flex items-baseline justify-between gap-3">
                    <span className="text-title-small text-on-surface">{t(`step.${stepKey(l.step)}`)}</span>
                    <time dateTime={l.at} className="text-body-small text-on-surface-variant tabular-figures">
                      {safeClock(l.at, locale)}
                    </time>
                  </div>
                  <p className="mt-0.5 text-body-medium text-on-surface-variant">{l.msg}</p>
                </motion.li>
              ))}
            </AnimatePresence>
          </ol>
        )}
      </div>
    </Panel>
  );
}

const STEPS = new Set(["detect", "refuse", "plan", "ask", "replan", "commit", "route", "done"]);
function stepKey(step: string): string {
  return STEPS.has(step) ? step : "other";
}

function safeClock(at: string, locale: Locale): string {
  const d = Date.parse(at);
  return Number.isNaN(d) ? at : clock(at, locale);
}
