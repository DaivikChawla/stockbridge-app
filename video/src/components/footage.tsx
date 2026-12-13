// A footage slot: plays public/footage/<clip>.mp4 when it is there, otherwise a clearly
// marked placeholder made from existing stills, so the video renders end to end today.
import { Video } from "@remotion/media";
import React from "react";
import { Img, interpolate, staticFile, useCurrentFrame, useVideoConfig } from "remotion";
import { footageSrc } from "../media";
import { counterSoundFull, type Cut, type FrameKind } from "../timeline";
import { font, paper, radius, size, space } from "../tokens";
import { At, useSeconds } from "./time";

export type Rect = { x: number; y: number; w: number; h: number };

/** Phone: 9:20 screen (S24 and the test phones) in an ink bezel. Pass the height; the width follows. */
export const phoneRect = (x: number, y: number, h: number): Rect => ({ x, y, h, w: Math.round(((h - 2 * BEZEL) * 9) / 20 + 2 * BEZEL) });
const BEZEL = 12;
const BAR = 44;

const FrameShell: React.FC<{ kind: FrameKind; rect: Rect; children: React.ReactNode }> = ({ kind, rect, children }) => {
  const base: React.CSSProperties = { position: "absolute", left: rect.x, top: rect.y, width: rect.w, height: rect.h, overflow: "hidden" };
  if (kind === "phone") {
    return (
      <div style={{ ...base, background: paper.ink, borderRadius: radius.extraExtraLarge, padding: BEZEL, boxSizing: "border-box" }}>
        <div style={{ position: "relative", width: "100%", height: "100%", borderRadius: radius.extraLarge, overflow: "hidden", background: paper.paper }}>{children}</div>
      </div>
    );
  }
  if (kind === "browser") {
    return (
      <div style={{ ...base, background: paper.card, border: `2px solid ${paper.outline}`, borderRadius: radius.large, boxSizing: "border-box" }}>
        <div style={{ height: BAR, borderBottom: `1.5px solid ${paper.rule}`, display: "flex", alignItems: "center", paddingLeft: space.l, fontSize: 22, color: paper.inkSoft, background: paper.paper }}>
          stockbridge-three.vercel.app
        </div>
        <div style={{ position: "relative", width: "100%", height: rect.h - BAR - 4, overflow: "hidden" }}>{children}</div>
      </div>
    );
  }
  return <div style={{ ...base, border: `2px solid ${paper.outline}`, borderRadius: radius.large, background: paper.kraft }}>{children}</div>;
};

const fill: React.CSSProperties = { position: "absolute", inset: 0, width: "100%", height: "100%" };

const counterVolume = (seconds: number) => (counterSoundFull.some(([a, b]) => seconds >= a && seconds < b) ? 1 : 0.15);

const RealClip: React.FC<{ cut: Cut; src: string }> = ({ cut, src }) => {
  const { fps } = useVideoConfig();
  const silent = cut.volume === undefined;
  return (
    <Video
      src={src}
      trimBefore={Math.round(cut.trim * fps)}
      muted={silent}
      volume={(f: number) => (cut.volume === "counter" ? counterVolume(cut.from + f / fps) : 0.15)}
      objectFit={cut.frame === "camera" ? "cover" : "contain"}
      style={{ ...fill, background: paper.ink }}
    />
  );
};

/** The counter before F01 exists: the packs sold in the staged sale, on kraft. */
const PacksStill: React.FC = () => (
  <div style={{ ...fill, display: "flex", alignItems: "center", justifyContent: "center", gap: 48, background: paper.kraft }}>
    {["pack-parle-g.png", "pack-surf.png", "pack-good-day.png"].map((p) => (
      <Img key={p} src={staticFile(`stills/${p}`)} style={{ height: "52%", objectFit: "contain" }} />
    ))}
  </div>
);

/** The team shot before F10 exists: the wordmark on paper. */
const TeamStill: React.FC = () => (
  <div style={{ ...fill, display: "flex", alignItems: "center", justifyContent: "center", background: paper.paper }}>
    <Img src={staticFile("brand/wordmark.svg")} style={{ width: "62%" }} />
  </div>
);

const StillImage: React.FC<{ src: string; pan?: boolean; kind: FrameKind; seconds: number }> = ({ src, pan, kind, seconds }) => {
  if (src === "packs") return <PacksStill />;
  if (src === "team") return <TeamStill />;
  // Dashboards are top-aligned like a page; a slow pan reads as scrolling.
  const position = kind === "browser" ? `50% ${pan ? Math.min(100, seconds * 4) : 0}%` : "50% 0%";
  return <Img src={staticFile(`stills/${src}`)} style={{ ...fill, objectFit: "cover", objectPosition: position }} />;
};

const Placeholder: React.FC<{ cut: Cut; blur?: boolean }> = ({ cut, blur }) => {
  const seconds = useSeconds();
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const current = cut.stills.find((s) => seconds < s.until) ?? cut.stills[cut.stills.length - 1];
  const zoom = interpolate(frame, [0, (cut.to - cut.from) * fps], [1, 1.04]);
  return (
    <>
      <div style={{ ...fill, scale: String(zoom), filter: blur ? "blur(8px)" : undefined, opacity: blur ? 0.55 : 1 }}>
        <StillImage src={current.src} pan={current.pan} kind={cut.frame} seconds={seconds - cut.from} />
      </div>
      <div style={{ ...fill, border: `4px dashed ${paper.munim}`, boxSizing: "border-box", pointerEvents: "none" }} />
      <div
        style={{
          position: "absolute",
          left: space.m,
          top: space.m,
          padding: `${space.xs}px ${space.m}px`,
          background: paper.munim,
          color: paper.card,
          fontFamily: font.body,
          fontSize: cut.frame === "phone" ? 20 : size.tag - 4,
          fontWeight: font.weight.bold,
          borderRadius: radius.small,
          maxWidth: "86%",
        }}
      >
        Placeholder {cut.clip}: {cut.label}
      </div>
    </>
  );
};

/** Is this slot showing the real clip? Proof callouts ("Real UPI notification") only show over real footage. */
export const hasFootage = (cut: Cut): boolean => footageSrc(cut.clip) !== null;

/** A still that is part of the design (not a footage stand-in), in a browser or phone frame. */
export const StillFrame: React.FC<{ kind: FrameKind; rect: Rect; src: string }> = ({ kind, rect, src }) => (
  <FrameShell kind={kind} rect={rect}>
    <Img src={staticFile(`stills/${src}`)} style={{ ...fill, objectFit: "cover", objectPosition: "50% 0%" }} />
  </FrameShell>
);

export const FootageSlot: React.FC<{ cut: Cut; rect: Rect; blurPlaceholder?: boolean }> = ({ cut, rect, blurPlaceholder }) => {
  const src = footageSrc(cut.clip);
  return (
    <At from={cut.from} to={cut.to} name={`${cut.clip} ${cut.label}`} fade={6}>
      <FrameShell kind={cut.frame} rect={rect}>
        {src ? <RealClip cut={cut} src={src} /> : <Placeholder cut={cut} blur={blurPlaceholder} />}
      </FrameShell>
    </At>
  );
};
