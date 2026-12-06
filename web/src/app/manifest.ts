import type { MetadataRoute } from "next";

import { chrome } from "@/styles/chrome";

import messages from "../../messages/en.json";

/** The installable web app: the st-bridge "st" on haldi (design/brand/web/favicon.svg), on the paper ground. */
export default function manifest(): MetadataRoute.Manifest {
  return {
    name: messages.meta.title,
    short_name: messages.meta.title,
    description: messages.meta.description,
    start_url: "/",
    display: "standalone",
    background_color: chrome.light.background,
    theme_color: chrome.light.background,
    icons: [
      { src: "/icon.svg", sizes: "any", type: "image/svg+xml" },
      { src: "/icons/icon-192.png", sizes: "192x192", type: "image/png" },
      { src: "/icons/icon-512.png", sizes: "512x512", type: "image/png" },
      { src: "/icons/maskable-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
    ],
  };
}
