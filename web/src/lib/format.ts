/** Money and dates for the screens. Money from the API is paise; dates are IST. */
export type Locale = "en" | "hi";
export const LOCALES: readonly Locale[] = ["en", "hi"];
export const LOCALE_NAMES: Record<Locale, string> = { en: "English", hi: "हिन्दी" };
export const isLocale = (v: unknown): v is Locale => (LOCALES as readonly unknown[]).includes(v);
export const TIME_ZONE = "Asia/Kolkata";

/** Intl tag: Indian grouping (₹5,018; ₹1,23,456) with Western digits in every language. */
const tag = (l: Locale) => `${l}-IN-u-nu-latn`;

export function rupees(paise: number, locale: Locale = "en"): string {
  return new Intl.NumberFormat(tag(locale), {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 0,
  }).format(Math.round(paise / 100));
}

export function decimal(n: number, locale: Locale = "en", digits = 1): string {
  return new Intl.NumberFormat(tag(locale), { maximumFractionDigits: digits }).format(n);
}

/** "2 Dec" from an ISO date (a calendar day, not an instant). */
export function shortDate(isoDay: string, locale: Locale = "en"): string {
  return new Intl.DateTimeFormat(tag(locale), { day: "numeric", month: "short", timeZone: "UTC" }).format(
    new Date(`${isoDay}T00:00:00Z`),
  );
}

/** "Tuesday, 1 Dec" for the route's day. */
export function longDate(isoDay: string, locale: Locale = "en"): string {
  return new Intl.DateTimeFormat(tag(locale), {
    weekday: "long",
    day: "numeric",
    month: "short",
    timeZone: "UTC",
  }).format(new Date(`${isoDay}T00:00:00Z`));
}

/** "10:47" in IST from an instant. */
export function clock(iso: string, locale: Locale = "en"): string {
  return new Intl.DateTimeFormat(tag(locale), { hour: "numeric", minute: "2-digit", timeZone: TIME_ZONE }).format(
    new Date(iso),
  );
}

/** Indian mobile numbers: 10 digits, stored as +91XXXXXXXXXX. */
export function toE164(input: string): string | null {
  const digits = input.replace(/\D/g, "").replace(/^(91|0)(?=\d{10}$)/, "");
  return /^[6-9]\d{9}$/.test(digits) ? `+91${digits}` : null;
}

/** The IST calendar day ("2026-12-06") of an instant, as the PDF and the Tally file date a draft. */
export function istDay(iso: string): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone: TIME_ZONE }).format(new Date(iso));
}
