"use client";

import { CircleCheck, CircleMinus, FlaskConical, type LucideIcon } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { usePathname, useRouter, useSearchParams } from "next/navigation";

import { EmptyState, ErrorState } from "@/components/common/feedback";
import { Panel, PanelHeader } from "@/components/common/panel";
import { SyntheticTag, Tag } from "@/components/common/tag";
import { Segmented } from "@/components/paper/segmented";
import { Skeleton } from "@/components/ui/skeleton";
import { PageHead } from "@/features/agent/page-head";
import { useLatestCycle } from "@/features/agent/use-agent";
import type { ConsentStatus, Policy, Role } from "@/lib/api/types";
import { istDay, shortDate, type Locale } from "@/lib/format";
import { useDistributor, useRouteConsents, useShops, useUsers } from "@/lib/queries";

type View = "policy" | "consent" | "people" | "simulated";
const KINDS = ["microphone", "notification_access", "data_use"] as const;
const ROLES: Role[] = ["distributor_admin", "accountant", "delivery_partner", "shop_owner", "helper"];
const SIMULATED = ["otp", "upi", "import", "billPhoto", "whatsapp", "tally", "answers", "reset"] as const;
const POLICY: { key: keyof Policy; unit: "days" | "share" }[] = [
  { key: "horizon_days", unit: "days" },
  { key: "min_sell_days", unit: "days" },
  { key: "return_window_days", unit: "days" },
  { key: "lead_days", unit: "days" },
  { key: "clearance_discount", unit: "share" },
  { key: "rate_window_days", unit: "days" },
];

/**
 * Settings: the rules the agent follows. One view at a time (policy first); consent records and people need admin
 * endpoints, so the accountant sees policy and the Simulated list only, never an error for a view they can't open.
 */
export function SettingsPage() {
  const t = useTranslations("settings");
  const a = useLatestCycle();
  const views: View[] = a.isAdmin ? ["policy", "consent", "people", "simulated"] : ["policy", "simulated"];
  // The view lives in the URL, so the header's "Demo data" note (?view=simulated, ADR-042) always opens that view.
  const asked = useSearchParams().get("view");
  const router = useRouter();
  const path = usePathname();
  const view: View = asked && (views as string[]).includes(asked) ? (asked as View) : "policy";
  const setView = (v: View) => router.replace(v === "policy" ? path : `${path}?view=${v}`, { scroll: false });
  return (
    <div className="mx-auto flex max-w-screen-2xl flex-col gap-6 pt-6">
      {/* The views stay a readable width; the heading lines up with every other page. */}
      <PageHead title={t("title")} subtitle={t("subtitle")} />
      <Segmented
        label={t("show")}
        value={view}
        onChange={setView}
        options={views.map((v) => ({ value: v, label: t(`view.${v}`) }))}
      />
      <div className="max-w-5xl">
        {view === "policy" ? (
          <PolicyView />
        ) : view === "consent" ? (
          a.routeId ? (
            <ConsentView routeId={a.routeId} />
          ) : (
            <Panel>
              <EmptyState title={t("noRoute")} />
            </Panel>
          )
        ) : view === "people" ? (
          <PeopleView />
        ) : (
          <SimulatedView />
        )}
      </div>
    </div>
  );
}

function PolicyView() {
  const t = useTranslations("settings");
  const d = useDistributor();
  if (d.isLoadingError)
    return (
      <Panel>
        <ErrorState onRetry={() => void d.refetch()} />
      </Panel>
    );
  if (d.isPending)
    return (
      <Panel className="p-5">
        <Skeleton className="h-96 w-full" />
      </Panel>
    );
  const policy = d.data.policy;
  return (
    <Panel aria-labelledby="policy-title">
      <PanelHeader
        id="policy-title"
        title={t("policyTitle")}
        subtitle={
          <span className="flex flex-wrap items-center gap-2">
            {t("policySub", { name: d.data.name })}
            {d.data.synthetic ? <SyntheticTag /> : null}
          </span>
        }
      />
      <dl className="flex flex-col">
        {POLICY.map(({ key, unit }) => {
          const v = policy[key] ?? 0;
          return (
            <div
              key={key}
              className="flex items-baseline justify-between gap-6 border-t border-outline-variant px-5 py-4"
            >
              <div className="min-w-0">
                <dt className="text-title-medium text-on-surface">{t(`p.${key}`)}</dt>
                <dd className="mt-0.5 text-body-medium text-on-surface-variant">{t(`p.${key}_d`)}</dd>
              </div>
              <dd className="shrink-0 font-wide text-headline-small font-extrabold text-on-surface tabular-figures">
                {unit === "share" ? t("shareValue", { pct: Math.round(v * 100) }) : t("daysValue", { n: v })}
              </dd>
            </div>
          );
        })}
      </dl>
      <p className="border-t border-outline-variant px-5 py-3 text-body-small text-on-surface-variant">
        {t("policyNote")}
      </p>
    </Panel>
  );
}

function ConsentView({ routeId }: { routeId: string | null }) {
  const t = useTranslations("settings");
  const locale = useLocale() as Locale;
  const shops = useShops(routeId);
  const ids = (shops.data ?? []).map((s) => s.id);
  const consents = useRouteConsents(routeId, ids, true);
  // Consent is never shown from an old read: a withdrawn one must not still say "Given".
  if (shops.isLoadingError || consents.isError)
    return (
      <Panel>
        <ErrorState onRetry={() => void Promise.all([shops.refetch(), consents.refetch()])} />
      </Panel>
    );
  if (shops.isPending || (ids.length > 0 && consents.isPending))
    return (
      <Panel className="p-5">
        <Skeleton className="h-96 w-full" />
      </Panel>
    );
  if (ids.length === 0)
    return (
      <Panel>
        <EmptyState title={t("noShops")} />
      </Panel>
    );
  return (
    <Panel aria-labelledby="consent-title">
      <PanelHeader id="consent-title" title={t("consentTitle")} subtitle={t("consentSub")} />
      {/* A named, focusable scroller, so a keyboard user can reach the columns on a narrow screen. */}
      <div
        className="overflow-x-auto outline-none focus-visible:ring-2 focus-visible:ring-ring"
        role="region"
        aria-labelledby="consent-title"
        tabIndex={0}
      >
        <table className="w-full min-w-[40rem] text-left">
          <thead>
            <tr className="border-t border-outline-variant text-title-small text-on-surface-variant">
              <th scope="col" className="px-5 py-3 font-medium">
                {t("c.shop")}
              </th>
              {KINDS.map((k) => (
                <th key={k} scope="col" className="px-5 py-3 font-medium">
                  {t(`c.${k}`)}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {(shops.data ?? []).map((s) => (
              <tr key={s.id} className="border-t border-outline-variant align-top">
                <th scope="row" className="px-5 py-3 text-title-small text-on-surface">
                  {s.name}
                </th>
                {KINDS.map((k) => (
                  <td key={k} className="px-5 py-3">
                    <ConsentCell status={consents.data?.[s.id]?.find((c) => c.kind === k)} locale={locale} />
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="border-t border-outline-variant px-5 py-3 text-body-small text-on-surface-variant">
        {t("consentNote")}
      </p>
    </Panel>
  );
}

function ConsentCell({ status, locale }: { status?: ConsentStatus; locale: Locale }) {
  const t = useTranslations("settings");
  const live = !!status?.live;
  const Icon: LucideIcon = live ? CircleCheck : CircleMinus;
  return (
    <span
      className={`inline-flex items-center gap-1.5 text-body-medium ${live ? "text-on-surface" : "text-on-surface-variant"}`}
    >
      <Icon aria-hidden className={`size-4 shrink-0 ${live ? "text-success" : ""}`} />
      {live && status?.since
        ? t("c.given", { date: shortDate(istDay(status.since), locale) })
        : live
          ? t("c.givenNoDate")
          : t("c.notGiven")}
    </span>
  );
}

function PeopleView() {
  const t = useTranslations("settings");
  const users = useUsers(true);
  if (users.isLoadingError)
    return (
      <Panel>
        <ErrorState onRetry={() => void users.refetch()} />
      </Panel>
    );
  if (users.isPending)
    return (
      <Panel className="p-5">
        <Skeleton className="h-96 w-full" />
      </Panel>
    );
  const list = [...users.data].sort(
    (x, y) => ROLES.indexOf(x.role) - ROLES.indexOf(y.role) || x.name.localeCompare(y.name),
  );
  return (
    <Panel aria-labelledby="people-title">
      <PanelHeader id="people-title" title={t("peopleTitle")} subtitle={t("peopleSub")} />
      <ul className="flex flex-col">
        {list.map((u) => (
          <li
            key={u.id}
            className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-1 border-t border-outline-variant px-5 py-3"
          >
            <span className="text-title-small text-on-surface">{u.name}</span>
            <span className="text-body-medium text-on-surface-variant">
              {t(`role.${u.role}`)}
              {u.helper_org ? ` · ${u.helper_org}` : null}
              {u.disabled ? ` · ${t("turnedOff")}` : null}
            </span>
          </li>
        ))}
      </ul>
    </Panel>
  );
}

function SimulatedView() {
  const t = useTranslations("settings");
  const tc = useTranslations("common");
  return (
    <Panel aria-labelledby="sim-title">
      <PanelHeader
        id="sim-title"
        title={t("simTitle")}
        subtitle={t("simSub")}
        action={
          <Tag icon={FlaskConical} className="shrink-0 border-dashed">
            {tc("simulated")}
          </Tag>
        }
      />
      <ul className="flex flex-col">
        {SIMULATED.map((k) => (
          <li
            key={k}
            className="flex flex-col gap-1 border-t border-outline-variant px-5 py-3 sm:flex-row sm:items-baseline sm:justify-between sm:gap-6"
          >
            <span className="text-title-small text-on-surface">{t(`sim.${k}`)}</span>
            <span className="text-body-medium text-on-surface-variant sm:text-right">{t(`sim.${k}_d`)}</span>
          </li>
        ))}
      </ul>
    </Panel>
  );
}
