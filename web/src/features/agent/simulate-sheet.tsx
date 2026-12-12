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
  const pending = (cycle?.requests ?? []).filter((r) => r.status === "pending");
  return (
    <Sheet>
      <SheetTrigger asChild>
        <Button variant={primary ? "default" : "outline"}>
          <UserRoundPen aria-hidden />
          {t("simulate")}
          <Tag className={primary ? "border-dashed border-on-primary/60 bg-transparent text-on-primary" : "border-dashed"}>
            {tc("simulated")}
          </Tag>
        </Button>
      </SheetTrigger>
      <SheetContent side="right" className="w-full overflow-y-auto bg-surface-container-low sm:max-w-md">
        <SheetHeader className="border-b border-outline-variant px-6 py-5">
          <SheetTitle className="flex flex-wrap items-center gap-2 text-headline-small text-on-surface">
            {t("simulateTitle")}
            <Tag className="border-dashed">{tc("simulated")}</Tag>
          </SheetTitle>
          <SheetDescription className="text-body-medium text-on-surface-variant">{t("simulateBody")}</SheetDescription>
        </SheetHeader>
        {pending.length === 0 ? (
          <p className="px-6 py-5 text-body-large text-on-surface-variant">{t("simulateNone")}</p>
        ) : (
          <>
            {/* Stays mounted while any question waits, so a failed last answer still shows its alert. */}
            <YesToAll pending={pending} />
            <ul className="flex flex-col">
              {pending.map((r) => (
                <AnswerRow key={r.id} r={r} shop={shopName(r.shop_id)} />
              ))}
            </ul>
          </>
        )}
      </SheetContent>
    </Sheet>
  );
}

/**
 * "Say yes to all" (task 33c, D7): the same demo answer as each row's Yes, sent one at a time through the same
 * approval path (each recorded as the admin's Simulated answer, never as an owner's), so the plan settles in one tap.
 * One at a time, not all at once: each answer may change the plan the next one lands on. Stops at the first failure.
 */
function YesToAll({ pending }: { pending: RequestOut[] }) {
  const t = useTranslations("book");
  const answer = useSimulateAnswer();
  const [busy, setBusy] = useState(false);
  const [failed, setFailed] = useState(false);
  const keys = useRef(new Map<string, string>());
  const sendAll = async () => {
    setBusy(true);
    setFailed(false);
    try {
      for (const r of pending) {
        const key = keys.current.get(r.id) ?? idempotencyKey();
        keys.current.set(r.id, key);
        await answer.mutateAsync({ requestId: r.id, acceptedQty: r.qty, key });
      }
    } catch {
      setFailed(true);
    } finally {
      setBusy(false);
    }
  };
  return (
    <div className="flex flex-col gap-2 border-b border-outline-variant px-6 py-4">
      <Button onClick={() => void sendAll()} disabled={busy} className="self-start" aria-live="polite">
        {busy ? <LoaderCircle aria-hidden className="motion-safe:animate-spin" /> : <CheckCheck aria-hidden />}
        {t("simulateYesAll", { count: pending.length })}
      </Button>
      <p className="text-body-small text-on-surface-variant">{t("simulateYesAllSub")}</p>
      {failed ? (
        <p role="alert" className="text-body-small text-error">
          {t("simulateFailed")}
        </p>
      ) : null}
    </div>
  );
}

function AnswerRow({ r, shop }: { r: RequestOut; shop: string }) {
  const t = useTranslations("book");
  const answer = useSimulateAnswer();
  const [only, setOnly] = useState(Math.max(1, r.qty - 1));
  const item = String((r.message_params as { item?: unknown }).item ?? "");
  // One idempotency key per answer: pressing the same answer again after a lost response replays it.
  const keys = useRef(new Map<number, string>());
  const send = (acceptedQty: number) => {
    const key = keys.current.get(acceptedQty) ?? idempotencyKey();
    keys.current.set(acceptedQty, key);
    answer.mutate({ requestId: r.id, acceptedQty, key });
  };
  const question = t(r.kind === "give" ? "simulateAskGive" : "simulateAskTake", { shop, qty: r.qty, item });
  return (
    <li className="flex flex-col gap-3 border-b border-outline-variant px-6 py-4" aria-label={question}>
      <p className="text-title-medium text-on-surface">{question}</p>
      <div className="flex flex-wrap items-center gap-2">
        <Button onClick={() => send(r.qty)} disabled={answer.isPending}>
          <Check aria-hidden />
          {t("simulateYes")}
        </Button>
        {r.qty > 1 ? (
          <span className="inline-flex items-center rounded-button border border-outline">
            <Button
              size="icon"
              variant="ghost"
              aria-label={`${t("simulateOnly", { qty: only - 1 })}`}
              onClick={() => setOnly((n) => Math.max(1, n - 1))}
              disabled={only <= 1}
            >
              <Minus aria-hidden />
            </Button>
            <Button variant="ghost" onClick={() => send(only)} disabled={answer.isPending}>
              <span className="tabular-figures">{t("simulateOnly", { qty: only })}</span>
            </Button>
            <Button
              size="icon"
              variant="ghost"
              aria-label={`${t("simulateOnly", { qty: only + 1 })}`}
              onClick={() => setOnly((n) => Math.min(r.qty - 1, n + 1))}
              disabled={only >= r.qty - 1}
            >
              <Plus aria-hidden />
            </Button>
          </span>
        ) : null}
        <Button variant="outline" onClick={() => send(0)} disabled={answer.isPending}>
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
