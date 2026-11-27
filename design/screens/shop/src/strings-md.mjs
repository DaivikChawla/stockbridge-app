// Writes design/screens/shop/STRINGS.md from src/strings.js: every shop app string, per screen, en/hi/pa.
// Usage: node design/screens/shop/src/strings-md.mjs
import { readFileSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";

const here = dirname(fileURLToPath(import.meta.url));
const ctx = { window: {} };
vm.runInNewContext(readFileSync(join(here, "strings.js"), "utf8"), ctx);
const S = ctx.window.STRINGS;
const titles = {
  common: "Shared", nav: "Navigation bar", item: "Item names (as owners say them)", onboard: "01 Onboarding",
  home: "02 Home", counter: "03 Counter (Auto mode)", manual: "04 Manual mode", bills: "05 Bills",
  req: "06 Requests", stock: "07 Stock", khata: "08 Khata", reorder: "09 Reorder", report: "10 Weekly report",
  settings: "11 Settings", net: "12 Network lost and back",
};
const cell = (s) => (s ? s.replace(/\|/g, "\\|") : "–");
let out = `# Shop app strings\n\nGenerated from \`src/strings.js\` by \`node design/screens/shop/src/strings-md.mjs\`. Do not edit by hand.\n\n`;
out += `**Hindi and Punjabi need native review** before they ship. Punjabi is written for the shared strings and the three language-variant screens (Home, Counter, Requests); "–" means not written yet (prompt 18 adds it to \`values-pa/\`). Keys become Android string names as \`<screen>_<key>\`.\n`;
let n = 0;
for (const [g, entries] of Object.entries(S)) {
  out += `\n## ${titles[g] || g}\n\n| Key | English | Hindi | Punjabi |\n|---|---|---|---|\n`;
  for (const [k, [en, hi, pa]] of Object.entries(entries)) { out += `| \`${g}_${k}\` | ${cell(en)} | ${cell(hi)} | ${cell(pa)} |\n`; n++; }
}
writeFileSync(join(here, "..", "STRINGS.md"), out);
console.log(`STRINGS.md: ${n} strings`);
