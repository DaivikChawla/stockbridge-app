"use client";

import { Calculator, FlaskConical, Minus, Plus, RotateCcw } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { useState } from "react";

import { Panel, PanelHeader } from "@/components/common/panel";
import { SyntheticTag, Tag } from "@/components/common/tag";
import { Button } from "@/components/ui/button";
import type { Locale } from "@/lib/format";
import { lakh, metricByKey } from "@/lib/insights";
import { useEvals } from "@/lib/queries";
import {
  DEFAULTS,
  EXPIRY_PCT,
  FEE_PER_SHOP_MONTH,
  SALES_CR,
  SAVED_PCT,
  SHOPS,
  savings,
  simulatedSavedPct,
  step,
  type SavingsInput,
} from "@/lib/savings";
import { cn } from "@/lib/utils";

import { PageHead } from "../agent/page-head";

/**
 * Is it worth it for the distributor? (p63). One job: put in a distributor's own numbers and see what expiry costs
 * them, what Stockbridge would save and what the fee costs. The sum runs in the browser (`lib/savings.ts`); the one
 * measured figure, the share our simulation saved, comes from the committed evals. Every input says whose it is.
 */
export function SavingsPage() {
  const t = useTranslations("savings");
  const [input, setInput] = useState<SavingsInput>(DEFAULTS);
  const set = (p: Partial<SavingsInput>) => setInput((v) => ({ ...v, ...p }));
  const changed = JSON.stringify(input) !== JSON.stringify(DEFAULTS);

  return (
    <div className="mx-auto flex max-w-screen-xl flex-col gap-6 pt-6">
      <PageHead title={t("title")} subtitle={t("subtitle")} />
      <Panel aria-labelledby="inputs-title">
        <PanelHeader id="inputs-title" title={t("inputsTitle")} subtitle={t("inputsSub")} />
        <div className="flex flex-wrap items-end gap-x-8 gap-y-4 px-5 pb-5">
          <Stepper
            label={t("sales")}
            value={t("salesValue", { cr: input.salesCr })}
            onMinus={() => set({ salesCr: step(SALES_CR, input.salesCr as (typeof SALES_CR)[number], -1) })}
            onPlus={() => set({ salesCr: step(SALES_CR, input.salesCr as (typeof SALES_CR)[number], 1) })}
            minusDisabled={input.salesCr <= SALES_CR[0]}
            plusDisabled={input.salesCr >= SALES_CR[SALES_CR.length - 1]}
          />
          <Stepper
            label={t("shops")}
            value={String(input.activeShops)}
            onMinus={() => set({ activeShops: step(SHOPS, input.activeShops as (typeof SHOPS)[number], -1) })}
            onPlus={() => set({ activeShops: step(SHOPS, input.activeShops as (typeof SHOPS)[number], 1) })}
            minusDisabled={input.activeShops <= SHOPS[0]}
            plusDisabled={input.activeShops >= SHOPS[SHOPS.length - 1]}
          />
          <Stepper
            label={t("expiry")}
            value={t("pct", { pct: input.expiryPct })}
            onMinus={() => set({ expiryPct: step(EXPIRY_PCT, input.expiryPct as (typeof EXPIRY_PCT)[number], -1) })}
            onPlus={() => set({ expiryPct: step(EXPIRY_PCT, input.expiryPct as (typeof EXPIRY_PCT)[number], 1) })}
            minusDisabled={input.expiryPct <= EXPIRY_PCT[0]}
            plusDisabled={input.expiryPct >= EXPIRY_PCT[EXPIRY_PCT.length - 1]}
          />
          <Stepper
            label={t("saved")}
            value={t("pct", { pct: input.savedPct })}
            onMinus={() => set({ savedPct: step(SAVED_PCT, input.savedPct as (typeof SAVED_PCT)[number], -1) })}
            onPlus={() => set({ savedPct: step(SAVED_PCT, input.savedPct as (typeof SAVED_PCT)[number], 1) })}
            minusDisabled={input.savedPct <= SAVED_PCT[0]}
            plusDisabled={input.savedPct >= SAVED_PCT[SAVED_PCT.length - 1]}
          />
          {changed ? (
            <Button variant="ghost" onClick={() => setInput(DEFAULTS)}>
              <RotateCcw aria-hidden />
              {t("reset")}
            </Button>
          ) : null}
        </div>
        <ul className="flex flex-col gap-1 border-t border-rule px-5 py-3 text-body-medium text-on-surface-variant">
          <li>{t("expiryNote")}</li>
          <li>{t("feeNote", { fee: FEE_PER_SHOP_MONTH })}</li>
        </ul>
      </Panel>
      <Result input={input} />
      <Simulation />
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
  const t = useTranslations("savings");
  return (
    <div role="group" aria-label={label} className="flex flex-col gap-1">
      <span className="text-title-small text-on-surface-variant">{label}</span>
      <span className="inline-flex items-center gap-2">
        <Button variant="outline" size="icon" aria-label={t("less", { what: label })} onClick={onMinus} disabled={minusDisabled}>
          <Minus aria-hidden />
        </Button>
        <output aria-live="polite" className="min-w-24 text-center text-title-large text-on-surface tabular-figures">
          {value}
        </output>
        <Button variant="outline" size="icon" aria-label={t("more", { what: label })} onClick={onPlus} disabled={plusDisabled}>
          <Plus aria-hidden />
        </Button>
      </span>
    </div>
  );
}

/** Rupees as the deck writes them ("₹22.5 lakh"), with a true minus sign for a loss. */
function useLakh() {
  const t = useTranslations("savings");
  const locale = useLocale() as Locale;
  return (rupees: number) => {
    const text = t("lakh", { value: lakh(Math.abs(rupees), locale) });
    return rupees < 0 ? `−${text}` : text;
  };
}

/** The ledger: today's loss, the saving, the fee, and what is left, ruled like a khata page. */
function Result({ input }: { input: SavingsInput }) {
  const t = useTranslations("savings");
  const money = useLakh();
  const r = savings(input);
  const pays = r.net >= 0;
  const rows = [
    { key: "lossToday", value: r.lossToday, ink: "text-munim" },
    { key: "saving", value: r.saving, ink: "text-on-surface" },
    { key: "fee", value: r.fee, ink: "text-on-surface" },
  ] as const;
  return (
    <Panel aria-labelledby="result-title">
      <PanelHeader id="result-title" title={t("resultTitle")} action={<Tag icon={Calculator}>{t("estimateTag")}</Tag>} />
      <dl>
        {rows.map((row) => (
          <div key={row.key} className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-1 border-t border-rule px-5 py-3">
            <dt className="text-body-large text-on-surface">{t(row.key)}</dt>
            <dd className={cn("text-headline-small tabular-figures", row.ink)}>{money(row.value)}</dd>
          </div>
        ))}
        <div className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-1 border-t-4 border-double border-outline px-5 py-4">
          <dt className="text-title-large text-on-surface">{t("net")}</dt>
          <dd className={cn("font-wide text-headline-medium font-extrabold tabular-figures", pays ? "text-success" : "text-munim")}>
            {money(r.net)}
          </dd>
        </div>
      </dl>
      <div className="flex flex-col gap-1 border-t border-rule px-5 py-4">
        <p className="text-body-large text-on-surface">
          {pays ? t("pays", { multiple: r.multiple.toFixed(1) }) : t("doesNotPay")}
        </p>
        <p className="text-body-large text-on-surface-variant">
          {Number.isFinite(r.breakEvenPct)
            ? r.breakEvenPct > 100
              ? t("breakEvenNever")
              : t("breakEven", { pct: Math.ceil(r.breakEvenPct) })
            : t("breakEvenNoLoss")}
        </p>
      </div>
    </Panel>
  );
}

/** The one measured figure: how much of the expiry loss our distributor simulation saved, net of discounts. */
function Simulation() {
  const t = useTranslations("savings");
  const q = useEvals();
  const pct = simulatedSavedPct(metricByKey(q.data, "net_saved")?.value, metricByKey(q.data, "expired_value_baseline")?.value);
  if (pct == null) return null;
  return (
    <Panel aria-labelledby="sim-title" className="flex flex-col gap-2 p-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <h2 id="sim-title" className="text-title-large text-on-surface">
          {t("simTitle")}
        </h2>
        <SyntheticTag />
      </div>
      <p className="text-body-large text-on-surface">{t("simBody", { pct: Math.round(pct) })}</p>
      <p className="flex items-start gap-2 text-body-medium text-on-surface-variant">
        <FlaskConical aria-hidden className="mt-0.5 size-4 shrink-0" />
        {t("simLimits")}
      </p>
    </Panel>
  );
}
