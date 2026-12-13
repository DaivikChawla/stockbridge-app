// Which footage and voice files are in public/. getStaticFiles() lists the public folder
// (live in Studio; captured when the bundle is made for a render), so dropping a file in is enough.
import { getStaticFiles, staticFile } from "remotion";

export type ClipId = "F01" | "F02" | "F03" | "F04" | "F05" | "F06" | "F07" | "F08" | "F08-twin" | "F09" | "F10";

const names = (): Set<string> => new Set(getStaticFiles().map((f) => f.name.replace(/\\/g, "/")));

export const footageSrc = (id: ClipId): string | null =>
  names().has(`footage/${id}.mp4`) ? staticFile(`footage/${id}.mp4`) : null;

// voice/voiceover.(mp3|wav) wins; otherwise voice/beat<n>.(mp3|wav) at each beat start.
export const voiceSrc = (file: string): string | null => {
  const n = names();
  for (const ext of ["mp3", "wav"]) {
    if (n.has(`voice/${file}.${ext}`)) return staticFile(`voice/${file}.${ext}`);
  }
  return null;
};
