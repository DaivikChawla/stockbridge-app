"use client";

import { Check, CheckCheck, LoaderCircle, Minus, Plus, UserRoundPen, X } from "lucide-react";
import { useTranslations } from "next-intl";
import { useState, useRef } from "react";

import { Tag } from "@/components/common/tag";
import { Button } from "@/components/ui/button";
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle, SheetTrigger } from "@/components/ui/sheet";
import type { AgentCycleDetail, RequestOut } from "@/lib/api/types";
import { idempotencyKey } from "@/lib/api/client";
import { useSimulateAnswer } from "@/lib/queries";

/**
 * Demo mode only (prompt 28 item 5): answer for owners when no second phone is at hand. Labelled Simulated
 * everywhere; the server records each answer as the admin's, never as the owner's consent.
 */
export function SimulateSheet({
  cycle,
  shopName,
  primary = false,
}: {
  cycle?: AgentCycleDetail;
  shopName: (id: string) => string;
  /** The main button when answering is the next step (the route book's "Start here" line). */
  primary?: boolean;
}) {
  const t = useTranslations("book");
  const tc = useTranslations("common");
  const [open, setOpen] = useState(false);
  // One lock for the whole sheet: a row's answer and "Say yes to all" never run at once.
  const [busy, setBusy] = useState(false);
  // Set once an answer goes in from this sheet; the sheet closes itself when the plan has settled (D1).
  const [answered, setAnswered] = useState(false);
  const pending = (cycle?.requests ?? []).filter((r) => r.status === "pending");
  // Between rounds the agent re-plans: no question waits for a moment, then the next round's arrive.
  const replanning = !!cycle && (cycle.status === "pending" || cycle.status === "running");
  const settled = answered && !busy && pending.length === 0 && !replanning;
  if (settled && open) {
    // The last answer is in and the plan has settled: close, the book behind shows the result (D1).
    setOpen(false);
    setAnswered(false);
  }
  const onOpenChange = (next: boolean) => {
    if (!next && busy) return; // answers are still going in: keep their progress on screen
    setOpen(next);
    if (!next) setAnswered(false);
  };
  const lock = { busy, setBusy, onAnswered: () => setAnswered(true) };
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetTrigger asChild>
        <Button variant={primary ? "default" : "outline"} disabled={pending.length === 0 && !open}>
          <UserRoundPen aria-hidden />
          {t("simulate")}
          <Tag className={primary ? "border-dashed border-on-primary/60 bg-transparent text-on-primary" : "border-dashed"}>
            {tc("simulated")}
          </Tag>
        </Button>
      </SheetTrigger>
      <SheetContent side="right" className="w-full overflow-y-auto bg-card sm:max-w-md">
        <SheetHeader className="border-b border-outline-variant px-6 py-5">
          <SheetTitle className="flex flex-wrap items-center gap-2 text-headline-small text-on-surface">
            {t("simulateTitle")}
            <Tag className="border-dashed">{tc("simulated")}</Tag>
          </SheetTitle>
          <SheetDescription className="text-body-medium text-on-surface-variant">{t("simulateBody")}</SheetDescription>
        </SheetHeader>
        {pending.length === 0 ? (
          <p role="status" className="px-6 py-5 text-body-large text-on-surface-variant">
            {replanning ? t("simulateReplanning") : t("simulateNone")}
          </p>
        ) : (
          <>
            {/* Stays mounted while any question waits, so a failed last answer still shows its alert. */}
            <YesToAll pending={pending} shopName={shopName} {...lock} />
            <ul className="flex flex-col">
              {pending.map((r) => (
                <AnswerRow key={r.id} r={r} shop={shopName(r.shop_id)} {...lock} />
              ))}
            </ul>
          </>
        )}
      </SheetContent>
    </Sheet>
  );
}

/** The sheet-wide answer lock and the "an answer went in" signal, shared by every control in the sheet. */
type Lock = { busy: boolean; setBusy: (b: boolean) => void; onAnswered: () => void };

/**
 * "Say yes to all" (task 33c, D7) and the one-tap re-plan demo (judge round 2, D2): answers go one at a time through
 * the same approval path, each recorded as the admin's Simulated answer, never as an owner's. One at a time: each
 * answer may change the plan the next one lands on. Stops at the first failure.
 */
function YesToAll({
  pending,
  shopName,
  busy,
  setBusy,
  onAnswered,
}: {
  pending: RequestOut[];
  shopName: (id: string) => string;
} & Lock) {
  const t = useTranslations("book");
  const answer = useSimulateAnswer();
  const [progress, setProgress] = useState<{ done: number; total: number } | null>(null);
  const [failed, setFailed] = useState(false);
  const keys = useRef(new Map<string, string>());
  // A No from a receiving shop is the one that shows the re-plan: the agent looks for another taker and keeps the
  // givers' yes without asking again (agent service plan_input). A giver's No only withdraws that lot.
  const first = pending.find((r) => r.kind === "take");

  const sendAll = async () => {
    setBusy(true);
    setFailed(false);
    setProgress({ done: 0, total: pending.length });
    try {
      let done = 0;
      for (const r of pending) {
        const key = keys.current.get(r.id) ?? idempotencyKey();
        keys.current.set(r.id, key);
        await answer.mutateAsync({ requestId: r.id, acceptedQty: r.qty, key });
        onAnswered();
        done += 1;
        setProgress({ done, total: pending.length });
      }
    } catch {
      setFailed(true);
    } finally {
      setBusy(false);
      setProgress(null);
    }
  };

  const sendOneNo = async () => {
    if (!first) return;
    setBusy(true);
    setFailed(false);
    setProgress({ done: 0, total: 1 });
    try {
      const key = keys.current.get(`no:${first.id}`) ?? idempotencyKey();
      keys.current.set(`no:${first.id}`, key);
      await answer.mutateAsync({ requestId: first.id, acceptedQty: 0, key });
      onAnswered();
    } catch {
      setFailed(true);
    } finally {
      setBusy(false);
      setProgress(null);
    }
  };

  return (
    <div className="flex flex-col gap-3 border-b border-outline-variant px-6 py-4">
      <div className="flex flex-col gap-1.5">
        <Button onClick={() => void sendAll()} disabled={busy} className="self-start" aria-live="polite">
          {busy ? <LoaderCircle aria-hidden className="motion-safe:animate-spin" /> : <CheckCheck aria-hidden />}
          {progress && progress.total > 1
            ? t("simulateProgress", { done: progress.done, total: progress.total })
            : t("simulateYesAll", { count: pending.length })}
        </Button>
        <p className="text-body-small text-on-surface-variant">{t("simulateYesAllSub")}</p>
      </div>
      {first ? (
        <div className="flex flex-col gap-1 border-t border-rule pt-3">
          <Button
            variant="outline"
            onClick={() => void sendOneNo()}
            disabled={busy}
            className="h-auto min-h-touch-target self-start py-2 text-left whitespace-normal"
          >
            <X aria-hidden />
            {t("simulateOneNo")}
          </Button>
          <p className="text-body-small text-on-surface-variant">{t("simulateOneNoSub", { shop: shopName(first.shop_id) })}</p>
        </div>
      ) : null}
      {failed ? (
        <p role="alert" className="text-body-small text-error">
          {t("simulateFailed")}
        </p>
      ) : null}
    </div>
  );
}

function AnswerRow({ r, shop, busy, setBusy, onAnswered }: { r: RequestOut; shop: string } & Lock) {
  const t = useTranslations("book");
  const answer = useSimulateAnswer();
  const [only, setOnly] = useState(Math.max(1, r.qty - 1));
  const item = String((r.message_params as { item?: unknown }).item ?? "");
  // One idempotency key per answer: pressing the same answer again after a lost response replays it.
  const keys = useRef(new Map<number, string>());
  const disabled = busy;
  const send = async (acceptedQty: number) => {
    const key = keys.current.get(acceptedQty) ?? idempotencyKey();
    keys.current.set(acceptedQty, key);
    setBusy(true);
    try {
      await answer.mutateAsync({ requestId: r.id, acceptedQty, key });
      onAnswered();
    } catch {
      // answer.isError shows the alert under the row
    } finally {
      setBusy(false);
    }
  };
  // A take for more on top of a yes from an earlier round says so (p49): the shop is not asked about those again.
  const already = (r.message_params as { already_agreed?: unknown }).already_agreed;
  const question =
    r.kind === "take" && typeof already === "number" && already > 0
      ? t("simulateAskTakeMore", { shop, qty: r.qty, item, already })
      : t(r.kind === "give" ? "simulateAskGive" : "simulateAskTake", { shop, qty: r.qty, item });
  return (
    <li className="flex flex-col gap-3 border-b border-outline-variant px-6 py-4" aria-label={question}>
      <p className="text-title-medium text-on-surface">{question}</p>
      <div className="flex flex-wrap items-center gap-2">
        <Button onClick={() => void send(r.qty)} disabled={disabled}>
          <Check aria-hidden />
          {t("simulateYes")}
        </Button>
        {r.qty > 1 ? (
          <span className="inline-flex items-center rounded-button border border-outline">
            <Button
              size="icon"
              variant="ghost"
              aria-label={t("simulateFewer")}
              onClick={() => setOnly((n) => Math.max(1, n - 1))}
              disabled={only <= 1 || disabled}
            >
              <Minus aria-hidden />
            </Button>
            <Button variant="ghost" onClick={() => void send(only)} disabled={disabled}>
              <span className="tabular-figures">{t("simulateOnly", { qty: only })}</span>
            </Button>
            <Button
              size="icon"
              variant="ghost"
              aria-label={t("simulateMore")}
              onClick={() => setOnly((n) => Math.min(r.qty - 1, n + 1))}
              disabled={only >= r.qty - 1 || disabled}
            >
              <Plus aria-hidden />
            </Button>
          </span>
        ) : null}
        <Button variant="outline" onClick={() => void send(0)} disabled={disabled}>
          <X aria-hidden />
          {t("simulateNo")}
        </Button>
      </div>
      {answer.isError ? (
        <p role="alert" className="text-body-small text-error">
          {t("simulateFailed")}
        </p>
      ) : null}
    </li>
  );
}
