import type { Metadata, Viewport } from "next";
import { Anek_Devanagari, Anek_Latin, Kalam } from "next/font/google";

import { Providers } from "@/components/providers";
import { THEME_SCRIPT } from "@/lib/theme-script";
import { chrome } from "@/styles/chrome";

import messages from "../../messages/en.json";
import "./globals.css";

// Fonts from design/tokens.json (design v2): Anek Latin for everything printed, with its width axis
// (wide headlines, condensed lot codes); Kalam for the agent's red hand. Anek Devanagari is not
// preloaded; its unicode-range loads it only on pages that use Hindi.
const anekLatin = Anek_Latin({
  subsets: ["latin", "latin-ext"],
  axes: ["wdth"],
  variable: "--font-anek-latin",
  display: "swap",
});
const anekDevanagari = Anek_Devanagari({
  subsets: ["devanagari"],
  axes: ["wdth"],
  variable: "--font-anek-devanagari",
  display: "swap",
  preload: false,
});
const kalam = Kalam({ subsets: ["latin"], weight: "700", variable: "--font-kalam", display: "swap" });

// The share image (opengraph-image.png, twitter-image.png) is design/brand/web/og.png. Share tags need absolute URLs:
// NEXT_PUBLIC_SITE_URL when set, else the Vercel production domain (a preview URL may refuse scrapers), else Next's
// own default (localhost in development).
// A blank value counts as unset.
const site =
  process.env.NEXT_PUBLIC_SITE_URL ||
  (process.env.VERCEL_PROJECT_PRODUCTION_URL ? `https://${process.env.VERCEL_PROJECT_PRODUCTION_URL}` : undefined);

export const metadata: Metadata = {
  ...(site ? { metadataBase: new URL(site) } : {}),
  title: messages.meta.title,
  description: messages.meta.description,
  applicationName: messages.meta.title,
  openGraph: {
    type: "website",
    siteName: messages.meta.title,
    title: messages.meta.title,
    description: messages.meta.shareDescription,
    locale: "en_IN",
  },
  twitter: { card: "summary_large_image", title: messages.meta.title, description: messages.meta.shareDescription },
};

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  themeColor: [
    { media: "(prefers-color-scheme: light)", color: chrome.light.background },
    { media: "(prefers-color-scheme: dark)", color: chrome.dark.background },
  ],
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    // The theme class and lang are set before paint by THEME_SCRIPT from saved preferences.
    <html
      lang="en"
      suppressHydrationWarning
      className={`${anekLatin.variable} ${anekDevanagari.variable} ${kalam.variable} h-full antialiased`}
    >
      <head>
        <script dangerouslySetInnerHTML={{ __html: THEME_SCRIPT }} />
      </head>
      <body className="min-h-full bg-background text-foreground">
        <Providers>{children}</Providers>
      </body>
    </html>
  );
}
