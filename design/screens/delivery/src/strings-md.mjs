// Writes design/screens/delivery/STRINGS.md from src/strings.js: every delivery app string, per screen, en/hi/pa.
// Usage: node design/screens/delivery/src/strings-md.mjs
import { readFileSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";

const here = dirname(fileURLToPath(import.meta.url));
const ctx = { window: {} };
vm.runInNewContext(readFileSync(join(here, "strings.js"), "utf8"), ctx);
const S = ctx.window.STRINGS;
const titles = {
  common: "Shared", shop: "Shops on Route 4", item: "Items", doc: "Papers", today: "01 Today", route: "02 Route",
  stop: "03 Stop (pick-up and drop)", replan: "04 Live change", ex: "05 Exceptions", dayend: "06 Day end",
  net: "07 Offline", settings: "Settings and location consent",
};
const cell = (s) => (s ? s.replace(/\|/g, "\\|") : "–");
let out = `# Delivery app strings\n\nGenerated from \`src/strings.js\` by \`node design/screens/delivery/src/strings-md.mjs\`. Do not edit by hand.\n\n`;
out += `**Hindi and Punjabi need native review** before they ship. Punjabi is written for the shared strings and the three language-variant screens (Today, Route, Stop count); "–" means not written yet (prompt 18 adds it to \`values-pa/\`). Keys become Android string names as \`<screen>_<key>\`.\n`;
let n = 0;
for (const [g, entries] of Object.entries(S)) {
  out += `\n## ${titles[g] || g}\n\n| Key | English | Hindi | Punjabi |\n|---|---|---|---|\n`;
  for (const [k, [en, hi, pa]] of Object.entries(entries)) { out += `| \`${g}_${k}\` | ${cell(en)} | ${cell(hi)} | ${cell(pa)} |\n`; n++; }
}
writeFileSync(join(here, "..", "STRINGS.md"), out);
console.log(`STRINGS.md: ${n} strings`);
