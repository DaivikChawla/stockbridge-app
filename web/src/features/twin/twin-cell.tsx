"use client";

import { useLocale, useTranslations } from "next-intl";

import { STATE_STYLE } from "@/components/common/states";
import { decimal, shortDate, type Locale } from "@/lib/format";
import type { GridCell } from "@/lib/twin";
import { lotState, unsoldOf } from "@/lib/twin";
import { cn } from "@/lib/utils";

/**
 * One shop × item: its first lot by expiry (or the worst one), units with the state icon, expiry, batch, rate a day,
 * then days of stock or what is happening to it. A sold-out item that still sells shows 0 and the rate.
 */
export function TwinCell({ g, ratesShown, onOpen, label }: { g: GridCell; ratesShown: boolean; onOpen: () => void; label: string }) {
  const t = useTranslations();
  const locale = useLocale() as Locale;
  const state = g.state ?? "stock";
  const s = STATE_STYLE[state];
  const Icon = s.icon;
  const lot = g.lots.find((l) => lotState(l, g.cell, ratesShown) === state) ?? g.lots[0];
  const rate = g.cell?.rate_per_day;
  const rateText = rate ? t("common.perDay", { rate: decimal(rate, locale, 2) }) : null;
  const cover = g.cell?.days_of_cover;

  let status: string | null = null;
  if (lot?.risk === "claim") status = t("state.claim");
  else if (lot?.risk === "expired") status = t("state.expired");
  else if (lot?.risk && unsoldOf(lot)) status = t("twin.unsold", { count: unsoldOf(lot) });
  else if (lot && lot.reserved_qty > 0) status = t("twin.reserved", { count: lot.reserved_qty });
  else if (lot && cover !== null && cover !== undefined) status = t("common.daysStock", { days: decimal(cover, locale) });

  return (
    <button
      type="button"
      onClick={onOpen}

      className={cn(
        "flex h-full w-full flex-col gap-0.5 rounded-small border border-outline-variant p-2 text-left text-body-small outline-none transition-colors duration-(--sb-duration-short) hover:border-outline focus-visible:ring-2 focus-visible:ring-ring",
        state === "running_out" ? "border-error/45 bg-error-container/35 text-on-surface" : s.container,
      )}
    >
      <span className="sr-only">
        {label}. {t(`state.${state}`)}.{" "}
      </span>
      <span className="flex items-baseline justify-between gap-2">
        <span className="inline-flex items-center gap-1 text-title-medium tabular-figures">
          <Icon aria-hidden className={cn("size-4 self-center", state === "ok" || state === "stock" ? s.ink : "")} />
          {g.cell?.stock ?? g.lots.reduce((n, l) => n + l.qty, 0)}
        </span>
        {lot ? <span className="text-label-medium tabular-figures">{shortDate(lot.expiry_on, locale)}</span> : null}
      </span>
      {lot ? (
        <span className="tabular-figures">
          {lot.batch_code}
          {rateText ? ` · ${rateText}` : ""}
        </span>
      ) : (
        <span>{t("twin.noneInStock")}</span>
      )}
      {!lot && rateText ? <span className="tabular-figures">{rateText}</span> : null}
      {status ? <span className="font-medium">{status}</span> : null}
      {g.lots.length > 1 ? <span className="text-label-small">{t("twin.moreLots", { count: g.lots.length - 1 })}</span> : null}
    </button>
  );
}
