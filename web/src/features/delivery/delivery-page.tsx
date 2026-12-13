"use client";

import {
  ArrowDownToLine,
  ArrowUpFromLine,
  Ban,
  CalendarCheck,
  CalendarX,
  Check,
  CircleCheck,
  CircleDashed,
  FileText,
  Hand,
  Hourglass,
  RotateCw,
  TriangleAlert,
  Truck,
  X,
  type LucideIcon,
} from "lucide-react";
import Link from "next/link";
import { useLocale, useTranslations } from "next-intl";
import { useMemo, useRef } from "react";

import { EmptyState, ErrorState } from "@/components/common/feedback";
import { Panel, PanelHeader } from "@/components/common/panel";
import { Tag } from "@/components/common/tag";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { PageHead } from "@/features/agent/page-head";
import { useLatestCycle, useNames } from "@/features/agent/use-agent";
import { idempotencyKey } from "@/lib/api/client";
import type { MoveOut, RouteChangeOut, StopOut } from "@/lib/api/types";
import type { DocumentOut } from "@/lib/insights";
import { askedMoves, failureLine, unitsInVan } from "@/lib/delivery";
import { clock, longDate, shortDate, type Locale } from "@/lib/format";
import {
  useDocuments,
  useMoves,
  useRoutePlan,
  useSimulateAnswer,
  useStopFailures,
  useUsers,
  type StopFailure,
} from "@/lib/queries";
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
const REASONS = new Set(["shop_closed", "owner_absent", "owner_refused", "other"]);

type ChangeState = RouteChangeOut["state"];
/**
 * A failed stop's new van day (task c3): the route changes only after both owners say yes (AGENTS.md §5). The most
 * pressing state wins when a stop carries several moves; each state is a word and an icon, never colour alone.
 */
const CHANGE_ORDER: ChangeState[] = ["waiting_owners", "declined", "expired", "cancelled", "approved"];
const CHANGE_ICON: Record<ChangeState, LucideIcon> = {
  waiting_owners: Hourglass,
  approved: CalendarCheck,
  declined: CalendarX,
  expired: CalendarX,
  cancelled: Ban,
};
type AnswerStatus = "pending" | "accepted" | "declined" | "expired" | "cancelled";
const ANSWERS = new Set<AnswerStatus>(["pending", "accepted", "declined", "expired", "cancelled"]);

function formatItemLabel(s: string): string {
  return s.replace(/(\d+)\s+(g|kg|ml|l|pcs)\b/gi, "$1\u00A0$2");
}

function answerKey(status: string): AnswerStatus {
  return ANSWERS.has(status as AnswerStatus) ? (status as AnswerStatus) : "pending";
}

function topState(changes: RouteChangeOut[]): ChangeState | null {
  return [...changes].sort((a, b) => CHANGE_ORDER.indexOf(a.state) - CHANGE_ORDER.indexOf(b.state))[0]?.state ?? null;
}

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
  const moves = useMoves(a.routeId);
  const inVan = useMemo(() => unitsInVan(moves.data ?? []), [moves.data]);
  // Picked-up moves: a refused new day leaves them in the van, and they are never cancelled by the agent (ADR-038).
  const pickedUp = useMemo(
    () => new Set((moves.data ?? []).filter((m) => m.status === "picked_up").map((m) => m.id)),
    [moves.data],
  );
  // Drops where the receiver took fewer than the van carried (task 26): flagged for the office on the stop.
  const short = useMemo(
    () =>
      new Map(
        (moves.data ?? [])
          .filter((m) => m.status === "discrepancy" && m.picked_qty != null && m.delivered_qty != null)
          .map((m) => [m.id, { got: m.delivered_qty ?? 0, sent: m.picked_qty ?? 0 }]),
      ),
    [moves.data],
  );
  const driver = users.data?.find((u) => u.id === plan.data?.driver_user_id)?.name;
  const movesById = useMemo(() => new Map((moves.data ?? []).map((m) => [m.id, m])), [moves.data]);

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

  const exceptionsPanel = exceptions.length ? (
    <Exceptions
      items={exceptions}
      changes={p?.changes ?? []}
      shop={names.shop}
      item={names.item}
      locale={locale}
      demo={a.demo}
      pickedUp={pickedUp}
    />
  ) : null;
  // Drafts, moves and failures are secondary reads: if one fails, say so with a retry, never show it as "none".
  // So is a failed re-read of the plan itself: the stops below are then the last ones read, not live.
  const secondaryFailed = plan.isError || docs.isError || failures.isError || moves.isError;
  const secondaryNote = secondaryFailed ? (
    <Panel>
      <ErrorState onRetry={() => void Promise.all([plan.refetch(), docs.refetch(), failures.refetch(), moves.refetch()])} />
    </Panel>
  ) : null;

  return (
    <div className="mx-auto flex max-w-screen-2xl flex-col gap-6 pt-6">
      <PageHead
        title={t("title")}
        subtitle={
          <>
            {p
              ? t("subtitle", { date: longDate(p.run_on, locale), version: p.version })
              : plan.isSuccess
                ? t("subtitleNone")
                : null}
            {p && driver ? ` · ${t("assigned", { driver })}` : null}
          </>
        }
      />
      {!a.routeId ? (
        <Panel>
          <EmptyState icon={Truck} title={t("noRoute")} />
        </Panel>
      ) : plan.isLoadingError || names.isError ? (
        <Panel>
          <ErrorState onRetry={() => void Promise.all([plan.refetch(), names.retry()])} />
        </Panel>
      ) : plan.isPending || !names.ready ? (
        <Panel className="p-5">
          <Skeleton className="h-96 w-full" />
        </Panel>
      ) : !p ? (
        <Panel>
          <EmptyState icon={Truck} title={t("noPlan")} body={t("noPlanBody")} />
        </Panel>
      ) : (
        <div className="flex max-w-screen-2xl flex-col gap-6">
          {secondaryNote}
          {exceptionsPanel}
          {stops.length === 0 ? (
            <Panel>
              <EmptyState icon={Truck} title={t("noStops", { version: p.version })} body={t("noStopsBody")} />
            </Panel>
          ) : (
            <Panel aria-labelledby="stops-title">
              <PanelHeader
                id="stops-title"
                title={t("stopsTitle")}
                subtitle={
                  inVan > 0
                    ? `${t("stopsSub", { pickups, drops: stops.length - pickups })} · ${t("inVan", { units: inVan })}`
                    : t("stopsSub", { pickups, drops: stops.length - pickups })
                }
              />
              <ol className="grid grid-cols-1 border-t border-outline-variant lg:grid-cols-2">
                {stops.map((s) => (
                  <StopRow
                    key={s.id}
                    stop={s}
                    shop={names.shop(s.shop_id)}
                    shopName={names.shop}
                    movesById={movesById}
                    docsByMove={docsByMove}
                    short={short}
                    locale={locale}
                  />
                ))}
              </ol>
              <p className="border-t border-outline-variant px-5 py-3 text-body-small text-on-surface-variant">
                {t("confirmNote")}
              </p>
            </Panel>
          )}
        </div>
      )}
    </div>
  );
}

/** Stops the van couldn't finish, in ink with an icon: a fact the driver reported, not the agent's judgement. */
function Exceptions({
  items,
  changes,
  shop,
  item,
  locale,
  demo,
  pickedUp,
}: {
  items: StopFailure[];
  changes: RouteChangeOut[];
  shop: (id: string) => string;
  item: (id: string) => string;
  locale: Locale;
  demo: boolean;
  pickedUp: Set<string>;
}) {
  const t = useTranslations("delivery");
  return (
    <Panel aria-labelledby="exceptions-title">
      <PanelHeader id="exceptions-title" title={t("exceptionsTitle")} />
      <ul className="flex flex-col">
        {items.map((f) => {
          // The moves its owners were asked about: now, or when the move's other stop failed first (task c4).
          const asked = askedMoves(f);
          // Only the change asked for this failure's day: a move can fail again later, on its new day.
          const mine = changes.filter((c) => asked.includes(c.move_id) && c.from_run_on === f.runOn);
          const line = failureLine(f);
          return (
            <li key={f.id} className="flex gap-3 border-t border-outline-variant px-5 py-3">
              <TriangleAlert aria-hidden className="mt-0.5 size-5 shrink-0 text-on-surface" />
              <div className="flex min-w-0 flex-col gap-1">
                <p className="text-title-small text-on-surface">
                  {t("exceptionLine", {
                    shop: shop(f.shopId),
                    reason: t(
                      `reason.${REASONS.has(f.reason) ? (f.reason as "shop_closed" | "owner_absent" | "owner_refused" | "other") : "other"}`,
                    ),
                    time: clock(f.at, locale),
                  })}
                </p>
                {line === "asked" ? (
                  <ChangeSummary
                    failure={f}
                    changes={mine}
                    shop={shop}
                    item={item}
                    locale={locale}
                    demo={demo}
                    pickedUp={pickedUp}
                  />
                ) : line === "moved" && f.nextVisitOn ? (
                  // Reported before task c3: the moves went to the next van at once.
                  <p className="text-body-medium text-on-surface-variant">
                    {t("exceptionAfter", {
                      moved: f.rescheduled,
                      date: shortDate(f.nextVisitOn, locale),
                      cancelled: f.cancelled,
                    })}
                  </p>
                ) : (
                  <p className="text-body-medium text-on-surface-variant">
                    {t("exceptionCancelled", { cancelled: f.cancelled })}
                  </p>
                )}
                {line === "asked" && f.cancelled ? (
                  <p className="text-body-medium text-on-surface-variant">
                    {t("change.cancelledFirst", { cancelled: f.cancelled })}
                  </p>
                ) : null}
              </div>
            </li>
          );
        })}
      </ul>
    </Panel>
  );
}

/** Where a failed stop's new van day stands: one line for the stop, then each move and both owners' answers. */
function ChangeSummary({
  failure,
  changes,
  shop,
  item,
  locale,
  demo,
  pickedUp,
}: {
  failure: StopFailure;
  changes: RouteChangeOut[];
  shop: (id: string) => string;
  item: (id: string) => string;
  locale: Locale;
  demo: boolean;
  pickedUp: Set<string>;
}) {
  const t = useTranslations("delivery");
  // No answers to read (not loaded yet): say what was asked, never guess a state.
  const state = topState(changes);
  const Icon = state ? CHANGE_ICON[state] : Hourglass;
  const to = changes[0]?.to_run_on ?? failure.nextVisitOn ?? failure.runOn;
  const from = changes[0]?.from_run_on ?? failure.runOn;
  const saidNo = [
    ...new Set(changes.flatMap((c) => c.answers.filter((x) => x.status === "declined").map((x) => shop(x.shop_id)))),
  ];
  // Goods already in the van stay there after a No: the office decides, the agent never cancels them.
  const inVan = changes.some((c) => c.state === state && pickedUp.has(c.move_id));
  const line = !state
    ? t("change.asked", { date: shortDate(to, locale) })
    : state === "waiting_owners"
      ? t("change.waiting", { date: shortDate(to, locale) })
      : state === "approved"
        ? t("change.approved", { date: shortDate(to, locale) })
        : state === "declined"
          ? t(inVan ? "change.declinedInVan" : "change.declined", {
              shops: saidNo.join(", "),
              date: shortDate(from, locale),
            })
          : state === "expired"
            ? t(inVan ? "change.expiredInVan" : "change.expired", { date: shortDate(from, locale) })
            : t("change.cancelled");
  return (
    <div className="flex flex-col gap-2">
      <p className="flex items-start gap-1.5 text-body-medium text-on-surface">
        <Icon aria-hidden className="mt-0.5 size-4 shrink-0" />
        <span>{line}</span>
      </p>
      {changes.length ? (
        <ul className="flex flex-col gap-2">
          {changes.map((c) => (
            <li key={c.move_id} className="flex flex-col gap-1 text-body-medium text-on-surface-variant">
              <span className="tabular-figures text-on-surface">
                {t("itemLine", { qty: c.qty, name: item(c.item_id) })}
              </span>
              <span className="flex flex-wrap items-center gap-x-4 gap-y-1">
                {c.answers.map((x) => (
                  <span key={x.request_id} className="inline-flex flex-wrap items-center gap-1.5">
                    {t(x.simulated ? "change.answerLineDemo" : "change.answerLine", {
                      shop: shop(x.shop_id),
                      answer: t(`change.answer.${answerKey(x.status)}`),
                    })}
                    {demo && c.state === "waiting_owners" && x.status === "pending" ? (
                      <SimulateChangeAnswer requestId={x.request_id} qty={c.qty} shop={shop(x.shop_id)} />
                    ) : null}
                  </span>
                ))}
              </span>
            </li>
          ))}
        </ul>
      ) : null}
    </div>
  );
}

/** Demo mode only: answer a new-van-day question for an owner with no phone at hand (Simulated, as the admin's). */
function SimulateChangeAnswer({ requestId, qty, shop }: { requestId: string; qty: number; shop: string }) {
  const t = useTranslations("delivery");
  const tc = useTranslations("common");
  const answer = useSimulateAnswer();
  // One key per answer: pressing it again after a lost response replays it instead of conflicting.
  const keys = useRef(new Map<number, string>());
  const send = (acceptedQty: number) => {
    const key = keys.current.get(acceptedQty) ?? idempotencyKey();
    keys.current.set(acceptedQty, key);
    answer.mutate({ requestId, acceptedQty, key });
  };
  // Compact on purpose: one Yes and one No beside the owner's name, both saying who and Simulated to a screen reader.
  return (
    <span className="inline-flex items-center gap-1">
      <Button
        variant="outline"
        aria-label={t("change.simYes", { shop })}
        onClick={() => send(qty)}
        disabled={answer.isPending}
      >
        <Check aria-hidden />
        {t("change.yes")}
      </Button>
      <Button
        variant="outline"
        aria-label={t("change.simNo", { shop })}
        onClick={() => send(0)}
        disabled={answer.isPending}
      >
        <X aria-hidden />
        {t("change.no")}
      </Button>
      <Tag className="border-dashed">{tc("simulated")}</Tag>
      {answer.isError ? (
        <span role="alert" className="text-body-small text-error">
          {t("change.simFailed")}
        </span>
      ) : null}
    </span>
  );
}

function StopRow({
  stop,
  shop,
  shopName,
  movesById,
  docsByMove,
  short,
  locale,
}: {
  stop: StopOut;
  shop: string;
  shopName: (id: string) => string;
  movesById: Map<string, MoveOut>;
  docsByMove: Map<string, DocumentOut[]>;
  short: Map<string, { got: number; sent: number }>;
  locale: Locale;
}) {
  const t = useTranslations("delivery");
  const td = useTranslations("documents");
  const items = stop.items as StopItem[];
  const key = (stop.status in STATUS ? stop.status : "pending") as StatusKey;
  const change = stop.change ?? null;
  const waiting = change?.state === "waiting_owners";
  const { icon: StatusIcon, tone } = waiting ? { icon: Hourglass, tone: "text-on-surface" } : STATUS[key];
  const ChangeIcon = change ? CHANGE_ICON[change.state] : null;
  const pickup = stop.action === "pick_up";
  const ActionIcon = pickup ? ArrowUpFromLine : ArrowDownToLine;
  const drafts = items.flatMap((i) => (i.move_id ? (docsByMove.get(i.move_id) ?? []) : []));
  const reason =
    stop.fail_reason && REASONS.has(stop.fail_reason) ? stop.fail_reason : stop.fail_reason ? "other" : null;
  return (
    <li className="grid grid-cols-[auto_minmax(0,1fr)] gap-x-4 gap-y-2 border-b border-outline-variant px-5 py-4 lg:odd:border-r">
      <span
        aria-hidden
        className="min-w-8 font-wide text-headline-small font-extrabold text-on-surface tabular-figures"
      >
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
            {waiting ? t("status.waiting_owners") : t(`status.${key}`)}
          </p>
        </div>
        <p className="flex items-center gap-1.5 text-label-large text-on-surface">
          <ActionIcon aria-hidden className="size-4" />
          {pickup ? t("pickUp") : t("drop")}
        </p>
        <ul className="flex flex-col text-body-medium text-on-surface">
          {items.map((i, n) => {
            const move = i.move_id ? movesById.get(i.move_id) : undefined;
            const counterparty = move ? shopName(pickup ? move.to_shop_id : move.from_shop_id) : null;
            const label = formatItemLabel(i.name ?? i.item_id ?? "");
            return (
              <li key={`${i.move_id ?? n}`} className="tabular-figures">
                {counterparty
                  ? t(pickup ? "itemTo" : "itemFrom", { qty: i.qty ?? 0, name: label, shop: counterparty })
                  : t("itemLine", { qty: i.qty ?? 0, name: label })}
              </li>
            );
          })}
        </ul>
        {stop.action === "drop"
          ? items.map((i) => {
              const s = i.move_id ? short.get(i.move_id) : undefined;
              return s ? (
                <p key={`short-${i.move_id}`} className="flex items-center gap-1.5 text-body-medium text-on-surface">
                  <TriangleAlert aria-hidden className="size-4 shrink-0" />
                  {t("countShort", { got: s.got, sent: s.sent, name: i.name ?? i.item_id ?? "" })}
                </p>
              ) : null;
            })
          : null}
        {reason ? (
          <p className="flex items-center gap-1.5 text-body-medium text-on-surface">
            <TriangleAlert aria-hidden className="size-4 shrink-0" />
            {t(`reason.${(REASONS.has(reason) ? reason : "other") as "shop_closed" | "owner_absent" | "owner_refused" | "other"}`)}
          </p>
        ) : null}
        {change && ChangeIcon ? (
          <p className="flex items-center gap-1.5 text-body-medium text-on-surface">
            <ChangeIcon aria-hidden className="size-4 shrink-0" />
            {change.state === "waiting_owners"
              ? t("change.stopWaiting", { date: shortDate(change.to_run_on, locale) })
              : change.state === "approved"
                ? t("change.stopApproved", { date: shortDate(change.to_run_on, locale) })
                : change.state === "cancelled"
                  ? t("change.cancelled")
                  : t("change.stopKept")}
          </p>
        ) : null}
        {drafts.length ? (
          <div className="flex flex-col gap-0.5 text-body-small text-on-surface-variant md:flex-row md:flex-wrap md:items-center md:gap-x-3">
            <span>{t("drafts")}</span>
            <span className="flex flex-wrap items-center gap-2">
              {drafts.map((d) => (
                <Link
                  key={d.id}
                  href={`/documents?doc=${d.id}`}
                  className="inline-flex min-h-touch-target items-center gap-1 rounded-small font-code text-label-large text-on-surface underline-offset-4 outline-none hover:underline focus-visible:ring-2 focus-visible:ring-ring"
                >
                  <FileText aria-hidden className="size-3.5" />
                  {t("draftLabel", { type: td(`type_${d.type}` as "type_credit_note"), number: d.number })}
                </Link>
              ))}
            </span>
          </div>
        ) : null}
      </div>
    </li>
  );
}
