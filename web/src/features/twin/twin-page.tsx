"use client";

import { AnimatePresence, motion } from "motion/react";
import { Boxes, Zap } from "lucide-react";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useLocale, useTranslations } from "next-intl";
import { useCallback, useMemo, useState } from "react";

import { EmptyState, ErrorState } from "@/components/common/feedback";
import { Panel } from "@/components/common/panel";
import { PIN_STATES, STATE_STYLE } from "@/components/common/states";
import { Segmented } from "@/components/paper/segmented";
import { Skeleton } from "@/components/ui/skeleton";
import { clock, type Locale } from "@/lib/format";
import { liveStore } from "@/lib/live/use-route-live";
import { useCatalogue, useRouteId, useShops, useTwin } from "@/lib/queries";
import { buildGrid } from "@/lib/twin";
import { cn } from "@/lib/utils";
import { dashboardSprings } from "@/styles/motion";

import { ShopDrawer } from "./shop-drawer";
import { TwinGrid } from "./twin-grid";

export function TwinPage() {
  const t = useTranslations();
  const routeId = useRouteId();
  const twin = useTwin(routeId);
  const shops = useShops(routeId);
  const catalogue = useCatalogue();
  const params = useSearchParams();
  const router = useRouter();
  const path = usePathname();
  const shopParam = params.get("shop");
  // A ?shop= from another route (after a route switch) opens nothing.
  const shopId = twin.data?.shops.some((s) => s.shop_id === shopParam) ? shopParam : null;
  const itemId = params.get("item");

  const names = useMemo(
    () => Object.fromEntries((catalogue.data ?? []).map((c) => [c.id, `${c.name} ${c.pack}`])),
    [catalogue.data],
  );
  const grid = useMemo(() => (twin.data ? buildGrid(twin.data, names) : null), [twin.data, names]);
  const [itemsView, setItemsView] = useState<"action" | "all">("action");
  // "Needs action" (judge review D9): only the items and shops with a lot that won't sell, is refused, expired or
  // running out. "All items" is one tap away and shows the full matrix.
  const action = useMemo(() => {
    const items = new Set<string>();
    const shops = new Set<string>();
    if (!grid) return { items, shops };
    for (const s of grid.shops) {
      for (const it of grid.items) {
        const st = grid.at(s.shop_id, it.id)?.state;
        if (st === "wont_sell" || st === "claim" || st === "expired" || st === "running_out") {
          items.add(it.id);
          shops.add(s.shop_id);
        }
      }
    }
    return { items, shops };
  }, [grid]);
  const actionItemIds = action.items;
  const shownGrid = useMemo(() => {
    if (!grid || itemsView === "all" || action.items.size === 0) return grid;
    return {
      ...grid,
      items: grid.items.filter((it) => action.items.has(it.id)),
      shops: grid.shops.filter((s) => action.shops.has(s.shop_id)),
    };
  }, [grid, itemsView, action]);

  const setQuery = useCallback(
    (next: { shop?: string | null; item?: string | null }) => {
      const q = new URLSearchParams(params.toString());
      for (const [k, v] of Object.entries(next)) {
        if (v) q.set(k, v);
        else q.delete(k);
      }
      const s = q.toString();
      router.replace(s ? `${path}?${s}` : path, { scroll: false });
    },
    [params, router, path],
  );

  return (
    <div className="mx-auto flex max-w-screen-2xl flex-col gap-4 pt-6">
      <header className="flex flex-wrap items-end justify-between gap-3 border-b border-outline-variant bg-background pt-2 pb-5">
        <div>
          <h1 className="text-headline-medium text-on-surface">{t("twin.title")}</h1>
          <p className="mt-1 flex flex-wrap items-center gap-2 text-body-large text-on-surface-variant">
            {t("twin.subtitle")}
          </p>
        </div>
        {grid && grid.items.length > 0 && actionItemIds.size > 0 ? (
          <Segmented
            label={t("lots.filterLabel")}
            value={itemsView}
            options={[
              { value: "action", label: t("twin.filterAction"), count: actionItemIds.size },
              { value: "all", label: t("twin.filterAll", { count: grid.items.length }) },
            ]}
            onChange={setItemsView}
          />
        ) : null}
      </header>

      <div className="flex flex-wrap items-center justify-between gap-x-6 gap-y-2">
        <ul aria-label={t("twin.legend")} className="flex flex-wrap gap-x-4 gap-y-1 text-body-small text-on-surface-variant">
          {[...PIN_STATES, "expired" as const].map((st) => {
            const Icon = STATE_STYLE[st].icon;
            return (
              <li key={st} className="inline-flex items-center gap-1.5">
                <span className={cn("flex size-5 items-center justify-center rounded-full", STATE_STYLE[st].pin)}>
                  <Icon aria-hidden className="size-3" />
                </span>
                {t(`state.${st}`)}
              </li>
            );
          })}
        </ul>
        <LastSale names={names} shopName={(id) => twin.data?.shops.find((s) => s.shop_id === id)?.name ?? ""} />
      </div>

      {twin.data && !twin.data.rates_shown ? (
        <p className="text-body-medium text-on-surface-variant">{t("twin.noRates")}</p>
      ) : null}

      {twin.isLoadingError ? (
        <Panel>
          <ErrorState onRetry={() => void twin.refetch()} />
        </Panel>
      ) : !shownGrid ? (
        <GridSkeleton />
      ) : shownGrid.shops.length === 0 || shownGrid.items.length === 0 ? (
        <Panel>
          <EmptyState icon={Boxes} title={t("twin.empty")} body={t("twin.emptyBody")} />
        </Panel>
      ) : (
        <TwinGrid
          grid={shownGrid}
          ratesShown={twin.data!.rates_shown}
          onOpen={(shop, item) => setQuery({ shop, item: item ?? null })}
        />
      )}

      <p className="text-body-small text-on-surface-variant">{t("twin.privacy")}</p>

      {twin.data && grid ? (
        <ShopDrawer
          twin={twin.data}
          grid={grid}
          shop={shops.data?.find((s) => s.id === shopId)}
          shopId={shopId}
          itemId={itemId}
          onItem={(item) => setQuery({ item })}
          onClose={() => setQuery({ shop: null, item: null })}
        />
      ) : null}
    </div>
  );
}

/** "Live · 10:47 Sri Sai Super Mart sold 3 Parle-G": the newest sale on the route, as it arrives. */
function LastSale({ names, shopName }: { names: Record<string, string>; shopName: (id: string) => string }) {
  const t = useTranslations("live");
  const locale = useLocale() as Locale;
  const { lastSale, status } = liveStore.use();
  const text = lastSale
    ? t("lastSale", {
        time: clock(lastSale.at, locale),
        shop: shopName(lastSale.shopId),
        items: lastSale.items.map((i) => `${i.qty} ${names[i.item_id] ?? i.item_id}`).join(", "),
      })
    : t("waitingForSale");
  return (
    <p aria-live="polite" className="inline-flex min-h-8 items-center gap-1.5 text-body-medium text-on-surface-variant">
      <Zap aria-hidden className={cn("size-4", status === "live" ? "text-tertiary" : "text-outline")} />
      <span className="text-label-large text-on-surface">{t(status)}</span>
      <AnimatePresence mode="popLayout" initial={false}>
        <motion.span
          key={text}
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={dashboardSprings.effectsDefault}
        >
          · {text}
        </motion.span>
      </AnimatePresence>
    </p>
  );
}

function GridSkeleton() {
  const t = useTranslations("common");
  return (
    <div aria-busy="true" aria-label={t("loading")} className="rounded-card border border-outline-variant bg-card p-3">
      {Array.from({ length: 6 }, (_, r) => (
        <div key={r} className="grid grid-cols-[12rem_repeat(5,minmax(0,1fr))] gap-2 py-2">
          {Array.from({ length: 6 }, (_, c) => (
            <Skeleton key={c} className="h-20" />
          ))}
        </div>
      ))}
    </div>
  );
}
