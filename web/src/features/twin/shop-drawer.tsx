"use client";

import { useLocale, useTranslations } from "next-intl";
import { Bar, BarChart, Cell, ResponsiveContainer, XAxis } from "recharts";

import { STATE_STYLE } from "@/components/common/states";
import { SyntheticTag } from "@/components/common/tag";
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from "@/components/ui/sheet";
import type { RouteTwinOut, ShopOut } from "@/lib/api/types";
import { decimal, rupees, shortDate, type Locale } from "@/lib/format";
import { dailySeries, lotState, type Grid } from "@/lib/twin";
import { cn } from "@/lib/utils";

/** Chart height in px: the drawer's chart row (the --spacing-touch-target token × 4). */
const CHART_HEIGHT = 192;

/** A shop: lots by batch and expiry with their state, and 14 days of one item's sales (today counts live). */
export function ShopDrawer({
  twin,
  grid,
  shop,
  shopId,
  itemId,
  onItem,
  onClose,
}: {
  twin: RouteTwinOut;
  grid: Grid;
  shop?: ShopOut;
  shopId: string | null;
  itemId: string | null;
  onItem: (id: string) => void;
  onClose: () => void;
}) {
  const t = useTranslations();
  const locale = useLocale() as Locale;
  const twinShop = twin.shops.find((s) => s.shop_id === shopId);
  const lots = twin.lots.filter((l) => l.shop_id === shopId).sort((a, b) => a.item_name.localeCompare(b.item_name) || a.days_to_expiry - b.days_to_expiry);
  const sold = twin.cells.filter((c) => c.shop_id === shopId && (c.rate_per_day ?? 0) > 0);
  const chartItem = sold.find((c) => c.item_id === itemId) ?? [...sold].sort((a, b) => (b.rate_per_day ?? 0) - (a.rate_per_day ?? 0))[0];
  const itemName = (id: string) => grid.items.find((i) => i.id === id)?.name ?? id;
  const series = chartItem && shopId ? dailySeries(twin, shopId, chartItem.item_id) : [];

  return (
    <Sheet open={!!shopId} onOpenChange={(o) => !o && onClose()}>
      <SheetContent side="right" className="w-full overflow-y-auto bg-surface-container-low sm:max-w-md">
        <SheetHeader className="border-b border-outline-variant px-6 py-5">
          <SheetTitle className="text-headline-small text-on-surface">{twinShop?.name ?? shop?.name}</SheetTitle>
          <SheetDescription className="text-body-medium text-on-surface-variant">
            {shop ? `${shop.address} · ${t("drawer.budget", { amount: rupees(shop.weekly_budget_paise, locale) })}` : null}
          </SheetDescription>
        </SheetHeader>

        <div className="flex flex-col gap-6 px-6 py-5">
          {twinShop && !twinShop.sharing ? (
            <p className="text-body-medium text-on-surface-variant">{t("twin.notSharingBody")}</p>
          ) : null}

          <section aria-labelledby="lots-h">
            <h3 id="lots-h" className="text-title-medium text-on-surface">
              {t("drawer.lots")}
            </h3>
            {lots.length === 0 ? (
              <p className="mt-2 text-body-medium text-on-surface-variant">{t("drawer.noLots")}</p>
            ) : (
              <table className="mt-2 w-full border-collapse text-body-medium">
                <thead>
                  <tr className="border-b border-outline-variant text-left text-label-large text-on-surface-variant">
                    <th className="py-2 font-medium">{t("drawer.item")}</th>
                    <th className="py-2 text-right font-medium">{t("drawer.units")}</th>
                    <th className="py-2 text-right font-medium">{t("drawer.expires")}</th>
                    {twin.rates_shown ? <th className="py-2 text-right font-medium">{t("drawer.perDay")}</th> : null}
                  </tr>
                </thead>
                <tbody>
                  {lots.map((l) => {
                    const cell = twin.cells.find((c) => c.shop_id === l.shop_id && c.item_id === l.item_id);
                    const st = lotState(l, cell, twin.rates_shown);
                    const s = STATE_STYLE[st];
                    const Icon = s.icon;
                    return (
                      <tr key={l.lot_id} className="border-b border-outline-variant align-top last:border-b-0">
                        <td className="py-2.5 pr-2">
                          <span className="text-title-small text-on-surface">
                            {l.item_name} {l.pack}
                          </span>
                          <span className="block text-body-small text-on-surface-variant tabular-figures">{l.batch_code}</span>
                          {st !== "ok" && st !== "stock" ? (
                            <span className={cn("mt-1 inline-flex items-center gap-1 rounded-badge px-1.5 py-0.5 text-label-medium", s.container)}>
                              <Icon aria-hidden className="size-3.5" />
                              {t(`state.${st}`)}
                            </span>
                          ) : null}
                        </td>
                        <td className="py-2.5 text-right tabular-figures">{l.qty}</td>
                        <td className="py-2.5 text-right tabular-figures">{shortDate(l.expiry_on, locale)}</td>
                        {twin.rates_shown ? (
                          <td className="py-2.5 text-right tabular-figures">
                            {cell?.rate_per_day ? decimal(cell.rate_per_day, locale, 2) : "0"}
                          </td>
                        ) : null}
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            )}
          </section>

          {twin.rates_shown && chartItem ? (
            <section aria-labelledby="chart-h" className="flex flex-col gap-2">
              <div className="flex items-start justify-between gap-3">
                <div>
                  <h3 id="chart-h" className="text-title-medium text-on-surface">
                    {t("drawer.chartTitle", { item: itemName(chartItem.item_id) })}
                  </h3>
                  <p className="text-body-small text-on-surface-variant">
                    {t("drawer.chartSub", { rate: decimal(chartItem.rate_per_day ?? 0, locale, 2) })}
                  </p>
                </div>
                <SyntheticTag />
              </div>
              <label className="flex flex-col gap-1 text-label-large text-on-surface-variant">
                {t("drawer.chartPick")}
                <select
                  className="h-touch-target rounded-field border border-outline bg-surface-container-lowest px-3 text-body-large text-on-surface"
                  value={chartItem.item_id}
                  onChange={(e) => onItem(e.target.value)}
                >
                  {sold.map((c) => (
                    <option key={c.item_id} value={c.item_id}>
                      {itemName(c.item_id)}
                    </option>
                  ))}
                </select>
              </label>
              <figure aria-label={t("drawer.chartTitle", { item: itemName(chartItem.item_id) })}>
                <ResponsiveContainer width="100%" height={CHART_HEIGHT}>
                  <BarChart data={series} margin={{ top: 8, right: 0, bottom: 0, left: 0 }}>
                    <XAxis
                      dataKey="day"
                      tickLine={false}
                      axisLine={{ stroke: "var(--color-outline-variant)" }}
                      interval="preserveStartEnd"
                      tick={{ fill: "var(--color-on-surface-variant)", fontSize: 12 }}
                      tickFormatter={(d: string) => (d === twin.today ? t("drawer.today") : shortDate(d, locale))}
                    />
                    <Bar dataKey="qty" radius={[4, 4, 0, 0]} isAnimationActive={false}>
                      {series.map((p) => (
                        <Cell key={p.day} fill={p.today ? "var(--color-tertiary)" : "var(--color-primary)"} />
                      ))}
                    </Bar>
                  </BarChart>
                </ResponsiveContainer>
                <figcaption className="sr-only">
                  {series.map((p) => `${p.day}: ${p.qty}`).join(", ")}
                </figcaption>
              </figure>
            </section>
          ) : null}

          <p className="border-t border-outline-variant pt-4 text-body-small text-on-surface-variant">{t("twin.privacy")}</p>
        </div>
      </SheetContent>
    </Sheet>
  );
}
