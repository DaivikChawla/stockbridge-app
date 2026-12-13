"use client";

import { useVirtualizer } from "@tanstack/react-virtual";
import { EyeOff } from "lucide-react";
import { useTranslations } from "next-intl";
import { useRef } from "react";

import { Panel } from "@/components/common/panel";
import { STATE_STYLE } from "@/components/common/states";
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
  const t = useTranslations();
  const scroller = useRef<HTMLDivElement>(null);
  // The virtualizer returns fresh functions each render by design; the compiler skips this component.
  // eslint-disable-next-line react-hooks/incompatible-library
  const rows = useVirtualizer({
    count: grid.shops.length,
    getScrollElement: () => scroller.current,
    estimateSize: () => ROW_ESTIMATE,
    overscan: 6,
  });
  const template = { gridTemplateColumns: `minmax(11.5rem, 13.5rem) repeat(${grid.items.length}, minmax(9rem, 1fr))` };

  return (
    <>
      <ul className="flex flex-col gap-3 md:hidden">
        {grid.shops.map((shop) => {
          const st = grid.shopState(shop.shop_id) ?? "stock";
          const stStyle = STATE_STYLE[st];
          const Icon = stStyle.icon;
          const cells = grid.items
            .map((it) => ({ item: it, cell: grid.at(shop.shop_id, it.id) }))
            .filter((x) => !!x.cell);
          // With "Needs action" on, a shop with nothing to act on has no card on a phone (the table keeps its row).
          if (cells.length === 0) return null;
          return (
            <li key={shop.shop_id}>
              <Panel className="overflow-hidden">
                <button
                  type="button"
                  onClick={() => onOpen(shop.shop_id)}
                  aria-label={t("twin.openShop", { shop: shop.name })}
                  className="flex w-full items-center justify-between gap-3 border-b border-outline-variant px-4 py-3 text-left outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-inset"
                >
                  <span className="min-w-0">
                    <span className="block text-title-medium text-on-surface">{shop.name}</span>
                    {!shop.sharing ? (
                      <span className="mt-0.5 inline-flex items-center gap-1 text-body-small text-on-surface-variant">
                        <EyeOff aria-hidden className="size-3.5" />
                        {t("twin.notSharing")}
                      </span>
                    ) : null}
                  </span>
                  <span className={cn("inline-flex shrink-0 items-center gap-1.5 rounded-chip px-2.5 py-1 text-label-large", stStyle.container)}>
                    <Icon aria-hidden className="size-4" />
                    {t(`state.${st}`)}
                  </span>
                </button>
                <div className="grid grid-cols-1 gap-2 p-3 sm:grid-cols-2">
                  {cells.map(({ item, cell }) => (
                    <div key={item.id} className="flex flex-col gap-1">
                      <span aria-hidden className="text-title-small text-on-surface">
                        {item.name}
                      </span>
                      <TwinCell
                        g={cell!}
                        ratesShown={ratesShown}
                        label={`${shop.name}, ${item.name}`}
                        onOpen={() => onOpen(shop.shop_id, item.id)}
                      />
                    </div>
                  ))}
                </div>
              </Panel>
            </li>
          );
        })}
      </ul>
      <div
        ref={scroller}
        role="table"
        aria-rowcount={grid.shops.length + 1}
        aria-colcount={grid.items.length + 1}
        className="hidden max-h-[calc(100dvh-16rem)] min-h-96 overflow-auto rounded-card border border-outline-variant bg-card md:block"
      >
        <div className="min-w-max">
          <div role="row" aria-rowindex={1} className="sticky top-0 z-20 grid gap-2 border-b border-outline-variant bg-card py-3 pr-3" style={template}>
            <div
              role="columnheader"
              className="sticky left-0 z-10 border-r border-outline-variant bg-card pr-3 pl-5 text-title-small text-on-surface-variant"
            >
              {t("twin.shop")}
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
                  className="absolute inset-x-0 grid gap-2 border-b border-outline-variant py-2 pr-3 last:border-b-0"
                  style={{ ...template, transform: `translateY(${v.start}px)` }}
                >
                  <div
                    role="rowheader"
                    className="sticky left-0 z-10 border-r border-outline-variant bg-card pr-3 pl-3"
                  >
                    <button
                      type="button"
                      onClick={() => onOpen(shop.shop_id)}
                      aria-label={t("twin.openShop", { shop: shop.name })}
                      className="flex min-h-touch-target w-full flex-col items-start rounded-small px-2 py-1 text-left outline-none hover:bg-on-surface/8 focus-visible:ring-2 focus-visible:ring-ring"
                    >
                      <span className="text-title-small text-on-surface">{shop.name}</span>
                      {!shop.sharing ? (
                        <span className="mt-0.5 inline-flex items-center gap-1 text-body-small text-on-surface-variant">
                          <EyeOff aria-hidden className="size-3.5" />
                          {t("twin.notSharing")}
                        </span>
                      ) : null}
                    </button>
                  </div>
                  {grid.items.map((it) => {
                    const g = grid.at(shop.shop_id, it.id);
                    return (
                      <div key={it.id} role="cell" className="min-h-20">
                        {g ? (
                          <TwinCell g={g} ratesShown={ratesShown} label={`${shop.name}, ${it.name}`} onOpen={() => onOpen(shop.shop_id, it.id)} />
                        ) : (
                          <span className="flex h-full min-h-20 rounded-small border border-dashed border-outline-variant">
                            <span className="sr-only">{t("twin.noneInStock")}</span>
                          </span>
                        )}
                      </div>
                    );
                  })}
                </div>
              );
            })}
          </div>
        </div>
      </div>
    </>
  );
}
