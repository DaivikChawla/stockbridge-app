"use client";

import { Minus, Plus, Tags } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { useMemo, useState } from "react";

import { EmptyState, ErrorState } from "@/components/common/feedback";
import { Panel, PanelHeader } from "@/components/common/panel";
import { Tag } from "@/components/common/tag";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { decimal, rupees, type Locale } from "@/lib/format";
import { useCatalogue, useRouteId, useTwin } from "@/lib/queries";
import { checkScheme, DEFAULT_SCHEME, type SchemeResult, type ShopStock } from "@/lib/scheme";
import { cn } from "@/lib/utils";

import { PageHead } from "../agent/page-head";

const SELECT =
  "h-touch-target min-w-56 rounded-button border border-outline bg-card px-3 text-body-large text-on-surface outline-none focus-visible:ring-2 focus-visible:ring-ring";

/**
 * Scheme check (p65). One job: before a shop takes a salesman's "buy 12, get 1 free", see whether it sells in time.
 * It reads each shop's own counter sales from the route twin (the agent's numbers), and when one shop can't sell the
 * extra in time it splits it over the other sharing shops on the van route. The sum runs in the browser
 * (`lib/scheme.ts`); nothing is ordered from here.
 */
export function SchemePage() {
  const t = useTranslations("scheme");
  const routeId = useRouteId();
  const twin = useTwin(routeId);
  const catalogue = useCatalogue();

  if (!routeId) {
    return (
      <Shell>
        <EmptyState icon={Tags} title={t("noRoute")} />
      </Shell>
    );
  }
  if (twin.isError || catalogue.isError) {
    return (
      <Shell>
        <ErrorState onRetry={() => void Promise.all([twin.refetch(), catalogue.refetch()])} />
      </Shell>
    );
  }
  if (!twin.data || !catalogue.data) {
    return (
      <Shell>
        <Skeleton className="h-96 w-full" />
      </Shell>
    );
  }
  if (!twin.data.rates_shown) {
    return (
      <Shell>
        <EmptyState icon={Tags} title={t("noRates")} body={t("noRatesBody")} />
      </Shell>
    );
  }
  return (
    <Shell>
      <Check key={routeId} twin={twin.data} catalogue={catalogue.data} />
    </Shell>
  );
}

function Shell({ children }: { children: React.ReactNode }) {
  const t = useTranslations("scheme");
  return (
    <div className="mx-auto flex max-w-screen-xl flex-col gap-6 pt-6">
      <PageHead title={t("title")} subtitle={t("subtitle")} />
      {children}
    </div>
  );
}

type Twin = NonNullable<ReturnType<typeof useTwin>["data"]>;
type Catalogue = NonNullable<ReturnType<typeof useCatalogue>["data"]>;

function Check({ twin, catalogue }: { twin: Twin; catalogue: Catalogue }) {
  const t = useTranslations("scheme");
  const items = useMemo(() => {
    const sold = new Set(twin.cells.filter((c) => (c.rate_per_day ?? 0) > 0).map((c) => c.item_id));
    return catalogue.filter((i) => i.active && sold.has(i.id)).sort((a, b) => a.name.localeCompare(b.name));
  }, [twin, catalogue]);
  const shops = useMemo(() => [...twin.shops].sort((a, b) => a.name.localeCompare(b.name)), [twin]);

  const [itemId, setItemId] = useState(items[0]?.id ?? "");
  const [shopId, setShopId] = useState(shops[0]?.shop_id ?? "");
  const [buy, setBuy] = useState(DEFAULT_SCHEME.buy);
  const [free, setFree] = useState(DEFAULT_SCHEME.free);
  const [times, setTimes] = useState(DEFAULT_SCHEME.times);
  const item = items.find((i) => i.id === itemId);
  const [shelf, setShelf] = useState<number | null>(null);
  const shelfLife = shelf ?? item?.shelf_life_days ?? 90;

  if (!item || shops.length === 0) return <EmptyState icon={Tags} title={t("noItems")} />;

  const stockOf = (sid: string): ShopStock => {
    const s = twin.shops.find((x) => x.shop_id === sid)!;
    const cell = twin.cells.find((c) => c.shop_id === sid && c.item_id === item.id);
    return { shopId: sid, name: s.name, stock: cell?.stock ?? 0, ratePerDay: cell?.rate_per_day ?? null, sharing: s.sharing };
  };
  const shop = stockOf(shopId);
  const others = twin.shops.filter((s) => s.shop_id !== shopId).map((s) => stockOf(s.shop_id));
  const r = checkScheme(
    { buy, free, times, shelfLifeDays: shelfLife, marginDays: twin.policy.min_sell_days, leadDays: twin.policy.lead_days },
    shop,
    others,
  );

  return (
    <>
      <Panel aria-labelledby="scheme-inputs">
        <PanelHeader id="scheme-inputs" title={t("inputsTitle")} subtitle={t("inputsSub")} />
        <div className="flex flex-wrap items-end gap-x-8 gap-y-4 px-5 pb-5">
          <label className="flex flex-col gap-1">
            <span className="text-title-small text-on-surface-variant">{t("shop")}</span>
            <select value={shopId} onChange={(e) => setShopId(e.target.value)} className={SELECT}>
              {shops.map((s) => (
                <option key={s.shop_id} value={s.shop_id}>
                  {s.name}
                </option>
              ))}
            </select>
          </label>
          <label className="flex flex-col gap-1">
            <span className="text-title-small text-on-surface-variant">{t("item")}</span>
            <select
              value={itemId}
              onChange={(e) => {
                setItemId(e.target.value);
                setShelf(null);
              }}
              className={SELECT}
            >
              {items.map((i) => (
                <option key={i.id} value={i.id}>
                  {i.name} {i.pack}
                </option>
              ))}
            </select>
          </label>
          <Stepper label={t("buy")} value={String(buy)} onChange={setBuy} min={1} max={48} />
          <Stepper label={t("free")} value={String(free)} onChange={setFree} min={0} max={12} />
          <Stepper label={t("times")} value={String(times)} onChange={setTimes} min={1} max={10} />
          <Stepper
            label={t("shelfLife")}
            value={t("days", { count: shelfLife })}
            onChange={(v) => setShelf(v)}
            current={shelfLife}
            min={7}
            max={730}
            downStep={shelfLife > 90 ? 30 : 7}
            upStep={shelfLife >= 90 ? 30 : 7}
          />
        </div>
        <p className="border-t border-rule px-5 py-3 text-body-medium text-on-surface-variant">
          {t("howNote", { margin: twin.policy.min_sell_days, lead: twin.policy.lead_days })}
        </p>
      </Panel>
      <Result r={r} shop={shop} mrpPaise={item.mrp_paise} windowDays={twin.policy.rate_window_days} />
    </>
  );
}

function Stepper({
  label,
  value,
  onChange,
  current,
  min,
  max,
  stepBy = 1,
  downStep = stepBy,
  upStep = stepBy,
}: {
  label: string;
  value: string;
  onChange: (v: number) => void;
  current?: number;
  min: number;
  max: number;
  stepBy?: number;
  downStep?: number;
  upStep?: number;
}) {
  const t = useTranslations("scheme");
  const n = current ?? Number(value);
  return (
    <div role="group" aria-label={label} className="flex flex-col gap-1">
      <span className="text-title-small text-on-surface-variant">{label}</span>
      <span className="inline-flex items-center gap-2">
        <Button variant="outline" size="icon" aria-label={t("less", { what: label })} onClick={() => onChange(Math.max(min, n - downStep))} disabled={n <= min}>
          <Minus aria-hidden />
        </Button>
        <output aria-live="polite" className="min-w-20 text-center text-title-large text-on-surface tabular-figures">
          {value}
        </output>
        <Button variant="outline" size="icon" aria-label={t("more", { what: label })} onClick={() => onChange(Math.min(max, n + upStep))} disabled={n >= max}>
          <Plus aria-hidden />
        </Button>
      </span>
    </div>
  );
}

function Result({ r, shop, mrpPaise, windowDays }: { r: SchemeResult; shop: ShopStock; mrpPaise: number; windowDays: number }) {
  const t = useTranslations("scheme");
  const locale = useLocale() as Locale;
  const tone = r.verdict === "take" ? "text-success" : r.verdict === "pool" ? "text-on-surface" : "text-munim";
  return (
    <Panel aria-labelledby="scheme-result">
      <PanelHeader id="scheme-result" title={t("resultTitle", { shop: shop.name })} action={<Tag icon={Tags}>{t("checkTag")}</Tag>} />
      <div className="flex flex-col gap-2 border-t border-rule px-5 py-4">
        <p className={cn("font-wide text-headline-small font-extrabold", tone)}>{t(`verdict.${r.verdict}`)}</p>
        {r.verdict === "unknown" ? (
          <p className="text-body-large text-on-surface-variant">{t("unknownBody")}</p>
        ) : (
          <>
            <p className="text-body-large text-on-surface">
              {t("sellsLine", {
                units: r.units,
                free: r.freeUnits,
                here: r.sellsHere,
                rate: decimal(shop.ratePerDay ?? 0, locale),
                stock: shop.stock,
              })}
            </p>
            {r.coverDays != null ? (
              <p className="text-body-large text-on-surface-variant">{t("coverLine", { days: Math.round(r.coverDays) })}</p>
            ) : null}
          </>
        )}
      </div>
      {r.leftover > 0 && r.verdict !== "unknown" ? (
        <div className="flex flex-col gap-2 border-t border-rule px-5 py-4">
          <h3 className="text-title-medium text-on-surface">{t("poolTitle", { units: r.leftover })}</h3>
          {r.pool.length > 0 ? (
            <ul className="flex flex-col gap-1">
              {r.pool.map((p) => (
                <li key={p.shopId} className="flex justify-between gap-4 text-body-large text-on-surface tabular-figures">
                  <span>{p.name}</span>
                  <span>{t("units", { count: p.units })}</span>
                </li>
              ))}
            </ul>
          ) : (
            <p className="text-body-large text-on-surface-variant">{t("noRoom")}</p>
          )}
          {r.stillExpire > 0 ? (
            <p className="text-body-large text-munim">
              {t("expireLine", { units: r.stillExpire, value: rupees(r.stillExpire * mrpPaise, locale), free: rupees(r.freeUnits * mrpPaise, locale) })}
            </p>
          ) : null}
        </div>
      ) : null}
      {r.verdict === "skip" && r.bestTimes > 0 ? (
        <p className="border-t border-rule px-5 py-3 text-body-large text-on-surface">{t("bestLine", { count: r.bestTimes })}</p>
      ) : null}
      <p className="border-t border-rule px-5 py-3 text-body-medium text-on-surface-variant">{t("limits", { window: windowDays })}</p>
    </Panel>
  );
}
