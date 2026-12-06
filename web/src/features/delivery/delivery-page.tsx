"use client";

import {
  ArrowDownToLine,
  ArrowUpFromLine,
  Ban,
  CircleCheck,
  CircleDashed,
  FileText,
  Hand,
  RotateCw,
  TriangleAlert,
  Truck,
  type LucideIcon,
} from "lucide-react";
import Link from "next/link";
import { useLocale, useTranslations } from "next-intl";
import { useMemo } from "react";

import { EmptyState, ErrorState } from "@/components/common/feedback";
import { Panel, PanelHeader } from "@/components/common/panel";
import { SyntheticTag } from "@/components/common/tag";
import { Skeleton } from "@/components/ui/skeleton";
import { PageHead } from "@/features/agent/page-head";
import { useLatestCycle, useNames } from "@/features/agent/use-agent";
import type { StopOut } from "@/lib/api/types";
import type { DocumentOut } from "@/lib/insights";
import { clock, longDate, shortDate, type Locale } from "@/lib/format";
import { useDocuments, useRoutePlan, useStopFailures, useUsers, type StopFailure } from "@/lib/queries";
import { cn } from "@/lib/utils";

type StopItem = { move_id?: string; item_id?: string; name?: string; qty?: number };
type StatusKey = "pending" | "awaiting_owner" | "done" | "retry" | "skipped";

/** A stop's state as a word and an icon (never colour alone). Unknown states read as waiting. */
const STATUS: Record<StatusKey, { icon: LucideIcon; tone: string }> = {
  pending: { icon: CircleDashed, tone: "text-on-surface-variant" },
  awaiting_owner: { icon: Hand, tone: "text-on-surface" },
  done: { icon: CircleCheck, tone: "text-success" },
  retry: { icon: RotateCw, tone: "text-on-surface" },
  skipped: { icon: Ban, tone: "text-on-surface-variant" },
};
const REASONS = new Set(["shop_closed", "owner_absent", "other"]);

/**
 * The van's next plan, stop by stop (prompt 29's delivery view, built in p30). It shows what the data holds today:
 * the plan's day and version, the stops in order, what each carries, exceptions, and the drafts that go with it.
 * Stops are confirmed from the delivery app (prompt 26); this page updates live when they are.
 */
export function DeliveryPage() {
  const t = useTranslations("delivery");
  const locale = useLocale() as Locale;
  const a = useLatestCycle();
  const plan = useRoutePlan(a.routeId);
  const names = useNames(a.routeId);
  const docs = useDocuments();
  const users = useUsers(a.isAdmin);
  const failures = useStopFailures(a.routeId);
  const driver = users.data?.find((u) => u.id === plan.data?.driver_user_id)?.name;

  // Drafts by move: a stop lists the documents of the moves it carries. Void drafts are not handed over.
  const docsByMove = useMemo(() => {
    const m = new Map<string, DocumentOut[]>();
    for (const d of docs.data ?? []) {
      if (!d.move_id || d.status === "void") continue;
      m.set(d.move_id, [...(m.get(d.move_id) ?? []), d]);
    }
    return m;
  }, [docs.data]);

  const p = plan.data;
  const stops = useMemo(() => [...(p?.stops ?? [])].sort((x, y) => x.seq - y.seq), [p]);
  const pickups = stops.filter((s) => s.action === "pick_up").length;
  // Exceptions for this van day: stops that failed on it, or whose moves were moved onto it.
  const exceptions = (failures.data ?? []).filter((f) => p && (f.runOn === p.run_on || f.nextVisitOn === p.run_on));

  return (
    <div className="mx-auto flex max-w-screen-2xl flex-col gap-6 pt-6">
      <PageHead
        title={t("title")}
        subtitle={
          <>
            {p ? t("subtitle", { date: longDate(p.run_on, locale), version: p.version }) : t("subtitleNone")}
            {p && driver ? ` · ${t("assigned", { driver })}` : null}
            {a.synthetic ? <SyntheticTag /> : null}
          </>
        }
      />
      {plan.isError || names.isError ? (
        <Panel>
          <ErrorState onRetry={() => void Promise.all([plan.refetch(), names.retry()])} />
        </Panel>
      ) : plan.isPending || !names.ready ? (
        <Skeleton className="h-96 w-full rounded-card" />
      ) : !p ? (
        <Panel>
          <EmptyState icon={Truck} title={t("noPlan")} body={t("noPlanBody")} />
        </Panel>
      ) : stops.length === 0 ? (
        <Panel>
          <EmptyState icon={Truck} title={t("noStops", { version: p.version })} body={t("noStopsBody")} />
        </Panel>
      ) : (
        <div className="flex max-w-5xl flex-col gap-6">
        {exceptions.length ? <Exceptions items={exceptions} shop={names.shop} locale={locale} /> : null}
        <Panel aria-labelledby="stops-title">
          <PanelHeader
            id="stops-title"
            title={t("stopsTitle")}
            subtitle={t("stopsSub", { pickups, drops: stops.length - pickups })}
          />
          <ol className="flex flex-col">
            {stops.map((s) => (
              <StopRow key={s.id} stop={s} shop={names.shop(s.shop_id)} docsByMove={docsByMove} />
            ))}
          </ol>
          <p className="border-t border-outline-variant px-5 py-3 text-body-small text-on-surface-variant">{t("confirmNote")}</p>
        </Panel>
        </div>
      )}
    </div>
  );
}

/** Stops the van couldn't finish, in ink with an icon: a fact the driver reported, not the agent's judgement. */
function Exceptions({ items, shop, locale }: { items: StopFailure[]; shop: (id: string) => string; locale: Locale }) {
  const t = useTranslations("delivery");
  return (
    <Panel aria-labelledby="exceptions-title">
      <PanelHeader id="exceptions-title" title={t("exceptionsTitle")} />
      <ul className="flex flex-col">
        {items.map((f) => (
          <li key={f.id} className="flex gap-3 border-t border-outline-variant px-5 py-3">
            <TriangleAlert aria-hidden className="mt-0.5 size-5 shrink-0 text-on-surface" />
            <div className="flex min-w-0 flex-col gap-0.5">
              <p className="text-title-small text-on-surface">
                {t("exceptionLine", {
                  shop: shop(f.shopId),
                  reason: t(`reason.${REASONS.has(f.reason) ? (f.reason as "shop_closed" | "owner_absent" | "other") : "other"}`),
                  time: clock(f.at, locale),
                })}
              </p>
              <p className="text-body-medium text-on-surface-variant">
                {f.nextVisitOn
                  ? t("exceptionAfter", { moved: f.rescheduled, date: shortDate(f.nextVisitOn, locale), cancelled: f.cancelled })
                  : t("exceptionCancelled", { cancelled: f.cancelled })}
              </p>
            </div>
          </li>
        ))}
      </ul>
    </Panel>
  );
}

function StopRow({ stop, shop, docsByMove }: { stop: StopOut; shop: string; docsByMove: Map<string, DocumentOut[]> }) {
  const t = useTranslations("delivery");
  const items = stop.items as StopItem[];
  const key = (stop.status in STATUS ? stop.status : "pending") as StatusKey;
  const { icon: StatusIcon, tone } = STATUS[key];
  const pickup = stop.action === "pick_up";
  const ActionIcon = pickup ? ArrowUpFromLine : ArrowDownToLine;
  const drafts = items.flatMap((i) => (i.move_id ? (docsByMove.get(i.move_id) ?? []) : []));
  const reason = stop.fail_reason && REASONS.has(stop.fail_reason) ? stop.fail_reason : stop.fail_reason ? "other" : null;
  return (
    <li className="grid grid-cols-[2.5rem_minmax(0,1fr)] gap-x-4 gap-y-2 border-t border-outline-variant px-5 py-4">
      <span aria-hidden className="font-wide text-headline-small font-extrabold text-on-surface tabular-figures">
        {stop.seq}
      </span>
      <div className="flex min-w-0 flex-col gap-1.5">
        <div className="flex flex-wrap items-baseline gap-x-4 gap-y-1">
          <h3 className="text-title-medium text-on-surface">
            <span className="sr-only">{t("stopNumber", { n: stop.seq })} </span>
            {shop}
          </h3>
          <p className={cn("flex items-center gap-1.5 self-center text-label-large", tone)}>
            <StatusIcon aria-hidden className="size-4" />
            {t(`status.${key}`)}
          </p>
        </div>
        <p className="flex items-center gap-1.5 text-label-large text-on-surface">
          <ActionIcon aria-hidden className="size-4" />
          {pickup ? t("pickUp") : t("drop")}
        </p>
        <ul className="flex flex-col text-body-medium text-on-surface">
          {items.map((i, n) => (
            <li key={`${i.move_id ?? n}`} className="tabular-figures">
              {t("itemLine", { qty: i.qty ?? 0, name: i.name ?? i.item_id ?? "" })}
            </li>
          ))}
        </ul>
        {reason ? (
          <p className="flex items-center gap-1.5 text-body-medium text-on-surface">
            <TriangleAlert aria-hidden className="size-4 shrink-0" />
            {t(`reason.${reason as "shop_closed" | "owner_absent" | "other"}`)}
          </p>
        ) : null}
        {drafts.length ? (
          <div className="flex flex-col gap-0.5 text-body-small text-on-surface-variant md:flex-row md:flex-wrap md:items-center md:gap-x-3">
            <span>{t("drafts")}</span>
            <span className="flex flex-wrap items-center gap-x-4 md:gap-x-3">
            {drafts.map((d) => (
              <Link
                key={d.id}
                href={`/documents?doc=${d.id}`}
                className="inline-flex min-h-touch-target items-center gap-1 rounded-small font-code text-label-large text-on-surface underline-offset-4 outline-none hover:underline focus-visible:ring-2 focus-visible:ring-ring md:min-h-0"
              >
                <FileText aria-hidden className="size-3.5" />
                {d.number}
              </Link>
            ))}
            </span>
          </div>
        ) : null}
      </div>
    </li>
  );
}
