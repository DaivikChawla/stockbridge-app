import type { Metadata, Viewport } from "next";
import { Anek_Devanagari, Anek_Gurmukhi, Anek_Latin, Kalam } from "next/font/google";

import { Providers } from "@/components/providers";
import { THEME_SCRIPT } from "@/lib/theme-script";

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
// Punjabi is still in the language menu until the ADR-020 cleanup removes it; keep its script covered.
const anekGurmukhi = Anek_Gurmukhi({
  subsets: ["gurmukhi"],
  axes: ["wdth"],
  variable: "--font-anek-gurmukhi",
  display: "swap",
  preload: false,
});
const kalam = Kalam({ subsets: ["latin"], weight: "700", variable: "--font-kalam", display: "swap" });

export const metadata: Metadata = {
  title: messages.meta.title,
  description: messages.meta.description,
};

export const viewport: Viewport = { width: "device-width", initialScale: 1 };

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    // The theme class and lang are set before paint by THEME_SCRIPT from saved preferences.
    <html
      lang="en"
      suppressHydrationWarning
      className={`${anekLatin.variable} ${anekDevanagari.variable} ${anekGurmukhi.variable} ${kalam.variable} h-full antialiased`}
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
