// Splits each voice row into short captions (at most two lines at phone size) and times
// them by length inside the row. Shape follows @remotion/captions' Caption (startMs, endMs, text).
import { voiceRows, type CaptionKind } from "./timeline.ts";

export type Caption = { text: string; startMs: number; endMs: number; kind: CaptionKind; gloss?: string };

const MAX_CHARS = 84;

const MIN_PART = 25;

const splitLong = (sentence: string): string[] => {
  if (sentence.length <= MAX_CHARS) return [sentence];
  // Split at the comma or colon nearest the middle, if both parts are long enough to read alone;
  // otherwise at the space nearest the middle.
  const mid = sentence.length / 2;
  let best = -1;
  for (let i = MIN_PART; i < sentence.length - MIN_PART; i++) {
    if ((sentence[i] === "," || sentence[i] === ":") && (best < 0 || Math.abs(i - mid) < Math.abs(best - mid))) best = i;
  }
  if (best < 0) {
    const after = sentence.indexOf(" ", Math.floor(mid));
    const before = sentence.lastIndexOf(" ", Math.floor(mid));
    const space = after < 0 ? before : before < 0 ? after : mid - before <= after - mid ? before : after;
    if (space <= 0) return [sentence];
    return [...splitLong(sentence.slice(0, space).trim()), ...splitLong(sentence.slice(space + 1).trim())];
  }
  return [...splitLong(sentence.slice(0, best + 1).trim()), ...splitLong(sentence.slice(best + 1).trim())];
};

export const chunkText = (text: string): string[] => {
  // A sentence ends at . ! or ? followed by a space and a capital (so "1.3" stays whole).
  const sentences = text.split(/(?<=[.!?])\s+(?=[A-Z0-9₹])/).map((s) => s.trim());
  const pieces = sentences.flatMap(splitLong);
  const chunks: string[] = [];
  for (const piece of pieces) {
    const last = chunks[chunks.length - 1];
    if (last && last.length + piece.length + 1 <= MAX_CHARS && /[.!?]$/.test(last) && /[.!?]$/.test(piece)) chunks[chunks.length - 1] = `${last} ${piece}`;
    else chunks.push(piece);
  }
  return chunks;
};

export const captions: Caption[] = voiceRows.flatMap((row) => {
  const chunks = chunkText(row.text);
  const total = chunks.reduce((n, c) => n + c.length, 0);
  // The gloss rides on the first chunk that says the term ("UPI: ..." glosses the chunk with "UPI").
  const term = row.gloss?.split(":")[0].toLowerCase();
  const glossAt = term ? Math.max(0, chunks.findIndex((c) => c.toLowerCase().includes(term))) : -1;
  let t = row.start;
  return chunks.map((text, i) => {
    const len = ((row.end - row.start) * text.length) / total;
    const c = { text, startMs: Math.round(t * 1000), endMs: Math.round((t + len) * 1000), kind: row.kind, gloss: i === glossAt ? row.gloss : undefined };
    t += len;
    return c;
  });
});

export const captionAt = (seconds: number): Caption | undefined =>
  captions.find((c) => seconds * 1000 >= c.startMs && seconds * 1000 < c.endMs);
