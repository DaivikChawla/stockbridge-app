// Checks the dashboard mock-ups before rendering: every string has en, hi and pa; no em dashes in copy;
// no raw hex colours in the mock-up CSS or JS (tokens only, AGENTS.md §6).
// Usage: node design/screens/dashboard/src/check.mjs
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";

const here = dirname(fileURLToPath(import.meta.url));
const ctx = { window: {} };
vm.runInNewContext(readFileSync(join(here, "strings.js"), "utf8"), ctx);
const errors = [];
let n = 0;
for (const [g, entries] of Object.entries(ctx.window.STRINGS)) {
  for (const [k, v] of Object.entries(entries)) {
    n++;
    if (!Array.isArray(v) || v.length !== 3 || v.some((s) => !s)) errors.push(`missing language: ${g}.${k}`);
    if (v.some((s) => s && s.includes("—"))) errors.push(`em dash: ${g}.${k}`);
  }
}
for (const f of ["dashboard.css", "screens.js"]) {
  const src = readFileSync(join(here, f), "utf8");
  for (const m of src.matchAll(/#[0-9a-fA-F]{3,8}\b/g)) errors.push(`raw hex in ${f}: ${m[0]}`);
}
const js = readFileSync(join(here, "screens.js"), "utf8");
for (const m of js.matchAll(/t\("([a-z_]+)\.([a-z0-9_]+)"\s*[,)]/g)) {
  if (!ctx.window.STRINGS[m[1]]?.[m[2]]) errors.push(`unknown key: ${m[1]}.${m[2]}`);
}
if (errors.length) { console.error(errors.join("\n")); process.exit(1); }
console.log(`ok: ${n} strings in en, hi, pa; no raw hex; no em dashes`);
