"use client";

import { Check, Minus, Plus, UserRoundPen, X } from "lucide-react";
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
export function SimulateSheet({ cycle, shopName }: { cycle?: AgentCycleDetail; shopName: (id: string) => string }) {
  const t = useTranslations("book");
  const tc = useTranslations("common");
  const pending = (cycle?.requests ?? []).filter((r) => r.status === "pending");
  return (
    <Sheet>
      <SheetTrigger asChild>
        <Button variant="outline">
          <UserRoundPen aria-hidden />
          {t("simulate")}
          <Tag className="border-dashed">{tc("simulated")}</Tag>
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
          <ul className="flex flex-col">
            {pending.map((r) => (
              <AnswerRow key={r.id} r={r} shop={shopName(r.shop_id)} />
            ))}
          </ul>
        )}
      </SheetContent>
    </Sheet>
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
