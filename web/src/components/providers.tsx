"use client";

import { QueryCache, QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { NextIntlClientProvider, type AbstractIntlMessages } from "next-intl";
import { MotionConfig } from "motion/react";
import { useEffect, useState, type ReactNode } from "react";

import { TooltipProvider } from "@/components/ui/tooltip";
import { ApiError } from "@/lib/api/client";
import { sessionStore } from "@/lib/auth";
import { TIME_ZONE, type Locale } from "@/lib/format";
import { applyTheme, localeStore, themeStore } from "@/lib/prefs";

import en from "../../messages/en.json";
import hi from "../../messages/hi.json";
import pa from "../../messages/pa.json";

const MESSAGES: Record<Locale, AbstractIntlMessages> = { en, hi, pa };

function makeClient() {
  return new QueryClient({
    queryCache: new QueryCache(),
    defaultOptions: {
      queries: {
        // Live events keep data fresh; refetch on focus only as a safety net.
        staleTime: 30_000,
        retry: (n, e) => !(e instanceof ApiError && e.status < 500) && n < 2,
      },
    },
  });
}

export function Providers({ children }: { children: ReactNode }) {
  // One cache per session: signing out (or in as someone else) must never show the last user's data, e.g. an
  // admin's selling rates to the accountant. A new client is made during render when the token changes.
  const token = sessionStore.use()?.token ?? null;
  const [cache, setCache] = useState(() => ({ token, client: makeClient() }));
  if (cache.token !== token) {
    cache.client.clear();
    setCache({ token, client: makeClient() });
  }
  const client = cache.token === token ? cache.client : null;
  const locale = localeStore.use();
  const theme = themeStore.use();

  useEffect(() => applyTheme(theme), [theme]);
  useEffect(() => {
    document.documentElement.lang = locale;
  }, [locale]);

  return (
    <QueryClientProvider client={client ?? cache.client}>
      <NextIntlClientProvider locale={locale} messages={MESSAGES[locale]} timeZone={TIME_ZONE}>
        {/* Reduced motion: Motion swaps transforms for fades on its own ("user"). */}
        <MotionConfig reducedMotion="user">
          <TooltipProvider>{children}</TooltipProvider>
        </MotionConfig>
      </NextIntlClientProvider>
    </QueryClientProvider>
  );
}
