"use client";

import { ChevronDown, Route as RouteIcon } from "lucide-react";
import { useTranslations } from "next-intl";

import { Button } from "@/components/ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { sessionStore } from "@/lib/auth";
import { routeStore } from "@/lib/prefs";
import { useRouteId } from "@/lib/queries";

/** The route on screen. With one route it is a label; with more, a menu. */
export function RouteSwitcher() {
  const t = useTranslations("shell");
  const routes = sessionStore.use()?.me.routes ?? [];
  const routeId = useRouteId();
  const current = routes.find((r) => r.id === routeId);
  if (!current) return null;
  if (routes.length < 2) {
    return (
      <span className="inline-flex h-10 min-w-0 items-center gap-2 px-2 text-label-large whitespace-nowrap text-on-surface">
        <RouteIcon aria-hidden className="hidden size-5 text-on-surface-variant sm:block" />
        <span className="sr-only">{t("route")}: </span>
        <span className="truncate">{current.name}</span>
      </span>
    );
  }
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" aria-label={`${t("route")}: ${current.name}`}>
          <RouteIcon aria-hidden />
          {current.name}
          <ChevronDown aria-hidden />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="start">
        {routes.map((r) => (
          <DropdownMenuItem key={r.id} onSelect={() => routeStore.set(r.id)} className="min-h-touch-target">
            {r.name}
          </DropdownMenuItem>
        ))}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
