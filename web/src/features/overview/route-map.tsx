"use client";

import "maplibre-gl/dist/maplibre-gl.css";

import * as maplibregl from "maplibre-gl";
import type { StyleSpecification } from "maplibre-gl";
import { Warehouse } from "lucide-react";
import { useTranslations } from "next-intl";
import { useEffect, useRef, useState } from "react";
import { createRoot, type Root } from "react-dom/client";

import { PIN_STATES, STATE_STYLE } from "@/components/common/states";
import type { RouteOut, ShopOut } from "@/lib/api/types";
import type { LotState } from "@/lib/twin";
import { cn } from "@/lib/utils";

/**
 * The route on a free OpenStreetMap raster base (no keys), with the required credit. Pins are HTML markers styled by
 * tokens, so colours follow the theme; each pin carries the state's icon and an accessible name.
 */
const OSM_STYLE: StyleSpecification = {
  version: 8,
  sources: {
    osm: {
      type: "raster",
      tiles: ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
      tileSize: 256,
      maxzoom: 19,
      attribution: '© <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noreferrer">OpenStreetMap</a> contributors',
    },
  },
  layers: [{ id: "osm", type: "raster", source: "osm", paint: { "raster-saturation": -0.7 } }],
};

/** Served from public/ (scripts/copy-map-worker.mjs); MapLibre can't find its own worker after bundling. */
maplibregl.setWorkerUrl("/vendor/maplibre-gl-worker.mjs");

/**
 * Map padding around the shops, in CSS px (multiples of the 16 px gutter). A pin hangs above its point (anchor
 * "bottom", icon plus name), so the top needs room for the pin's height as well; the sides leave room for a name.
 */
const FIT_PADDING = { top: 108, bottom: 48, left: 88, right: 88 };

type Pin = { shop: ShopOut; state: LotState | null; label: string };

export function RouteMap({ route, pins, onOpenShop }: { route: RouteOut; pins: Pin[]; onOpenShop: (id: string) => void }) {
  const t = useTranslations();
  const box = useRef<HTMLDivElement>(null);
  const map = useRef<maplibregl.Map | null>(null);
  const markers = useRef<{ marker: maplibregl.Marker; root: Root }[]>([]);
  const [mapStatus, setMapStatus] = useState<"loading" | "ready" | "error">("loading");
  // Fit the view once per route; live refetches redraw pins without undoing the user's pan and zoom.
  const fitted = useRef<string | null>(null);
  const fitBox = useRef<maplibregl.LngLatBounds | null>(null);
  const moved = useRef(false);

  const layoutLabels = () => {
    const m = map.current;
    if (!m) return;
    const placed: { x: number; y: number }[] = [];
    for (const { marker } of markers.current) {
      const el = marker.getElement();
      const label = el.querySelector<HTMLElement>("[data-pin-label]");
      if (!label) continue;
      const pt = m.project(marker.getLngLat());
      const hits = placed.some((p) => Math.abs(pt.x - p.x) < 92 && Math.abs(pt.y - p.y) < 34);
      label.classList.toggle("-translate-y-14", hits);
      label.classList.toggle("shadow-xs", true);
      placed.push({ x: pt.x, y: hits ? pt.y - 26 : pt.y });
    }
  };

  useEffect(() => {
    if (!box.current) return;
    const m = new maplibregl.Map({
      container: box.current,
      style: OSM_STYLE,
      center: [route.depot_lng, route.depot_lat],
      zoom: 12,
      attributionControl: { compact: false },
      cooperativeGestures: true,
    });
    m.addControl(new maplibregl.NavigationControl({ showCompass: false }), "top-right");
    map.current = m;
    m.once("load", () => {
      setMapStatus("ready");
      layoutLabels();
    });
    m.on("moveend", layoutLabels);
    m.on("error", () => {
      setMapStatus((s) => (s === "loading" ? "error" : s));
    });
    // The container settles after the dynamic import and the grid layout; keep the canvas in step with it.
    // Until the user pans or zooms, a resize fits the shops again (the first fit can run on a half-laid-out box).
    m.on("movestart", (e) => {
      if ((e as { originalEvent?: unknown }).originalEvent) moved.current = true;
    });
    const ro = new ResizeObserver(() => {
      m.resize();
      if (!moved.current && fitBox.current) m.fitBounds(fitBox.current, { padding: FIT_PADDING, maxZoom: 13.5, duration: 0 });
      layoutLabels();
    });
    ro.observe(box.current);
    return () => {
      ro.disconnect();
      m.remove();
      map.current = null;
    };
  }, [route.depot_lat, route.depot_lng]);

  useEffect(() => {
    const m = map.current;
    if (!m) return;
    for (const { marker, root } of markers.current) {
      marker.remove();
      queueMicrotask(() => root.unmount());
    }
    markers.current = [];
    const bounds = new maplibregl.LngLatBounds([route.depot_lng, route.depot_lat], [route.depot_lng, route.depot_lat]);

    const add = (lng: number, lat: number, node: React.ReactNode) => {
      const el = document.createElement("div");
      const root = createRoot(el);
      root.render(node);
      const marker = new maplibregl.Marker({ element: el, anchor: "bottom" }).setLngLat([lng, lat]).addTo(m);
      markers.current.push({ marker, root });
      bounds.extend([lng, lat]);
    };

    add(
      route.depot_lng,
      route.depot_lat,
      <span className="flex flex-col items-center" role="img" aria-label={t("overview.godown")}>
        <span className="flex size-8 items-center justify-center rounded-extra-small bg-inverse-surface text-inverse-on-surface">
          <Warehouse aria-hidden className="size-4" />
        </span>
        <span
          data-pin-label
          className="mt-0.5 rounded-extra-small border border-outline-variant bg-card/95 px-1.5 text-label-small text-on-surface shadow-xs"
        >
          {t("overview.godown")}
        </span>
      </span>,
    );
    for (const { shop, state, label } of pins) {
      const s = STATE_STYLE[state ?? "stock"];
      const Icon = s.icon;
      add(
        shop.lng,
        shop.lat,
        <button
          type="button"
          onClick={() => onOpenShop(shop.id)}
          aria-label={`${shop.name}: ${label}`}
          className="flex min-h-touch-target flex-col items-center outline-none hover:z-20 focus-visible:z-20 focus-visible:[&>span:first-child]:ring-4 focus-visible:[&>span:first-child]:ring-ring"
        >
          <span className={cn("flex size-8 items-center justify-center rounded-full", s.pin)}>
            <Icon aria-hidden className="size-4" />
          </span>
          <span
            data-pin-label
            className="mt-0.5 max-w-32 truncate rounded-extra-small border border-outline-variant bg-card/95 px-1.5 text-label-small text-on-surface shadow-xs"
          >
            {shop.name}
          </span>
        </button>,
      );
    }
    if (pins.length && fitted.current !== route.id) {
      m.fitBounds(bounds, { padding: FIT_PADDING, maxZoom: 13.5, duration: 0 });
      fitted.current = route.id;
      fitBox.current = bounds;
    }
    queueMicrotask(layoutLabels);
  }, [pins, route.id, route.depot_lat, route.depot_lng, onOpenShop, t]);

  return (
    <div className="flex flex-col gap-3">
      <div className="relative aspect-[4/3] w-full overflow-hidden rounded-medium border border-outline-variant bg-card md:aspect-[16/10]">
        <div ref={box} className="size-full" />
        {mapStatus !== "ready" ? (
          <div className="pointer-events-none absolute top-3 left-3 rounded-badge border border-outline-variant bg-card/95 px-3 py-1 text-label-medium text-on-surface shadow-xs">
            {mapStatus === "error" ? t("overview.mapError") : t("overview.mapLoading")}
          </div>
        ) : null}
      </div>
      <ul aria-label={t("twin.legend")} className="flex flex-wrap gap-x-4 gap-y-1 text-body-small text-on-surface-variant">
        {PIN_STATES.map((st) => {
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
    </div>
  );
}
