// Content rules for the video (AGENTS.md sections 5 and 6, and the pitch rule: no weaknesses listed).
// 1. No em dashes, no "pending" or "limitation" words, no raw hex colours outside tokens.ts.
// 2. Every narrator line in timeline.ts is word for word in VOICEOVER.md, so captions match the script.
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const videoDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const src = path.join(videoDir, "src");
const problems = [];

const walk = (dir) => fs.readdirSync(dir, { withFileTypes: true }).flatMap((d) => (d.isDirectory() ? walk(path.join(dir, d.name)) : [path.join(dir, d.name)]));
const files = walk(src).filter((f) => /\.(tsx?|json)$/.test(f));

for (const file of files) {
  const rel = path.relative(videoDir, file);
  const text = fs.readFileSync(file, "utf8");
  text.split("\n").forEach((line, i) => {
    const at = `${rel}:${i + 1}`;
    if (line.includes("—")) problems.push(`${at} em dash`);
    if (/\bpending\b|\blimitation/i.test(line)) problems.push(`${at} "pending" or "limitation" (pitch material lists no weaknesses)`);
    if (!rel.endsWith("tokens.ts") && /#[0-9a-fA-F]{3,8}\b/.test(line) && !/^\s*\/\//.test(line)) problems.push(`${at} raw colour; use tokens.ts`);
  });
}

const voiceover = fs.readFileSync(path.join(videoDir, "VOICEOVER.md"), "utf8").replace(/[‘’]/g, "'");
const timeline = fs.readFileSync(path.join(src, "timeline.ts"), "utf8");
const rows = [...timeline.matchAll(/kind: "(voice|customer)", text: "((?:[^"\\]|\\.)*)"/g)];
if (rows.length === 0) problems.push("timeline.ts: no voice rows found");
for (const [, kind, text] of rows) {
  if (kind === "voice" && !voiceover.includes(text)) problems.push(`timeline.ts: voice line not in VOICEOVER.md: "${text.slice(0, 60)}..."`);
  if (kind === "customer" && !voiceover.includes(`"${text}"`)) problems.push(`timeline.ts: subtitle not in VOICEOVER.md: "${text}"`);
}

if (problems.length) {
  console.error(problems.join("\n"));
  process.exit(1);
}
console.log(`check: ${files.length} files clean; ${rows.length} caption rows match VOICEOVER.md`);
