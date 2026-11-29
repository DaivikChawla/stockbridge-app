import type { NextConfig } from "next";

/** The FastAPI server. REST is proxied through /api so the browser stays same-origin (the API has no CORS). */
const backend = (process.env.BACKEND_URL ?? "http://localhost:8000").replace(/\/$/, "");

const nextConfig: NextConfig = {
  cacheComponents: true,
  devIndicators: false,
  partialPrefetching: true,
  // Keep SSE responses unbuffered through the proxy.
  compress: false,
  async rewrites() {
    return [{ source: "/api/v1/:path*", destination: `${backend}/v1/:path*` }];
  },
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
