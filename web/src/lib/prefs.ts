import { createStore } from "@/lib/store";

import { isLocale, type Locale } from "./format";

/** Per-browser preferences. Light by default; "system" follows the device (tokens.css handles it without a class). */
export type Theme = "light" | "dark" | "system";
export const themeStore = createStore<Theme>("light", "sb.theme");
// Validated: a browser that saved Punjabi before ADR-020 removed it gets English, not a crash.
export const localeStore = createStore<Locale>("en", "sb.locale", isLocale);
/** The route the office is looking at; defaults to the first route the user can see. */
export const routeStore = createStore<string | null>(null, "sb.route");

export function applyTheme(theme: Theme) {
  const el = document.documentElement;
  el.classList.remove("light", "dark");
  if (theme !== "system") el.classList.add(theme);
}
