"use client";

import { ChevronLeft, ChevronRight, Minus, PackageCheck, Plus, RotateCcw, Scale } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { useEffect, useMemo, useState } from "react";

import { EmptyState, ErrorState } from "@/components/common/feedback";
import { Panel, PanelHeader } from "@/components/common/panel";
import { Tag } from "@/components/common/tag";
import { Segmented } from "@/components/paper/segmented";
import { StrikeRewrite } from "@/components/paper/strike";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { decimal, longDate, rupees, shortDate, type Locale } from "@/lib/format";
import { addDays, dayStops, lotsBy, whatIfTotals, type WhatIfLot } from "@/lib/insights";
import { useShops, useWhatIf, type Scenario } from "@/lib/queries";
import { cn } from "@/lib/utils";

import { PageHead } from "../agent/page-head";
import { useLatestCycle } from "../agent/use-agent";

const NONE: Scenario = { demand_pct: 0, delay_days: 0, closed_shop_id: null };
const DEBOUNCE_MS = 300; // CP-SAT runs per change: wait for the owner to stop clicking

type View = "without" | "with";

/**
 * Without and with Stockbridge (prompt 29; design v2 "a toggle, with a day stepper ... ends on a ledger total").
 * One job: see what would expire on this route without the agent and with it, under a what-if. The server runs the
 * agent's own planner as a dry run; this page only sums what it returns.
 */
export function WhatIfPage() {
  const a = useLatestCycle();
  // A new route starts from "as things are": the closed shop and the day belong to the route on screen.
  return <WhatIf key={a.routeId ?? "none"} />;
}

function WhatIf() {
  const t = useTranslations("whatif");
  const a = useLatestCycle();
  const [scenario, setScenario] = useState<Scenario>(NONE);
  const [asked, setAsked] = useState<Scenario>(NONE);
  useEffect(() => {
    const id = setTimeout(() => setAsked(scenario), DEBOUNCE_MS);
    return () => clearTimeout(id);
  }, [scenario]);
  const res = useWhatIf(a.routeId, asked, a.isAdmin);
  const shops = useShops(a.routeId);
  const [view, setView] = useState<View>("without");
  const [day, setDay] = useState<number | null>(null);

  const data = res.data;
  const stops = useMemo(() => dayStops(data?.lots ?? []), [data]);
  const shownDay = day != null && stops.length ? Math.min(day, stops[stops.length - 1]) : null;
  const lots = lotsBy(data?.lots ?? [], shownDay);
  const updating = res.isFetching || scenario !== asked;

  return (
    <div className="mx-auto flex max-w-screen-2xl flex-col gap-6 pt-6">
      <PageHead
        title={t("title")}
        subtitle={
          <>
            {t("subtitle")}
            <Tag className="border-dashed">{t("indicative")}</Tag>
          </>
        }
      />
      {!a.routeId ? (
        <Panel>
          <EmptyState icon={Scale} title={t("noRoute")} body={t("noRouteBody")} />
        </Panel>
      ) : !a.isAdmin ? (
        <Panel>
          <EmptyState icon={Scale} title={t("adminOnly")} body={t("adminOnlyBody")} />
        </Panel>
      ) : (
        <>
          <ScenarioBar value={scenario} onChange={setScenario} shops={(shops.data ?? []).map((s) => ({ id: s.id, name: s.name }))} />
          {res.isError && !data ? (
            <Panel>
              <ErrorState onRetry={() => void res.refetch()} />
            </Panel>
          ) : !data ? (
            <Panel className="p-5">
              <Skeleton className="h-96 w-full" />
            </Panel>
          ) : data.lots.length === 0 ? (
            <Panel>
              <EmptyState icon={PackageCheck} title={t("empty")} body={t("emptyBody", { days: data.horizon_days })} />
            </Panel>
          ) : (
            <>
              <div className="flex flex-wrap items-center justify-between gap-4">
                <Segmented
                  label={t("viewLabel")}
                  value={view}
                  options={[
                    { value: "without", label: t("without") },
                    { value: "with", label: t("with") },
                  ]}
                  onChange={setView}
                />
                <DayStepper today={data.today} stops={stops} day={shownDay} onChange={setDay} />
              </div>
              <p
                aria-live="polite"
                className={cn(
                  "text-body-medium text-on-surface-variant",
                  updating ? "inline-flex items-center gap-2 rounded-badge border border-outline-variant bg-card px-3 py-1 self-start" : "sr-only",
                )}
              >
                {updating ? t("updating") : t("updated")}
              </p>
              <div className={cn("grid items-start gap-6 xl:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]", updating && "opacity-70")}>
                <LotLedger lots={lots} view={view} />
                <Totals lots={lots} view={view} solveMs={data.solve_ms} leadDays={data.lead_days} />
              </div>
              {res.isError ? (
                <p role="alert" className="text-body-medium text-error">
                  {t("staleError")}
                </p>
              ) : null}
            </>
          )}
        </>
      )}
    </div>
  );
}

function Stepper({
  label,
  value,
  onMinus,
  onPlus,
  minusDisabled,
  plusDisabled,
}: {
  label: string;
  value: string;
  onMinus: () => void;
  onPlus: () => void;
  minusDisabled: boolean;
  plusDisabled: boolean;
}) {
  const t = useTranslations("whatif");
  return (
    <div role="group" aria-label={label} className="flex flex-col gap-1">
      <span className="text-title-small text-on-surface-variant">{label}</span>
      <span className="inline-flex items-center gap-2">
        <Button variant="outline" size="icon" aria-label={t("less", { what: label })} onClick={onMinus} disabled={minusDisabled}>
          <Minus aria-hidden />
        </Button>
        <output aria-live="polite" className="min-w-20 text-center text-title-large text-on-surface tabular-figures">
          {value}
        </output>
        <Button variant="outline" size="icon" aria-label={t("more", { what: label })} onClick={onPlus} disabled={plusDisabled}>
          <Plus aria-hidden />
        </Button>
      </span>
    </div>
  );
}

/** The what-if: three plain controls in one row, and a way back to "nothing changes". */
function ScenarioBar({ value, onChange, shops }: { value: Scenario; onChange: (s: Scenario) => void; shops: { id: string; name: string }[] }) {
  const t = useTranslations("whatif");
  const set = (p: Partial<Scenario>) => onChange({ ...value, ...p });
  const changed = value.demand_pct !== 0 || value.delay_days !== 0 || value.closed_shop_id !== null;
  return (
    <Panel aria-labelledby="scenario-title">
      <PanelHeader id="scenario-title" title={t("scenarioTitle")} subtitle={t("scenarioSub")} />
      <div className="flex flex-wrap items-end gap-x-8 gap-y-4 px-5 pb-5">
        <Stepper
          label={t("demand")}
          value={value.demand_pct === 0 ? t("demandSame") : t("demandPct", { pct: value.demand_pct > 0 ? `+${value.demand_pct}` : String(value.demand_pct) })}
          onMinus={() => set({ demand_pct: value.demand_pct - 10 })}
          onPlus={() => set({ demand_pct: value.demand_pct + 10 })}
          minusDisabled={value.demand_pct <= -50}
          plusDisabled={value.demand_pct >= 50}
        />
        <Stepper
          label={t("late")}
          value={t("lateDays", { count: value.delay_days })}
          onMinus={() => set({ delay_days: value.delay_days - 1 })}
          onPlus={() => set({ delay_days: value.delay_days + 1 })}
          minusDisabled={value.delay_days <= 0}
          plusDisabled={value.delay_days >= 7}
        />
        <label className="flex flex-col gap-1">
          <span className="text-title-small text-on-surface-variant">{t("closed")}</span>
          <select
            value={value.closed_shop_id ?? ""}
            onChange={(e) => set({ closed_shop_id: e.target.value || null })}
            className="h-touch-target min-w-56 rounded-button border border-outline bg-card px-3 text-body-large text-on-surface outline-none focus-visible:ring-2 focus-visible:ring-ring"
          >
            <option value="">{t("closedNone")}</option>
            {shops.map((s) => (
              <option key={s.id} value={s.id}>
                {s.name}
              </option>
            ))}
          </select>
        </label>
        {changed ? (
          <Button variant="ghost" onClick={() => onChange(NONE)}>
            <RotateCcw aria-hidden />
            {t("reset")}
          </Button>
        ) : null}
      </div>
    </Panel>
  );
}

/** Turns the page from day to day: each step is a day on which some lot expires; "All" shows the whole horizon. */
function DayStepper({ today, stops, day, onChange }: { today: string; stops: number[]; day: number | null; onChange: (d: number | null) => void }) {
  const t = useTranslations("whatif");
  const locale = useLocale() as Locale;
  const i = day == null ? stops.length : stops.findIndex((s) => s >= day);
  const at = (j: number) => (j >= stops.length ? null : stops[Math.max(0, j)]);
  const label = day == null ? t("byAll") : t("byDay", { day: longDate(addDays(today, day), locale) });
  return (
    <div role="group" aria-label={t("dayLabel")} className="inline-flex items-center gap-2">
      <Button variant="outline" size="icon" aria-label={t("earlier")} disabled={i <= 0} onClick={() => onChange(at(i - 1))}>
        <ChevronLeft aria-hidden />
      </Button>
      <output aria-live="polite" className="text-center text-title-medium text-on-surface sm:min-w-56">
        {label}
      </output>
      <Button variant="outline" size="icon" aria-label={t("later")} disabled={day == null} onClick={() => onChange(at(i + 1))}>
        <ChevronRight aria-hidden />
      </Button>
    </div>
  );
}

/** Units already approved before this dry run; section header marks Simulated per ADR-042. */
function Approved({ lot }: { lot: WhatIfLot }) {
  const t = useTranslations("whatif");
  const sim = lot.simulated_approved_qty ?? 0;
  if (!lot.approved_qty) return null;
  if (!sim) return <span>{t("movedApproved", { count: lot.approved_qty })}</span>;
  return (
    <span>
      {sim === lot.approved_qty
        ? t("movedApprovedSimulated", { count: lot.approved_qty })
        : t("movedApprovedSomeSimulated", { count: lot.approved_qty, sim })}
    </span>
  );
}

function LotLedger({ lots, view }: { lots: WhatIfLot[]; view: View }) {
  const t = useTranslations("whatif");
  const tc = useTranslations("common");
  const locale = useLocale() as Locale;
  const hasSimulated = view === "with" && lots.some((l) => (l.simulated_approved_qty ?? 0) > 0);
  return (
    <Panel aria-labelledby="ledger-title">
      <PanelHeader
        id="ledger-title"
        title={t("ledgerTitle")}
        subtitle={tc("lots", { count: lots.length })}
        action={hasSimulated ? <Tag className="border-dashed">{tc("simulated")}</Tag> : undefined}
      />
      <ul>
        {lots.map((l) => {
          const without = l.without_qty * l.unit_cost_paise;
          const remainingQty = l.lost_qty + l.claim_qty;
          return (
            <li key={l.lot_id} className="flex flex-wrap items-start justify-between gap-3 border-t border-rule px-5 py-3">
              <span className="flex min-w-0 flex-1 flex-col gap-0.5">
                <span className="text-title-medium text-on-surface">
                  {l.item_name} {l.pack}
                </span>
                <span className="text-body-medium text-on-surface-variant">
                  <span className="font-code text-label-large text-on-surface">{l.batch_code}</span> · {l.shop_name} ·{" "}
                  {t("expires", { day: shortDate(l.expiry_on, locale) })}
                </span>
                {view === "with" ? (
                  <span className="mt-1 flex flex-col text-body-medium text-on-surface">
                    {l.receivers.map((r) => (
                      <span key={r.shop_id}>{t("movedTo", { count: r.qty, shop: r.name })}</span>
                    ))}
                    <Approved lot={l} />
                    {l.claim_qty > 0 ? <span className="text-carbon">{t("wouldClaim", { count: l.claim_qty })}</span> : null}
                    {l.lost_qty > 0 ? <span>{t("stillLost", { count: l.lost_qty })}</span> : null}
                  </span>
                ) : null}
              </span>
              <span className="flex shrink-0 flex-col items-end gap-0.5 text-right">
                {view === "without" || l.moved_qty === 0 ? (
                  <span className="text-title-large text-munim tabular-figures">{rupees(without, locale)}</span>
                ) : (
                  <StrikeRewrite
                    className="text-title-large tabular-figures"
                    from={rupees(without, locale)}
                    to={rupees(remainingQty * l.unit_cost_paise, locale)}
                    label={t("strikeLabel", {
                      from: rupees(without, locale),
                      to: rupees(remainingQty * l.unit_cost_paise, locale),
                    })}
                  />
                )}
                <span className="text-body-small text-on-surface-variant tabular-figures">
                  {view === "without" || l.moved_qty === 0
                    ? t("unitsExpire", { count: l.without_qty })
                    : remainingQty > 0
                      ? t("stillLost", { count: remainingQty })
                      : t("unitsSaved", { count: l.moved_qty })}
                </span>
              </span>
            </li>
          );
        })}
      </ul>
    </Panel>
  );
}

/** The ledger total, double-ruled. Without: one figure. With: where those rupees go. */
function Totals({ lots, view, solveMs, leadDays }: { lots: WhatIfLot[]; view: View; solveMs: number; leadDays: number }) {
  const t = useTranslations("whatif");
  const tc = useTranslations("common");
  const locale = useLocale() as Locale;
  const { paise, units } = whatIfTotals(lots);
  const rows =
    view === "without"
      ? [{ k: "without", label: t("totalWithout"), v: paise.without, n: units.without, tone: "text-munim" }]
      : [
          { k: "moved", label: t("totalMoved"), v: paise.moved, n: units.moved, tone: "text-success" },
          { k: "claim", label: t("totalClaim"), v: paise.claim, n: units.claim, tone: "text-carbon" },
          { k: "lost", label: t("totalLost"), v: paise.lost, n: units.lost, tone: paise.lost > 0 ? "text-munim" : "text-on-surface" },
        ];
  return (
    <Panel aria-labelledby="totals-title" className="flex flex-col gap-4 p-5">
      <h2 id="totals-title" className="text-title-large text-on-surface">
        {view === "without" ? t("totalsWithout") : t("totalsWith")}
      </h2>
      <dl className="flex flex-col">
        {view === "with" ? (
          <div className="flex items-baseline justify-between gap-4 border-b border-rule py-3">
            <dt className="text-body-large text-on-surface-variant">{t("totalWithoutIt")}</dt>
            <dd className="text-title-large text-on-surface-variant line-through decoration-munim tabular-figures">{rupees(paise.without, locale)}</dd>
          </div>
        ) : null}
        {rows.map((r) => (
          <div key={r.k} className="flex items-baseline justify-between gap-4 border-b border-rule py-3 last:border-b-0">
            <dt className="flex flex-col">
              <span className="flex flex-wrap items-center gap-2 text-title-medium text-on-surface">
                {r.label}
                {r.k === "moved" && paise.simulated > 0 ? <Tag className="border-dashed">{tc("simulated")}</Tag> : null}
              </span>
              <span className="text-body-small text-on-surface-variant tabular-figures">{t("units", { count: r.n })}</span>
              {r.k === "moved" && paise.simulated > 0 ? (
                <span className="text-body-small text-on-surface-variant tabular-figures">
                  {t("totalSimulated", { amount: rupees(paise.simulated, locale) })}
                </span>
              ) : null}
            </dt>
            <dd className={cn("border-b-4 border-double border-current pb-1 font-wide text-headline-large font-extrabold tabular-figures", r.tone)}>
              {rupees(r.v, locale)}
            </dd>
          </div>
        ))}
      </dl>
      {view === "with" ? (
        <>
          <p className="text-label-large text-on-surface-variant">
            {solveMs < 1000 ? t("solvedFast") : t("solved", { s: decimal(solveMs / 1000, locale, 2) })}
          </p>
          <p className="text-body-medium text-on-surface-variant">{t("withNote", { days: leadDays })}</p>
        </>
      ) : (
        <p className="text-body-medium text-on-surface-variant">{t("withoutNote")}</p>
      )}
    </Panel>
  );
}
