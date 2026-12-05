"use client";

import { Languages, Moon, Route as RouteIcon, Store, Sun, SunMoon } from "lucide-react";
import { useRouter } from "next/navigation";
import { useTranslations } from "next-intl";
import { useEffect } from "react";

import {
  CommandDialog,
  CommandEmpty,
  CommandGroup,
  CommandInput,
  CommandItem,
  CommandList,
} from "@/components/ui/command";
import { sessionStore } from "@/lib/auth";
import { LOCALE_NAMES, LOCALES } from "@/lib/format";
import { localeStore, routeStore, themeStore } from "@/lib/prefs";
import { useRouteId } from "@/lib/queries";
import { createStore } from "@/lib/store";

import { NAV, SETTINGS } from "./nav";

export const paletteStore = createStore(false);

/** ⌘K / Ctrl K: pages, shops (opens the twin with that shop's drawer), routes, theme, language. */
export function CommandPalette() {
  const t = useTranslations();
  const open = paletteStore.use();
  const router = useRouter();
  const routeId = useRouteId();
  const me = sessionStore.use()?.me;
  const shops = (me?.shops ?? []).filter((s) => s.route_id === routeId);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key.toLowerCase() === "k" && (e.metaKey || e.ctrlKey)) {
        e.preventDefault();
        paletteStore.set((o) => !o);
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, []);

  const run = (fn: () => void) => () => {
    paletteStore.set(false);
    fn();
  };

  return (
    <CommandDialog
      open={open}
      onOpenChange={paletteStore.set}
      title={t("palette.title")}
      description={t("palette.placeholder")}
    >
      <CommandInput placeholder={t("palette.placeholder")} />
      <CommandList>
        <CommandEmpty>{t("palette.empty")}</CommandEmpty>
        <CommandGroup heading={t("palette.pages")}>
          {[...NAV, SETTINGS].map(({ href, key, icon: Icon }) => (
            <CommandItem key={href} onSelect={run(() => router.push(href))}>
              <Icon aria-hidden />
              {t(`nav.${key}`)}
            </CommandItem>
          ))}
        </CommandGroup>
        {shops.length ? (
          <CommandGroup heading={t("palette.shops")}>
            {shops.map((s) => (
              <CommandItem key={s.id} value={`shop ${s.name}`} onSelect={run(() => router.push(`/twin?shop=${s.id}`))}>
                <Store aria-hidden />
                {s.name}
              </CommandItem>
            ))}
          </CommandGroup>
        ) : null}
        {(me?.routes.length ?? 0) > 1 ? (
          <CommandGroup heading={t("palette.routes")}>
            {me!.routes.map((r) => (
              <CommandItem key={r.id} value={`route ${r.name}`} onSelect={run(() => routeStore.set(r.id))}>
                <RouteIcon aria-hidden />
                {r.name}
              </CommandItem>
            ))}
          </CommandGroup>
        ) : null}
        <CommandGroup heading={t("palette.settings")}>
          <CommandItem onSelect={run(() => themeStore.set("light"))}>
            <Sun aria-hidden />
            {t("palette.themeTo", { name: t("shell.themeLight") })}
          </CommandItem>
          <CommandItem onSelect={run(() => themeStore.set("dark"))}>
            <Moon aria-hidden />
            {t("palette.themeTo", { name: t("shell.themeDark") })}
          </CommandItem>
          <CommandItem onSelect={run(() => themeStore.set("system"))}>
            <SunMoon aria-hidden />
            {t("palette.themeTo", { name: t("shell.themeSystem") })}
          </CommandItem>
          {LOCALES.map((l) => (
            <CommandItem key={l} value={`language ${l} ${LOCALE_NAMES[l]}`} onSelect={run(() => localeStore.set(l))}>
              <Languages aria-hidden />
              {t("palette.languageTo", { name: LOCALE_NAMES[l] })}
            </CommandItem>
          ))}
        </CommandGroup>
      </CommandList>
    </CommandDialog>
  );
}
