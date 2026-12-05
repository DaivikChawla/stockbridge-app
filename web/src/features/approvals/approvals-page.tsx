"use client";

import { BellRing, ClipboardCheck, MessageCircle, Smartphone } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { Fragment, useMemo } from "react";

import { EmptyState, ErrorState } from "@/components/common/feedback";
import { Panel } from "@/components/common/panel";
import { SyntheticTag, Tag } from "@/components/common/tag";
import { RubberStamp } from "@/components/paper/stamp";
import { Skeleton } from "@/components/ui/skeleton";
import { approvalRows, type ApprovalRow } from "@/lib/agent";
import { clock, type Locale } from "@/lib/format";
import { useTwin } from "@/lib/queries";

import { PageHead } from "../agent/page-head";
import { SimulateSheet } from "../agent/simulate-sheet";
import { useLatestCycle, useNames } from "../agent/use-agent";

/**
 * Approvals (prompt 28 item 4). One job: who the agent asked, on which channel, whether it reminded them, and
 * what they said, round by round. Built from the request records, so it reads the same for the accountant.
 */
export function ApprovalsPage() {
  const t = useTranslations("approvals");
  const tc = useTranslations("common");
  const locale = useLocale() as Locale;
  const a = useLatestCycle();
  const names = useNames(a.routeId);
  const twin = useTwin(a.routeId);
  const cycle = a.cycle.data;
  const rows = useMemo(() => (cycle ? approvalRows(cycle) : []), [cycle]);
  const lotItem = useMemo(
    () => new Map((twin.data?.lots ?? []).map((l) => [l.lot_id, `${l.item_name} ${l.pack}`])),
    [twin.data],
  );
  const rounds = [...new Set(rows.map((r) => r.round))];
  const asked = rows.filter((r) => r.asked);
  const waiting = asked.filter((r) => r.stamp.kind === "waiting").length;
  const answered = asked.filter((r) => r.answeredAt).length;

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
        action={a.demo ? <SimulateSheet cycle={cycle} shopName={names.shop} /> : null}
      />
      {a.cycles.isError || a.cycle.isError ? (
        <Panel>
          <ErrorState onRetry={() => void a.cycles.refetch()} />
        </Panel>
      ) : a.cycles.isPending || (!!a.latest && !cycle) || !names.ready ? (
        <Skeleton className="h-96 w-full rounded-card" />
      ) : rows.length === 0 ? (
        <Panel>
          <EmptyState icon={ClipboardCheck} title={t("empty")} />
        </Panel>
      ) : (
        <>
          <p role="status" className="text-title-medium text-on-surface">
            {t("summary", { asked: asked.length, answered, waiting })}
          </p>
          <Panel className="overflow-x-auto">
            <table className="w-full min-w-4xl text-left">
              <thead className="border-b border-outline-variant text-title-small text-on-surface-variant">
                <tr>
                  <th scope="col" className="px-5 py-3 font-medium">{t("colShop")}</th>
                  <th scope="col" className="px-3 py-3 font-medium">{t("colAsked")}</th>
                  <th scope="col" className="px-3 py-3 font-medium">{t("colChannel")}</th>
                  <th scope="col" className="px-3 py-3 font-medium">{t("colReminders")}</th>
                  <th scope="col" className="px-3 py-3 text-center font-medium">{t("colAnswer")}</th>
                  <th scope="col" className="px-5 py-3 font-medium">{t("colTimes")}</th>
                </tr>
              </thead>
              <tbody>
                {rounds.map((round) => (
                  <Fragment key={round}>
                    <tr className="bg-surface-container-low">
                      <th scope="colgroup" colSpan={6} className="px-5 py-2 font-wide text-title-medium font-extrabold text-on-surface">
                        {t("round", { round })}
                      </th>
                    </tr>
                    {rows
                      .filter((r) => r.round === round)
                      .map((r) => (
                        <Row
                          key={r.id}
                          r={r}
                          shop={names.shop(r.shopId)}
                          item={r.item ?? lotItem.get(cycle!.requests.find((q) => q.id === r.id)?.lot_id ?? "") ?? ""}
                          locale={locale}
                          simulatedLabel={tc("simulated")}
                        />
                      ))}
                  </Fragment>
                ))}
              </tbody>
            </table>
          </Panel>
        </>
      )}
    </div>
  );
}

function Row({
  r,
  shop,
  item,
  locale,
  simulatedLabel,
}: {
  r: ApprovalRow;
  shop: string;
  item: string;
  locale: Locale;
  simulatedLabel: string;
}) {
  const t = useTranslations("approvals");
  return (
    <tr className="border-b border-rule align-middle last:border-b-0">
      <td className="px-5 py-4 text-title-medium text-on-surface">{shop}</td>
      <td className="px-3 py-4 text-body-large text-on-surface tabular-figures">
        {r.kind === "give" ? t("give", { qty: r.qty, item }) : t("take", { qty: r.qty, item })}
      </td>
      <td className="px-3 py-4">
        {r.asked ? (
          <span className="flex flex-wrap items-center gap-2 text-body-large text-on-surface">
            <Smartphone aria-hidden className="size-4" />
            {t("channelApp")}
            {r.whatsapp ? (
              <span className="inline-flex items-center gap-1">
                <MessageCircle aria-hidden className="size-4" />
                {t("channelWhatsapp")}
                <Tag className="border-dashed">{simulatedLabel}</Tag>
              </span>
            ) : null}
          </span>
        ) : (
          <span className="text-body-medium text-on-surface-variant">{t("notAsked")}</span>
        )}
      </td>
      <td className="px-3 py-4 text-body-large text-on-surface tabular-figures">
        {r.reminders > 0 ? (
          <span className="inline-flex items-center gap-1.5">
            <BellRing aria-hidden className="size-4" />
            {r.reminders}
          </span>
        ) : (
          <span className="text-on-surface-variant">0</span>
        )}
      </td>
      <td className="px-3 py-3 text-center">
        <RubberStamp stamp={r.stamp} size="sm" />
      </td>
      <td className="px-5 py-4 text-body-medium text-on-surface-variant tabular-figures">
        <time dateTime={r.askedAt}>{clock(r.askedAt, locale)}</time>
        {r.asked ? (
          <>
            {", "}
            {r.answeredAt ? <time dateTime={r.answeredAt}>{clock(r.answeredAt, locale)}</time> : t("noAnswerYet")}
          </>
        ) : null}
      </td>
    </tr>
  );
}
