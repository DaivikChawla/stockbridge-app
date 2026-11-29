"use client";

import { useVirtualizer } from "@tanstack/react-virtual";
import { EyeOff } from "lucide-react";
import { useTranslations } from "next-intl";
import { useRef } from "react";

import type { Grid } from "@/lib/twin";
import { cn } from "@/lib/utils";

import { TwinCell } from "./twin-cell";

/** First guess at a row's height before it is measured (the cell's four text lines plus padding, in px). */
const ROW_ESTIMATE = 112;

/**
 * Shops × items. Rows are virtualised (a route can grow to many shops); the shop column and the item header stay
 * put while the grid scrolls both ways. Each row is a CSS grid with the same template, so columns line up.
 */
export function TwinGrid({ grid, ratesShown, onOpen }: { grid: Grid; ratesShown: boolean; onOpen: (shopId: string, itemId?: string) => void }) {
  const t = useTranslations("twin");
  const scroller = useRef<HTMLDivElement>(null);
  // The virtualizer returns fresh functions each render by design; the compiler skips this component.
  // eslint-disable-next-line react-hooks/incompatible-library
  const rows = useVirtualizer({
    count: grid.shops.length,
    getScrollElement: () => scroller.current,
    estimateSize: () => ROW_ESTIMATE,
    overscan: 6,
  });
  const template = { gridTemplateColumns: `minmax(11rem, 13rem) repeat(${grid.items.length}, minmax(9rem, 1fr))` };

  return (
    <div
      ref={scroller}
      role="table"
      aria-rowcount={grid.shops.length + 1}
      aria-colcount={grid.items.length + 1}
      className="max-h-[calc(100dvh-16rem)] min-h-96 overflow-auto rounded-card border border-outline-variant bg-surface-container-lowest"
    >
      <div className="min-w-max">
        <div role="row" aria-rowindex={1} className="sticky top-0 z-20 grid gap-2 border-b border-outline-variant bg-surface-container-lowest px-3 py-3" style={template}>
          <div role="columnheader" className="sticky left-0 z-10 bg-surface-container-lowest text-title-small text-on-surface-variant">
            {t("shop")}
          </div>
          {grid.items.map((it) => (
            <div key={it.id} role="columnheader" className="text-title-small text-on-surface">
              {it.name}
            </div>
          ))}
        </div>
        <div className="relative" style={{ height: rows.getTotalSize() }}>
          {rows.getVirtualItems().map((v) => {
            const shop = grid.shops[v.index];
            return (
              <div
                key={shop.shop_id}
                ref={rows.measureElement}
                data-index={v.index}
                role="row"
                aria-rowindex={v.index + 2}
                className="absolute inset-x-0 grid gap-2 border-b border-outline-variant px-3 py-2 last:border-b-0"
                style={{ ...template, transform: `translateY(${v.start}px)` }}
              >
                <div role="rowheader" className="sticky left-0 z-10 bg-surface-container-lowest pr-2">
                  <button
                    type="button"
                    onClick={() => onOpen(shop.shop_id)}
                    aria-label={t("openShop", { shop: shop.name })}
                    className="flex min-h-touch-target w-full flex-col items-start rounded-small px-2 py-1 text-left outline-none hover:bg-on-surface/8 focus-visible:ring-2 focus-visible:ring-ring"
                  >
                    <span className="text-title-small text-on-surface">{shop.name}</span>
                    {!shop.sharing ? (
                      <span className="mt-0.5 inline-flex items-center gap-1 text-body-small text-on-surface-variant">
                        <EyeOff aria-hidden className="size-3.5" />
                        {t("notSharing")}
                      </span>
                    ) : null}
                  </button>
                </div>
                {grid.items.map((it) => {
                  const g = grid.at(shop.shop_id, it.id);
                  return (
                    <div key={it.id} role="cell" className={cn("min-h-20", !g && "rounded-small")}>
                      {g ? (
                        <TwinCell g={g} ratesShown={ratesShown} label={`${shop.name}, ${it.name}`} onOpen={() => onOpen(shop.shop_id, it.id)} />
                      ) : null}
                    </div>
                  );
                })}
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}
