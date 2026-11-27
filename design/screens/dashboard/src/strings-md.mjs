// Writes design/screens/dashboard/STRINGS.md from src/strings.js: every dashboard string, per screen, en/hi/pa.
// Usage: node design/screens/dashboard/src/strings-md.mjs
import { readFileSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";

const here = dirname(fileURLToPath(import.meta.url));
const ctx = { window: {} };
vm.runInNewContext(readFileSync(join(here, "strings.js"), "utf8"), ctx);
const S = ctx.window.STRINGS;
const titles = {
  common: "Shared", nav: "Navigation", shop: "Shops on Route 4", item: "Items", risk: "Risk words", refusal: "Refusal card",
  overview: "01 Overview", trace: "Agent trace steps", agent: "04 Agent run", twin: "02 Route twin", lots: "03 At-risk lots",
  approvals: "05 Approvals", docs: "06 Documents", delivery: "07 Delivery", whatif: "08 What-if", impact: "09 Impact and evals",
  settings: "10 Settings", states: "States and motion",
};
const cell = (s) => (s ? s.replace(/\|/g, "\\|") : "–");
let out = `# Distributor dashboard strings\n\nGenerated from \`src/strings.js\` by \`node design/screens/dashboard/src/strings-md.mjs\`. Do not edit by hand.\n\n`;
out += `**Hindi and Punjabi need native review** before they ship. Every key has all three languages (\`src/check.mjs\` enforces it). Keys become \`web/messages/{en,hi,pa}.json\` entries as \`<screen>.<key>\` in prompt 19.\n`;
let n = 0;
for (const [g, entries] of Object.entries(S)) {
  out += `\n## ${titles[g] || g}\n\n| Key | English | Hindi | Punjabi |\n|---|---|---|---|\n`;
  for (const [k, [en, hi, pa]] of Object.entries(entries)) { out += `| \`${g}.${k}\` | ${cell(en)} | ${cell(hi)} | ${cell(pa)} |\n`; n++; }
}
writeFileSync(join(here, "..", "STRINGS.md"), out);
console.log(`STRINGS.md: ${n} strings`);
