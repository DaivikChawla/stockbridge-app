"use client";

import { ArrowRight, PackageCheck, PackageX } from "lucide-react";
import { AnimatePresence, motion, useReducedMotion } from "motion/react";
import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useLocale, useTranslations } from "next-intl";
import { useMemo } from "react";

import { EmptyState, ErrorState } from "@/components/common/feedback";
import { Panel } from "@/components/common/panel";
import { SyntheticTag, Tag } from "@/components/common/tag";
import { FateTag } from "@/components/paper/fate";
import { Segmented } from "@/components/paper/segmented";
import { Button } from "@/components/ui/button";
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from "@/components/ui/sheet";
import { Skeleton } from "@/components/ui/skeleton";
import type { Treatment } from "@/lib/agent";
import type { MoveOut, RouteTwinOut, TwinLot } from "@/lib/api/types";
import { rupees, shortDate, type Locale } from "@/lib/format";
import { useMoves, useTwin } from "@/lib/queries";
import { unsoldOf } from "@/lib/twin";
import { cn } from "@/lib/utils";
import { dashboardSprings } from "@/styles/motion";

import { PageHead } from "../agent/page-head";
import { useLatestCycle, useNames } from "../agent/use-agent";

const FILTERS = ["all", "take_back", "clearance", "claim", "expired"] as const;
type Filter = (typeof FILTERS)[number];

/** Units that won't sell, as the server values them: reserved units are already leaving on an approved move. */
const refused = (r: Treatment) => r === "claim" || r === "expired";

/**
 * At-risk lots (prompt 28 item 1). One job: see what won't sell where it is, and what the agent does about it.
 * The server decides the risk (the same twin code the agent plans with); this page only lists and explains it.
 */
export function LotsPage() {
  const t = useTranslations("lots");
  const locale = useLocale() as Locale;
  const a = useLatestCycle();
  const twin = useTwin(a.routeId);
  const moves = useMoves(a.routeId);
  const names = useNames(a.routeId);
  const params = useSearchParams();
  const router = useRouter();
  const path = usePathname();
  const reduce = useReducedMotion();

  const filter: Filter = (FILTERS as readonly string[]).includes(params.get("show") ?? "") ? (params.get("show") as Filter) : "all";
  const setQuery = (next: Record<string, string | null>) => {
    const q = new URLSearchParams(params.toString());
    for (const [k, v] of Object.entries(next)) {
      if (v) q.set(k, v);
      else q.delete(k);
    }
    const s = q.toString();
    router.replace(s ? `${path}?${s}` : path, { scroll: false });
  };

  const risky = useMemo(
    () =>
      (twin.data?.lots ?? [])
        .filter((l): l is TwinLot & { risk: Treatment } => !!l.risk)
        .sort((x, y) => y.value_at_risk_paise - x.value_at_risk_paise),
    [twin.data],
  );
  const shown = filter === "all" ? risky : risky.filter((l) => l.risk === filter);
  const horizon = twin.data?.policy.horizon_days ?? 90;
  const farOut = (twin.data?.lots ?? []).filter((l) => l.qty > 0 && l.days_to_expiry > horizon).length;
  const open = risky.find((l) => l.lot_id === params.get("lot"));

  return (
    <div className="mx-auto flex max-w-screen-2xl flex-col gap-6 pt-6">
      <PageHead
        title={t("title")}
        subtitle={
          <>
            {t("subtitle")}
            {a.synthetic ? <SyntheticTag /> : null}
          </>
        }
      />
      {twin.isLoadingError || names.isError ? (
        <Panel>
          <ErrorState onRetry={() => void Promise.all([twin.refetch(), names.retry()])} />
        </Panel>
      ) : !twin.data || !names.ready ? (
        <Skeleton className="h-96 w-full rounded-card" />
      ) : !twin.data.rates_shown ? (
        <Panel>
          <EmptyState icon={PackageX} title={t("hiddenRole")} />
        </Panel>
      ) : risky.length === 0 ? (
        <Panel>
          <EmptyState icon={PackageCheck} title={t("empty")} />
        </Panel>
      ) : (
        <>
          <Segmented
            label={t("filterLabel")}
            value={filter}
            options={FILTERS.filter((f) => f === "all" || f === filter || risky.some((l) => l.risk === f)).map((f) => ({
              value: f,
              label: f === "all" ? t("all") : t(f),
              count: f === "all" ? risky.length : risky.filter((l) => l.risk === f).length,
            }))}
            onChange={(v) => setQuery({ show: v === "all" ? null : v })}
          />
          <Panel className="md:hidden">
            <ul>
              {shown.map((l) => (
                <li key={l.lot_id} className="border-b border-rule last:border-b-0">
                  <button
                    type="button"
                    onClick={() => setQuery({ lot: l.lot_id })}
                    className="flex w-full items-start gap-3 px-4 py-3 text-left outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-inset"
                  >
                    <span className="flex min-w-0 flex-1 flex-col gap-1">
                      <span className="text-title-medium text-on-surface">
                        {l.item_name} {l.pack}
                      </span>
                      <span className="text-body-small text-on-surface-variant">
                        <span className="font-code text-label-large text-on-surface">{l.batch_code}</span> · {names.shop(l.shop_id)} ·{" "}
                        {shortDate(l.expiry_on, locale)}
                      </span>
                      <span className="flex flex-wrap items-center gap-2">
                        <FateTag fate={refused(l.risk) ? "claim" : "expire"} />
                        <span className="text-label-large text-on-surface">{t(l.risk)}</span>
                      </span>
                    </span>
                    <span className="flex shrink-0 flex-col items-end">
                      <span className="text-title-large text-on-surface tabular-figures">{rupees(l.value_at_risk_paise, locale)}</span>
                      <span className="text-body-small text-on-surface-variant tabular-figures">
                        {t("colUnsold")} {unsoldOf(l)}
                      </span>
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          </Panel>
          <Panel className="hidden overflow-x-auto md:block">
            <table className="w-full min-w-4xl text-left">
              <thead className="border-b border-outline-variant text-title-small text-on-surface-variant">
                <tr>
                  <th scope="col" className="px-5 py-3 font-medium">{t("colPack")}</th>
                  <th scope="col" className="px-3 py-3 font-medium">{t("colShop")}</th>
                  <th scope="col" className="px-3 py-3 font-medium">{t("colExpires")}</th>
                  <th scope="col" className="px-3 py-3 text-right font-medium">{t("colUnsold")}</th>
                  <th scope="col" className="px-3 py-3 text-right font-medium">{t("colValue")}</th>
                  <th scope="col" className="px-5 py-3 font-medium">{t("colTreatment")}</th>
                </tr>
              </thead>
              <tbody>
                <AnimatePresence initial={false}>
                  {shown.map((l) => (
                    <motion.tr
                      key={l.lot_id}
                      layout={!reduce}
                      initial={reduce ? false : { opacity: 0 }}
                      animate={{ opacity: 1 }}
                      exit={{ opacity: 0 }}
                      transition={dashboardSprings.effectsDefault}
                      className="cursor-pointer border-b border-rule align-top last:border-b-0 hover:bg-on-surface/4"
                      onClick={() => setQuery({ lot: l.lot_id })}
                    >
                      <td className="px-5 py-4">
                        <button
                          type="button"
                          className="rounded-small text-left text-title-medium text-on-surface outline-none focus-visible:ring-2 focus-visible:ring-ring"
                          onClick={(e) => {
                            e.stopPropagation();
                            setQuery({ lot: l.lot_id });
                          }}
                        >
                          {l.item_name} {l.pack}
                        </button>
                        <p className="font-code text-label-large text-on-surface-variant">{l.batch_code}</p>
                      </td>
                      <td className="px-3 py-4 text-body-large text-on-surface">{names.shop(l.shop_id)}</td>
                      <td className="px-3 py-4 text-body-large text-on-surface tabular-figures">
                        {shortDate(l.expiry_on, locale)}
                      </td>
                      <td className="px-3 py-4 text-right text-title-medium text-on-surface tabular-figures">{unsoldOf(l)}</td>
                      <td className="px-3 py-4 text-right text-title-medium text-on-surface tabular-figures">
                        {rupees(l.value_at_risk_paise, locale)}
                      </td>
                      <td className="max-w-md px-5 py-4">
                        <span className="flex flex-wrap items-center gap-2">
                          <FateTag fate={refused(l.risk) ? "claim" : "expire"} />
                          <span className="text-title-small text-on-surface">{t(l.risk)}</span>
                        </span>
                        <p className="mt-1 text-body-medium text-on-surface-variant">
                          {t(`why_${l.risk}`, { days: Math.max(0, l.days_to_expiry) })}
                        </p>
                      </td>
                    </motion.tr>
                  ))}
                </AnimatePresence>
              </tbody>
            </table>
            {shown.length === 0 ? <p className="px-5 py-6 text-body-large text-on-surface-variant">{t("emptyFilter")}</p> : null}
          </Panel>
          {farOut > 0 ? <p className="text-body-medium text-on-surface-variant">{t("farOut", { count: farOut, days: horizon })}</p> : null}
        </>
      )}
      <LotDrawer
        lot={open}
        twin={twin.data}
        // Only the latest run's plan: the route's move list also holds earlier cycles' moves.
        moves={(moves.data ?? []).filter((m) => !a.cycle.data || a.cycle.data.moves.some((c) => c.id === m.id))}
        shopName={names.shop}
        onClose={() => setQuery({ lot: null })}
      />
    </div>
  );
}

function LotDrawer({
  lot,
  twin,
  moves,
  shopName,
  onClose,
}: {
  lot?: TwinLot & { risk: Treatment };
  twin?: RouteTwinOut;
  moves: MoveOut[];
  shopName: (id: string) => string;
  onClose: () => void;
}) {
  const t = useTranslations("lots");
  const tc = useTranslations("common");
  const locale = useLocale() as Locale;
  const planned = lot ? moves.filter((m) => m.lot_id === lot.lot_id && m.status !== "cancelled") : [];
  const facts = lot
    ? [
        [t("drawerExpires"), shortDate(lot.expiry_on, locale)],
        [t("drawerOnShelf"), String(lot.qty)],
        [t("drawerUnsold"), String(unsoldOf(lot))],
        [t("drawerValue"), rupees(lot.value_at_risk_paise, locale)],
      ]
    : [];
  return (
    <Sheet open={!!lot && !!twin} onOpenChange={(o) => !o && onClose()}>
      <SheetContent side="right" className="w-full overflow-y-auto bg-surface-container-low sm:max-w-md">
        {lot ? (
          <>
            <SheetHeader className="border-b border-outline-variant px-6 py-5">
              <SheetTitle className="text-headline-small text-on-surface">
                {lot.item_name} {lot.pack}
              </SheetTitle>
              <SheetDescription className="text-body-medium text-on-surface-variant">
                <span className="font-code text-label-large text-on-surface">{lot.batch_code}</span> · {shopName(lot.shop_id)}
              </SheetDescription>
            </SheetHeader>
            <div className="flex flex-col gap-6 px-6 py-5">
              <div className="flex flex-col gap-2">
                <span className="flex flex-wrap items-center gap-2">
                  <FateTag fate={refused(lot.risk) ? "claim" : "expire"} />
                  <span className="text-title-medium text-on-surface">{t(lot.risk)}</span>
                </span>
                <p className="text-body-large text-on-surface">{t(`why_${lot.risk}`, { days: Math.max(0, lot.days_to_expiry) })}</p>
              </div>
              <dl className="grid grid-cols-2 gap-x-6">
                {facts.map(([k, v]) => (
                  <div key={k} className="border-b border-rule py-3">
                    <dt className="text-body-small text-on-surface-variant">{k}</dt>
                    <dd className="text-title-large text-on-surface tabular-figures">{v}</dd>
                  </div>
                ))}
              </dl>
              <section aria-labelledby="plan-h" className="flex flex-col gap-2">
                <h3 id="plan-h" className="text-title-medium text-on-surface">
                  {t("drawerPlan")}
                </h3>
                {planned.length === 0 ? (
                  <p className="text-body-medium text-on-surface-variant">{t("drawerNoPlan")}</p>
                ) : (
                  <ul className="flex flex-col">
                    {planned.map((m) => (
                      <li key={m.id} className={cn("border-b border-rule py-2 text-body-large text-on-surface tabular-figures")}>
                        {t("drawerMove", { qty: m.approved_qty || m.planned_qty, shop: shopName(m.to_shop_id) })}
                        {m.simulated ? <Tag className="ml-2 border-dashed">{tc("simulated")}</Tag> : null}
                      </li>
                    ))}
                  </ul>
                )}
                <Button asChild variant="outline" className="mt-2 self-start">
                  <Link href={`/agent?lot=${lot.lot_id}`}>
                    <ArrowRight aria-hidden />
                    {t("openBook")}
                  </Link>
                </Button>
              </section>
            </div>
          </>
        ) : null}
      </SheetContent>
    </Sheet>
  );
}
