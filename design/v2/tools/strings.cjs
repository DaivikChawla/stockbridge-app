// Prints en | hi | pa for screens in a design/screens/*/src/strings.js file.
// Usage: node design/v2/tools/strings.cjs design/screens/shop/src/strings.js [screen ...]
const fs = require("fs"), vm = require("vm");
const [file, ...screens] = process.argv.slice(2);
const ctx = { window: {} }; vm.createContext(ctx);
vm.runInContext(fs.readFileSync(file, "utf8"), ctx);
const S = ctx.window.STRINGS;
if (!screens.length) { for (const k in S) console.log(k, Object.keys(S[k]).length); process.exit(); }
for (const s of screens) {
  console.log("### " + s);
  for (const [k, v] of Object.entries(S[s] || {})) console.log(`${k} | ${v[0]} | ${v[1]} | ${v[2]}`);
}
