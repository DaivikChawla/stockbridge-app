import type { Metadata } from "next";

import messages from "../../messages/en.json";
import "./globals.css";

// Placeholder shell. Prompt 27 adds locale switching (en, hi, pa), fonts and tokens from prompt 07.
export const metadata: Metadata = {
  title: messages.meta.title,
  description: messages.meta.description,
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="en" className="h-full antialiased">
      <body className="min-h-full flex flex-col">{children}</body>
    </html>
  );
}
