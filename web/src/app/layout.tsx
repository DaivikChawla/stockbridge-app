import type { Metadata, Viewport } from "next";
import { Noto_Sans, Noto_Sans_Devanagari, Noto_Sans_Gurmukhi } from "next/font/google";

import { Providers } from "@/components/providers";
import { THEME_SCRIPT } from "@/lib/theme-script";

import messages from "../../messages/en.json";
import "./globals.css";

// Fonts from design/tokens.json: one Noto family across Latin, Devanagari and Gurmukhi.
// The Indic faces are not preloaded; their unicode-range loads them only on pages that use the script.
const notoSans = Noto_Sans({ subsets: ["latin", "latin-ext"], variable: "--font-noto-sans", display: "swap" });
const notoDevanagari = Noto_Sans_Devanagari({
  subsets: ["devanagari"],
  variable: "--font-noto-sans-devanagari",
  display: "swap",
  preload: false,
});
const notoGurmukhi = Noto_Sans_Gurmukhi({
  subsets: ["gurmukhi"],
  variable: "--font-noto-sans-gurmukhi",
  display: "swap",
  preload: false,
});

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
      className={`${notoSans.variable} ${notoDevanagari.variable} ${notoGurmukhi.variable} h-full antialiased`}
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
