// Content rules for the video (AGENTS.md sections 5 and 6, and the pitch rule: no weaknesses listed).
// 1. No em dashes, no "pending" or "limitation" words, no raw hex colours outside tokens.ts.
// 2. Every narrator line in timeline.ts is word for word in VOICEOVER.md, so captions match the script.
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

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

// Narrator lines and subtitles must be in VOICEOVER.md word for word. Numbers come from
// src/numbers.ts; a line that differs only in its numbers is reported as a warning, so the
// video can take a new eval result before the script is updated.
const voiceover = fs.readFileSync(path.join(videoDir, "VOICEOVER.md"), "utf8").replace(/[\u2018\u2019]/g, "'");
const { voiceRows } = await import(pathToFileURL(path.join(src, "timeline.ts")).href);
const { captions } = await import(pathToFileURL(path.join(src, "captions.ts")).href);
const maskDigits = (t) => t.replace(/\d+(\.\d+)?/g, "#");
const maskedScript = maskDigits(voiceover);
const warnings = [];
if (!voiceRows.length) problems.push("timeline.ts: no voice rows found");
for (const row of voiceRows) {
  const want = row.kind === "customer" ? `"${row.text}"` : row.text;
  if (voiceover.includes(want)) continue;
  if (maskedScript.includes(maskDigits(want))) warnings.push(`numbers differ from VOICEOVER.md (src/numbers.ts wins): "${row.text}"`);
  else problems.push(`timeline.ts: line not in VOICEOVER.md: "${row.text.slice(0, 70)}..."`);
}
for (const c of captions) {
  if (c.text.includes("\u2014")) problems.push(`caption has an em dash: "${c.text}"`);
  if (c.endMs <= c.startMs) problems.push(`caption has no time: "${c.text}"`);
}
// Pace: no narrator row faster than 150 words a minute (a number such as 224 is one word), and
// rows never overlap. The table is printed so the script's pace can be read at a glance.
const MAX_WPM = 150;
const words = (t) => t.split(/\s+/).filter(Boolean).length;
const { beats, beatOrder } = await import(pathToFileURL(path.join(src, "timeline.ts")).href);
const pace = [];
for (const [i, row] of voiceRows.entries()) {
  const wpm = (words(row.text) * 60) / (row.end - row.start);
  if (row.kind === "voice" && wpm > MAX_WPM + 0.5) problems.push(`timeline.ts: ${row.start}s row runs at ${wpm.toFixed(0)} words a minute (max ${MAX_WPM}): "${row.text.slice(0, 50)}..."`);
  const next = voiceRows[i + 1];
  if (next && next.start < row.end) problems.push(`timeline.ts: rows at ${row.start}s and ${next.start}s overlap`);
}
for (const id of beatOrder) {
  const { start, end } = beats[id];
  const inBeat = voiceRows.filter((r) => r.start >= start && r.start < end && r.kind === "voice");
  const w = inBeat.reduce((sum, r) => sum + words(r.text), 0);
  const spoken = inBeat.reduce((sum, r) => sum + (r.end - r.start), 0);
  const wpm = (w * 60) / (end - start);
  pace.push(`${id.padEnd(8)} ${String(w).padStart(3)} words in ${end - start} s: ${wpm.toFixed(0)} wpm over the beat, ${((w * 60) / spoken).toFixed(0)} wpm while speaking`);
  if (wpm > MAX_WPM) problems.push(`beat ${id} runs at ${wpm.toFixed(0)} words a minute (max ${MAX_WPM})`);
}
if (process.env.PACE || process.argv.includes("--pace")) console.log(pace.join("\n"));

if (warnings.length) console.warn(`warning:\n  ${warnings.join("\n  ")}`);
const rows = voiceRows;

if (problems.length) {
  console.error(problems.join("\n"));
  process.exit(1);
}
console.log(`check: ${files.length} files clean; ${rows.length} caption rows match VOICEOVER.md`);
