// Builds the deck from deck.html: a PDF (Chromium print, text stays selectable), one PNG per
// slide, and an image-based PPTX with each slide's text as alt text and speaker notes.
// Usage: node build.mjs <path to playwright package> [<path to pptxgenjs package>]
// Without the pptxgenjs path it builds the PDF and the PNGs only.
// Steps and why the PPTX is image-based: README.md in this folder.
import { createRequire } from "node:module";
import { fileURLToPath, pathToFileURL } from "node:url";
import path from "node:path";
import fs from "node:fs";
import { execFileSync } from "node:child_process";

const require = createRequire(import.meta.url);
const [playwrightPath, pptxPath] = process.argv.slice(2);
if (!playwrightPath) {
  console.error("usage: node build.mjs <playwright package dir> [<pptxgenjs package dir>]");
  process.exit(2);
}
const { chromium } = require(playwrightPath);
const PptxGenJS = pptxPath ? require(pptxPath) : null;

const here = path.dirname(fileURLToPath(import.meta.url));
const outDir = path.resolve(here, "..");
const slidesDir = path.join(here, "slides");
fs.mkdirSync(slidesDir, { recursive: true });

// CHROMIUM_PATH: use an already-downloaded browser when the cached one is an older build.
const browser = await chromium.launch(process.env.CHROMIUM_PATH ? { executablePath: process.env.CHROMIUM_PATH } : {});
const page = await browser.newPage({ viewport: { width: 1920, height: 1080 } });
await page.goto(pathToFileURL(path.join(here, "deck.html")).href, { waitUntil: "networkidle" });
await page.evaluate(() => document.fonts.ready);

await page.pdf({
  path: path.join(outDir, "stockbridge-deck.pdf"),
  printBackground: true,
  preferCSSPageSize: true,
});

const slides = await page.$$("section.slide");
const meta = [];
for (let i = 0; i < slides.length; i++) {
  const file = path.join(slidesDir, `slide-${String(i + 1).padStart(2, "0")}.png`);
  await slides[i].screenshot({ path: file });
  const info = await slides[i].evaluate((el) => ({
    title: el.dataset.title,
    text: el.innerText.replace(/\n{2,}/g, "\n").trim(),
  }));
  meta.push({ file, ...info });
}
await browser.close();
if (!PptxGenJS) {
  console.log(`built the PDF and ${meta.length} slide PNGs (no pptxgenjs path given, so no PPTX)`);
  process.exit(0);
}

const pres = new PptxGenJS();
pres.layout = "LAYOUT_16x9"; // 10 x 5.625 in, same 16:9 as the 1920 x 1080 renders
pres.title = "Stockbridge: prototype-round deck";
pres.author = "Team Terra";
for (const m of meta) {
  const slide = pres.addSlide();
  slide.addImage({ path: m.file, x: 0, y: 0, w: 10, h: 5.625, altText: `${m.title}. ${m.text}` });
  slide.addNotes(m.text);
}
const pptxFile = path.join(outDir, "stockbridge-deck.pptx");
await pres.writeFile({ fileName: pptxFile });
// Folder entries in the zip can stop cloud viewers opening the file; drop them.
try { execFileSync("zip", ["-dq", pptxFile, "*/"]); } catch { /* none to drop */ }
console.log(`built ${meta.length} slides`);
