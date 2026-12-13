// Remotion CLI settings for the demo video. Docs: https://www.remotion.dev/docs/config
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { Config } from "@remotion/cli/config";

// Use a browser that is already on this Mac instead of downloading one (disk is tight).
// REMOTION_BROWSER wins; otherwise the newest Playwright headless shell; otherwise Remotion downloads its own.
const findBrowser = (): string | null => {
  if (process.env.REMOTION_BROWSER) return process.env.REMOTION_BROWSER;
  const cache = path.join(os.homedir(), "Library", "Caches", "ms-playwright");
  if (!fs.existsSync(cache)) return null;
  const shells = fs
    .readdirSync(cache)
    .filter((d) => d.startsWith("chromium_headless_shell-"))
    .sort((a, b) => Number(b.split("-")[1]) - Number(a.split("-")[1]));
  for (const dir of shells) {
    const bin = path.join(cache, dir, "chrome-headless-shell-mac-arm64", "chrome-headless-shell");
    if (fs.existsSync(bin)) return bin;
  }
  return null;
};

const browser = findBrowser();
if (browser) Config.setBrowserExecutable(browser);

Config.setVideoImageFormat("jpeg");
Config.setJpegQuality(92);
Config.setCodec("h264");
Config.setCrf(20);
Config.setPixelFormat("yuv420p");
Config.setOverwriteOutput(true);
Config.setConcurrency("50%");
