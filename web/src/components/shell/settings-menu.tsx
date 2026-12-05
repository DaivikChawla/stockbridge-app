"use client";

import { LogOut, Settings, SlidersHorizontal } from "lucide-react";
import Link from "next/link";
import { useTranslations } from "next-intl";

import { Button } from "@/components/ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { sessionStore, signOut } from "@/lib/auth";
import { LOCALE_NAMES, LOCALES, type Locale } from "@/lib/format";
import { localeStore, themeStore, type Theme } from "@/lib/prefs";

const THEMES: { value: Theme; key: "themeLight" | "themeDark" | "themeSystem" }[] = [
  { value: "light", key: "themeLight" },
  { value: "dark", key: "themeDark" },
  { value: "system", key: "themeSystem" },
];

/** Language, theme and sign out in one menu. */
export function SettingsMenu() {
  const t = useTranslations("shell");
  const tn = useTranslations("nav");
  const session = sessionStore.use();
  const locale = localeStore.use();
  const theme = themeStore.use();
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon" aria-label={t("settings")}>
          <Settings aria-hidden />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-64">
        {session ? (
          <DropdownMenuLabel className="text-body-medium text-on-surface-variant">
            {t("signedInAs", { name: session.me.user.name })}
            <span className="block text-label-medium">
              {session.me.user.role === "accountant" ? t("roleAccountant") : t("roleAdmin")}
            </span>
          </DropdownMenuLabel>
        ) : null}
        <DropdownMenuSeparator />
        <DropdownMenuLabel>{t("language")}</DropdownMenuLabel>
        <DropdownMenuRadioGroup value={locale} onValueChange={(v) => localeStore.set(v as Locale)}>
          {LOCALES.map((l) => (
            <DropdownMenuRadioItem key={l} value={l} lang={l} className="min-h-touch-target">
              {LOCALE_NAMES[l]}
            </DropdownMenuRadioItem>
          ))}
        </DropdownMenuRadioGroup>
        <DropdownMenuSeparator />
        <DropdownMenuLabel>{t("theme")}</DropdownMenuLabel>
        <DropdownMenuRadioGroup value={theme} onValueChange={(v) => themeStore.set(v as Theme)}>
          {THEMES.map(({ value, key }) => (
            <DropdownMenuRadioItem key={value} value={value} className="min-h-touch-target">
              {t(key)}
            </DropdownMenuRadioItem>
          ))}
        </DropdownMenuRadioGroup>
        <DropdownMenuSeparator />
        {session ? (
          // Only when signed in: the sign-in page uses this menu too, for language and theme.
          <DropdownMenuItem asChild className="min-h-touch-target">
            <Link href="/settings">
              <SlidersHorizontal aria-hidden />
              {tn("settings")}
            </Link>
          </DropdownMenuItem>
        ) : null}
        <DropdownMenuItem onSelect={signOut} className="min-h-touch-target">
          <LogOut aria-hidden />
          {t("signOut")}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
