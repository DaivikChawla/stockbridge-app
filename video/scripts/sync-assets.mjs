// Copies fonts, logo and placeholder stills into public/ (git-ignored copies) and checks
// the footage and voice files that are present. REQUIRE_ALL_MEDIA=1 (pnpm render:final)
// fails when any clip or the voice is missing, so a placeholder cut can't be submitted.
import { execFileSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
const videoDir = path.resolve(here, "..");
const repo = path.resolve(videoDir, "..");
const pub = path.join(videoDir, "public");
const assets = JSON.parse(fs.readFileSync(path.join(videoDir, "src", "assets.json"), "utf8"));

let copied = 0;
for (const group of ["fonts", "brand", "stills"]) {
  const dir = path.join(pub, group);
  fs.mkdirSync(dir, { recursive: true });
  for (const [name, rel] of Object.entries(assets[group])) {
    const src = path.join(repo, rel);
    const dst = path.join(dir, name);
    if (!fs.existsSync(src)) {
      console.error(`sync: missing source ${rel}`);
      process.exit(1);
    }
    const s = fs.statSync(src);
    if (!fs.existsSync(dst) || fs.statSync(dst).mtimeMs < s.mtimeMs || fs.statSync(dst).size !== s.size) {
      fs.copyFileSync(src, dst);
      copied++;
    }
  }
}
console.log(`sync: ${copied} file(s) copied into public/`);

// Footage and voice: report what is there; with ffprobe, check each clip's streams and length.
// F02 is the counter: one S24 screen recording with the mic on (it replaced the camera clip and the
// separate notification-shade clip). There is no team clip; beat 6 uses a title card.
const clips = ["F02", "F04", "F05", "F06", "F07", "F08", "F08-twin", "F09"];
const footageDir = path.join(pub, "footage");
const voiceDir = path.join(pub, "voice");
fs.mkdirSync(footageDir, { recursive: true });
fs.mkdirSync(voiceDir, { recursive: true });

const probe = (file) => {
  try {
    const out = execFileSync("ffprobe", ["-v", "error", "-show_entries", "format=duration:stream=codec_type,codec_name,width,height", "-of", "json", file], { encoding: "utf8" });
    const j = JSON.parse(out);
    const v = j.streams.find((st) => st.codec_type === "video");
    const a = j.streams.find((st) => st.codec_type === "audio");
    return { duration: Number(j.format.duration), video: v, audio: a };
  } catch {
    return null;
  }
};

// How much of each raw clip the cut needs: the latest (trim + slot length) over its uses.
const { cuts } = await import(pathToFileURL(path.join(videoDir, "src", "timeline.ts")).href);
const needed = {};
for (const cut of Object.values(cuts)) needed[cut.clip] = Math.max(needed[cut.clip] ?? 0, cut.trim + (cut.to - cut.from));

const missing = [];
const unusable = [];
for (const id of clips) {
  const f = path.join(footageDir, `${id}.mp4`);
  if (!fs.existsSync(f)) {
    missing.push(id);
    continue;
  }
  const p = probe(f);
  if (!p) {
    console.log(`footage ${id}: present (ffprobe not available, not checked)`);
    continue;
  }
  const desc = `${p.duration.toFixed(1)} s, ${p.video ? `${p.video.codec_name} ${p.video.width}x${p.video.height}` : "no video"}${p.audio ? `, ${p.audio.codec_name} audio` : ", no audio"}`;
  const issues = [];
  const notes = [];
  if (!p.video) issues.push("no video stream");
  // Recorded with Sound: None when the app can't hear while the recorder uses the mic (FOOTAGE.md): allowed.
  if (id === "F02" && !p.audio) notes.push("no sound, so the customer's lines play as subtitles only");
  if (needed[id] && p.duration + 0.05 < needed[id]) issues.push(`too short: the cut needs ${needed[id].toFixed(1)} s (latest trim + slot), check the trims in src/timeline.ts`);
  console.log(`footage ${id}: ${desc}${notes.length ? `  NOTE: ${notes.join("; ")}` : ""}${issues.length ? `  PROBLEM: ${issues.join("; ")}` : ""}`);
  if (issues.length) unusable.push(id);
}
if (missing.length) console.log(`footage missing (placeholders used): ${missing.join(", ")}`);

const voiceFiles = ["voiceover.mp3", "voiceover.wav", ...[1, 2, 3, 4, 5, 6].flatMap((n) => [`beat${n}.mp3`, `beat${n}.wav`])].filter((n) =>
  fs.existsSync(path.join(voiceDir, n)),
);
console.log(voiceFiles.length ? `voice: ${voiceFiles.join(", ")}` : "voice: none (captions only)");

if (process.env.REQUIRE_ALL_MEDIA === "1") {
  const fullVoice = voiceFiles.some((n) => n.startsWith("voiceover"));
  const allBeats = [1, 2, 3, 4, 5, 6].every((n) => voiceFiles.some((v) => v.startsWith(`beat${n}.`)));
  if (missing.length || unusable.length || !(fullVoice || allBeats)) {
    console.error("render:final stopped: drop in every clip and the voice track first (see video/README.md).");
    process.exit(1);
  }
}
