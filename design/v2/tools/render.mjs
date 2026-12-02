// Renders every artboard of a design v2 direction to PNG with headless Chrome.
// Usage: node design/v2/tools/render.mjs <A|B|C> [board-stem ...]
// Reads design/v2/directions/<X>/canvas/project/canvas.json for sizes. Static markup only:
// no {{holes}}, <sc-for>, <sc-if> or <dc-import>, so the canvas and the PNG show the same thing.
import { readFileSync, writeFileSync, mkdirSync, existsSync } from "node:fs";
import { execFileSync } from "node:child_process";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const dir = process.argv[2];
const want = process.argv.slice(3);
if (!/^[A-E]$/.test(dir || "")) { console.error("usage: render.mjs <A|B|C> [stems]"); process.exit(2); }
const root = resolve(here, "..", "directions", dir);
const project = join(root, "canvas", "project");
const packs = resolve(here, "..", "assets", "packs");
const blobs = existsSync(join(root, "blobs.json")) ? JSON.parse(readFileSync(join(root, "blobs.json"), "utf8")) : {};
const canvas = JSON.parse(readFileSync(join(project, "canvas.json"), "utf8"));
const tmp = join(root, ".render");
mkdirSync(tmp, { recursive: true });
const chrome = process.env.CHROME || "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome";
let failed = 0;

for (const [file, b] of Object.entries(canvas.boards)) {
  const stem = file === "Main.dc.html" ? "F1-counter" : file.replace(/\.dc\.html$/, "").replace(/[^A-Za-z0-9_-]/g, "-");
  if (want.length && !want.includes(stem)) continue;
  let src = readFileSync(join(project, file), "utf8");
  const bad = src.match(/\{\{|<sc-(for|if)|<dc-import/);
  if (bad) { console.error(`${file}: not static (${bad[0]}); render refused`); failed++; continue; }
  const helmet = (src.match(/<helmet>([\s\S]*?)<\/helmet>/) || [, ""])[1];
  src = src
    .replace(/<script src="\.\/support\.js"><\/script>/, "")
    .replace(/<script type="text\/x-dc"[\s\S]*?<\/script>/, "")
    .replace(/<helmet>[\s\S]*?<\/helmet>/, "")
    .replace(/<\/?x-dc>/g, "")
    .replace("</head>", `${helmet}\n<style>html,body{margin:0;overflow:hidden}</style>\n</head>`)
    .replace(/\/_blob\/[0-9a-f]{32}/g, (m) => {
      if (!blobs[m]) { console.error(`${file}: unknown blob ${m}`); failed++; return m; }
      return "file://" + join(packs, blobs[m]);
    });
  const html = join(tmp, stem + ".html");
  writeFileSync(html, src);
  const out = join(root, stem + ".png");
  const scale = b.w >= 1200 ? 1.5 : 2;
  execFileSync(chrome, ["--headless=new", "--disable-gpu", "--hide-scrollbars", "--allow-file-access-from-files",
    "--virtual-time-budget=12000", `--force-device-scale-factor=${scale}`,
    `--window-size=${b.w},${b.h}`, `--screenshot=${out}`, "file://" + html], { stdio: "ignore" });
  console.log(`${stem}.png ${b.w}x${b.h} @${scale}x`);
}
process.exit(failed ? 1 : 0);
