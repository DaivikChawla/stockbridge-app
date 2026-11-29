import { createStore } from "@/lib/store";

import type { Locale } from "./format";

/** Per-browser preferences. Theme "system" follows the device (tokens.css handles it without a class). */
export type Theme = "light" | "dark" | "system";
export const themeStore = createStore<Theme>("system", "sb.theme");
export const localeStore = createStore<Locale>("en", "sb.locale");
/** The route the office is looking at; defaults to the first route the user can see. */
export const routeStore = createStore<string | null>(null, "sb.route");

export function applyTheme(theme: Theme) {
  const el = document.documentElement;
  el.classList.remove("light", "dark");
  if (theme !== "system") el.classList.add(theme);
}
