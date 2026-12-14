"use client";

import { BellRing, ClipboardCheck, MessageCircle, Smartphone } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { Fragment, useMemo } from "react";

import { EmptyState, ErrorState } from "@/components/common/feedback";
import { Panel } from "@/components/common/panel";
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
  const lotOf = new Map((cycle?.requests ?? []).map((q) => [q.id, q.lot_id]));
  const itemFor = (r: ApprovalRow) => r.item ?? lotItem.get(lotOf.get(r.id) ?? "") ?? "";
  const asked = rows.filter((r) => r.asked);
  const waiting = asked.filter((r) => r.stamp.kind === "waiting").length;
  const answered = asked.filter((r) => r.answeredAt).length;
  // WhatsApp is simulated: said once for the table (column header) and once above the phone list (ADR-042).
  const anyWhatsapp = rows.some((r) => r.whatsapp);

  return (
    <div className="mx-auto flex max-w-screen-2xl flex-col gap-6 pt-6">
      <PageHead
        title={t("title")}
        subtitle={
          <>
            {t("subtitle")}
          </>
        }
        action={a.demo ? <SimulateSheet cycle={cycle} shopName={names.shop} /> : null}
      />
      {a.cycles.isLoadingError || a.cycle.isLoadingError || names.isError ? (
        <Panel>
          <ErrorState onRetry={() => void Promise.all([a.retry(), names.retry()])} />
        </Panel>
      ) : a.cycles.isPending || (!!a.latest && !cycle) || !names.ready ? (
        <Panel className="p-5">
          <Skeleton className="h-96 w-full" />
        </Panel>
      ) : rows.length === 0 ? (
        <Panel>
          <EmptyState icon={ClipboardCheck} title={t("empty")} />
        </Panel>
      ) : (
        <>
          <Panel className="px-5 py-3">
            <p role="status" className="text-title-medium text-on-surface">
              {t("summary", { asked: asked.length, answered, waiting })}
            </p>
            {anyWhatsapp ? <p className="mt-1 text-body-medium text-on-surface-variant md:hidden">{t("whatsappNote")}</p> : null}
          </Panel>
          <PhoneList
            rounds={rounds}
            rows={rows}
            shopName={names.shop}
            itemOf={(r) => itemFor(r)}
            locale={locale}
          />
          <Panel className="hidden overflow-x-auto md:block">
            <table className="w-full min-w-4xl text-left">
              <thead className="border-b border-outline-variant text-title-small text-on-surface-variant">
                <tr>
                  <th scope="col" className="px-5 py-3 font-medium">{t("colShop")}</th>
                  <th scope="col" className="px-3 py-3 font-medium">{t("colAsked")}</th>
                  <th scope="col" className="px-3 py-3 font-medium">{anyWhatsapp ? t("colChannelWhatsapp") : t("colChannel")}</th>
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
                          item={itemFor(r)}
                          locale={locale}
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
}: {
  r: ApprovalRow;
  shop: string;
  item: string;
  locale: Locale;
}) {
  const t = useTranslations("approvals");
  return (
    <tr className="border-b border-rule align-middle last:border-b-0">
      <td className="px-5 py-4 text-title-medium text-on-surface">{shop}</td>
      <td className="px-3 py-4 text-body-large text-on-surface tabular-figures">
        <Asked r={r} item={item} />
      </td>
      <td className="px-3 py-4">
        {r.asked ? (
          <span className="flex flex-wrap items-center gap-2 text-body-large text-on-surface">
            <Smartphone aria-hidden className="size-4" />
            {r.stamp.simulated ? t("channelAppDemo") : t("channelApp")}
            {r.whatsapp ? (
              <span className="inline-flex items-center gap-1">
                <MessageCircle aria-hidden className="size-4" />
                {t("channelWhatsapp")}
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
        <RubberStamp stamp={r.stamp} size="sm" flat />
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

/** What the shop was asked. A take for more names the part already agreed, which was not asked again (p49). */
function Asked({ r, item }: { r: ApprovalRow; item: string }) {
  const t = useTranslations("approvals");
  if (r.kind === "give") return <>{t("give", { qty: r.qty, item })}</>;
  if (!r.alreadyAgreed) return <>{t("take", { qty: r.qty, item })}</>;
  return (
    <span className="flex flex-col">
      {t("takeMore", { qty: r.qty, item })}
      <span className="text-body-small text-on-surface-variant">{t("alreadyAgreed", { qty: r.alreadyAgreed })}</span>
    </span>
  );
}

/** Phones: one stacked entry per question, so the answer stamp is never off screen. */
function PhoneList({
  rounds,
  rows,
  shopName,
  itemOf,
  locale,
}: {
  rounds: number[];
  rows: ApprovalRow[];
  shopName: (id: string) => string;
  itemOf: (r: ApprovalRow) => string;
  locale: Locale;
}) {
  const t = useTranslations("approvals");
  return (
    <div className="flex flex-col gap-4 md:hidden">
      {rounds.map((round) => (
        <Panel key={round} aria-label={t("round", { round })}>
          <h2 className="border-b border-outline-variant px-4 py-2 font-wide text-title-medium font-extrabold text-on-surface">
            {t("round", { round })}
          </h2>
          <ul>
            {rows
              .filter((r) => r.round === round)
              .map((r) => (
                <li key={r.id} className="flex items-center gap-3 border-b border-rule px-4 py-3 last:border-b-0">
                  <div className="min-w-0 flex-1">
                    <p className="text-title-medium text-on-surface">{shopName(r.shopId)}</p>
                    <p className="text-body-medium text-on-surface tabular-figures">
                      <Asked r={r} item={itemOf(r)} />
                    </p>
                    <p className="flex flex-wrap items-center gap-x-1 text-body-small text-on-surface-variant tabular-figures">
                      {r.asked
                        ? r.whatsapp
                          ? `${t(r.stamp.simulated ? "channelAppDemo" : "channelApp")}, ${t("channelWhatsapp")}`
                          : t(r.stamp.simulated ? "channelAppDemo" : "channelApp")
                        : t("notAsked")}
                      {r.reminders > 0 ? (
                        <span className="inline-flex items-center gap-1">
                          {" · "}
                          <BellRing aria-hidden className="size-3.5" />
                          {t("reminders", { count: r.reminders })}
                        </span>
                      ) : null}
                      {" · "}
                      {clock(r.askedAt, locale)}
                      {r.answeredAt ? `, ${clock(r.answeredAt, locale)}` : ""}
                    </p>
                  </div>
                  <RubberStamp stamp={r.stamp} size="sm" flat />
                </li>
              ))}
          </ul>
        </Panel>
      ))}
    </div>
  );
}
