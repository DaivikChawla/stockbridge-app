// 0:20 to 1:05. Beat 2, the sale at the counter: one S24 screen recording (F02, staged by the team).
// Hero motion: the bill assembles. "Heard" lands, "Paid" stacks under it, then both become the check card:
// the heard items fly into the bill's rows and the small "₹50" grows into the sum. When the sale is saved,
// the bill flies into the phone.
import { CameraMotionBlur } from "@remotion/motion-blur";
import React from "react";
import { AbsoluteFill, interpolate } from "remotion";
import { ClipLayer, hasFootage, Shell } from "../components/footage";
import { Callout, Hand, Stamp } from "../components/paper";
import { At, useFramesSince } from "../components/time";
import { colour, grid, leading, motion, phoneAt, signature, tracking, type } from "../design";
import { numbers as n } from "../numbers";
import { cuts } from "../timeline";
import { font, radius, space } from "../tokens";

// The phone is the picture: as tall as the stage, columns 3 to 5, the cards beside it.
const phone = phoneAt(3);
const side = { x: grid.x(6), maxW: grid.span(5) };
const Y = 360;

// ---------------------------------------------------------------- the bill (absolute layout, so pieces can fly)
const HEARD_AT = 28.2;
const PAID_AT = 36.0;
const BUILD_AT = 41.2;
const SAVE_AT = 47.0;
const BILL_X = side.x;
const BILL_W = side.maxW;
const TOP = 300;
const PAD = space.xl;
const KICK = type.label + 2;
const KICK_H = Math.round(KICK * 1.3);
const TITLE_H = Math.round(type.calloutTitle * 1.15);
/** A callout card's height: padding, kicker, gap, title, padding. */
const CARD_H = space.l + KICK_H + space.xs + TITLE_H + space.l;
const PAID_TOP = TOP + CARD_H + space.l;
// The check card's rows, from its top: the items (from Heard, above), then the sum (from Paid, below), so no two
// pieces cross on their way in.
const ROW_H = Math.round(type.calloutBody * 1.3);
const ITEMS = PAD + Math.round(type.calloutBody * 1.3) + space.s;
const EQ_H = Math.round(type.stat * 1.1);
const EQ1 = ITEMS + 2 * ROW_H + space.l;
const EQ2 = EQ1 + EQ_H;
const NOTE = EQ2 + EQ_H + space.l;
const BILL_H = NOTE + 2 * Math.round(type.calloutBody * leading.body) + PAD;

const clamp = { extrapolateLeft: "clamp", extrapolateRight: "clamp" } as const;
const mix = (a: number, b: number, p: number) => a + (b - a) * p;

/** A piece that flies from one place and size to another (a shared element). `p` 0 to 1 over the flight; the
 * old look fades out over the first part, the new look fades in over the last. */
const Flying: React.FC<{ p: number; from: { x: number; y: number; size: number }; to: { x: number; y: number; size: number }; old: React.ReactNode; next: React.ReactNode; style?: React.CSSProperties }> = ({
  p,
  from,
  to,
  old,
  next,
  style,
}) => {
  const x = mix(from.x, to.x, p);
  const y = mix(from.y, to.y, p);
  const k = mix(from.size, to.size, p);
  const alpha = typeof style?.opacity === "number" ? style.opacity : 1;
  const oldO = alpha * interpolate(p, [0, 0.55], [1, 0], clamp);
  const newO = interpolate(p, [0.4, 1], [0, 1], clamp);
  const base: React.CSSProperties = { position: "absolute", left: 0, top: 0, transformOrigin: "0 0", whiteSpace: "nowrap", ...style };
  return (
    <>
      {oldO > 0 ? <div style={{ ...base, opacity: oldO, translate: `${x}px ${y}px`, scale: String(k / from.size) }}>{old}</div> : null}
      {newO > 0 ? <div style={{ ...base, opacity: newO, translate: p < 1 ? `${x}px ${y}px` : `${to.x}px ${to.y}px`, scale: p < 1 ? String(k / to.size) : undefined }}>{next}</div> : null}
    </>
  );
};

const Kicker: React.FC<{ children: React.ReactNode }> = ({ children }) => <div style={{ fontSize: KICK, lineHeight: 1.3, color: colour.quiet }}>{children}</div>;
const Title: React.FC<{ children: React.ReactNode }> = ({ children }) => (
  <div style={{ fontSize: type.calloutTitle, fontWeight: font.weight.bold, lineHeight: 1.15, letterSpacing: tracking.title, color: colour.ink }}>{children}</div>
);
const frameStyle = (y: number, h: number, o: number): React.CSSProperties => ({
  position: "absolute",
  left: BILL_X,
  top: y,
  width: BILL_W,
  height: h,
  boxSizing: "border-box",
  background: colour.card,
  border: `1.5px solid ${colour.ink}`,
  borderRadius: radius.medium,
  opacity: o,
});

const Bill: React.FC = () => {
  const heard = useFramesSince(HEARD_AT);
  const paid = useFramesSince(PAID_AT);
  const build = useFramesSince(BUILD_AT);
  const save = useFramesSince(SAVE_AT);
  const real = hasFootage(cuts.b2Phone);

  // Entrances: the shared spring's timing, as a rise.
  const rise = (f: number) => interpolate(f, [0, signature.entrance], [0, 1], { ...clamp, easing: motion.countEase });
  const hIn = rise(heard);
  const pIn = rise(paid);
  // The assembly: one flight, 30 frames.
  const b = interpolate(build, [0, signature.flight], [0, 1], { ...clamp, easing: signature.flightEase });
  const assembled = build >= 0;
  // Rows that write in once the sum is in place.
  const later = (d: number) => interpolate(build, [signature.flight - 10 + d, signature.flight + 4 + d], [0, 1], { ...clamp, easing: motion.fadeEase });
  // On save, the bill flies into the phone.
  const s = interpolate(save, [0, 24], [0, 1], { ...clamp, easing: signature.flightEase });
  if (s >= 1) return null;

  const h = assembled ? mix(PAID_TOP + CARD_H - TOP, BILL_H, b) : CARD_H;
  const pieces = (
    <AbsoluteFill>
      {/* The card frames: two callouts, then one bill growing out of them. */}
      {!assembled ? (
        <>
          <div style={{ ...frameStyle(TOP, CARD_H, Math.min(1, hIn * 1.6)), translate: hIn < 1 ? `0px ${(1 - hIn) * motion.rise}px` : undefined }} />
          {paid >= 0 ? <div style={{ ...frameStyle(PAID_TOP, CARD_H, Math.min(1, pIn * 1.6)), translate: pIn < 1 ? `0px ${(1 - pIn) * motion.rise}px` : undefined }} /> : null}
        </>
      ) : (
        <div style={frameStyle(TOP, h, 1)} />
      )}

      {/* Heard: kicker stays as the bill's label; the items fly into the rows. */}
      <div style={{ position: "absolute", left: BILL_X + PAD, top: TOP + space.l, opacity: Math.min(1, hIn * 1.6) * (1 - Math.min(1, b * 3)), translate: hIn < 1 ? `0px ${(1 - hIn) * motion.rise}px` : undefined }}>
        <Kicker>Heard</Kicker>
      </div>
      {assembled ? (
        <div style={{ position: "absolute", left: BILL_X + PAD, top: TOP + PAD, opacity: later(-6), fontSize: type.calloutBody, color: colour.quiet }}>The check</div>
      ) : null}
      <Flying
        p={b}
        from={{ x: BILL_X + PAD, y: TOP + space.l + KICK_H + space.xs + (hIn < 1 ? (1 - hIn) * motion.rise : 0), size: type.calloutTitle }}
        to={{ x: BILL_X + PAD, y: TOP + ITEMS, size: type.calloutBody }}
        style={{ opacity: Math.min(1, hIn * 1.6) }}
        old={<Title>Parle-G × 3, Surf Excel × 1</Title>}
        next={
          <div style={{ display: "grid", gridTemplateColumns: "auto auto", columnGap: space.l, fontSize: type.calloutBody, lineHeight: `${ROW_H}px`, color: colour.ink }}>
            <span>Parle-G × 3</span>
            <span>₹{n.parleG} each</span>
            <span>Surf Excel × 1</span>
            <span>₹{n.surf}</span>
          </div>
        }
      />

      {/* Paid: "₹50 by UPI" grows from the small kicker into the sum. */}
      {paid >= 0 ? (
        <>
          <div style={{ position: "absolute", left: BILL_X + PAD, top: PAID_TOP + space.l + KICK_H + space.xs, opacity: Math.min(1, pIn * 1.6) * (1 - Math.min(1, b * 2.5)), translate: pIn < 1 ? `0px ${(1 - pIn) * motion.rise}px` : undefined }}>
            <Title>{real ? "Real UPI notification" : "The payment notification arrives"}</Title>
          </div>
          <Flying
            p={b}
            from={{ x: BILL_X + PAD, y: PAID_TOP + space.l + (pIn < 1 ? (1 - pIn) * motion.rise : 0), size: KICK }}
            to={{ x: BILL_X + PAD, y: TOP + EQ1, size: type.stat }}
            style={{ opacity: Math.min(1, pIn * 1.6) }}
            old={<Kicker>Paid ₹{n.upiPaid} by UPI</Kicker>}
            next={<div style={{ fontSize: type.stat, fontWeight: font.weight.extrabold, fontStretch: "112%", letterSpacing: tracking.title, lineHeight: 1.1, color: colour.ink }}>₹{n.upiPaid} by UPI</div>}
          />
        </>
      ) : null}

      {assembled ? (
        <>
          <div style={{ position: "absolute", left: BILL_X + PAD, top: TOP + EQ2, opacity: later(0), fontSize: type.stat, fontWeight: font.weight.extrabold, fontStretch: "112%", letterSpacing: tracking.title, lineHeight: 1.1, whiteSpace: "nowrap" }}>
            = 3 × ₹{n.parleG} + ₹{n.surf} <span style={{ color: colour.good }}>✓</span>
          </div>
          <div style={{ position: "absolute", left: BILL_X + PAD, top: TOP + NOTE, width: BILL_W - 2 * PAD, opacity: later(6), fontSize: type.calloutBody, lineHeight: leading.body, color: colour.ink }}>
            The items add up to what was paid, so the bill is saved.
          </div>
        </>
      ) : null}
    </AbsoluteFill>
  );

  if (s <= 0) return pieces;
  // Saved: the whole bill flies into the phone and is filed there.
  const cx = BILL_X + BILL_W / 2;
  const cy = TOP + BILL_H / 2;
  const px = phone.x + phone.w / 2;
  const py = phone.y + phone.h * 0.42;
  const k = mix(1, 0.22, s);
  return (
    <CameraMotionBlur shutterAngle={signature.blur.shutterAngle} samples={signature.blur.samples}>
      <AbsoluteFill style={{ transformOrigin: `${cx}px ${cy}px`, translate: `${mix(0, px - cx, s)}px ${mix(0, py - cy, s)}px`, scale: String(k), opacity: interpolate(s, [0.55, 1], [1, 0], clamp) }}>{pieces}</AbsoluteFill>
    </CameraMotionBlur>
  );
};

export const Counter: React.FC = () => (
  <>
    <Shell kind="phone" rect={phone} from={20} to={65.5} name="S24">
      <ClipLayer cut={cuts.b2Phone} enter="none" />
    </Shell>

    <At from={21} to={27.6} name="Consent">
      <Callout x={side.x} y={Y} maxW={side.maxW} title="Turned on by the owner, with consent" body="Audio is never stored." />
    </At>
    {/* Heard, then Paid, then the check: one bill built in place; on save it flies into the phone. */}
    <At from={HEARD_AT} to={SAVE_AT + 1} name="The bill: heard, paid, the check" enter="none" exit="none">
      <Bill />
    </At>
    <At from={52.2} to={57} name="Surf 10 or 20">
      <Callout x={side.x} y={Y} maxW={side.maxW} kicker="Two different baskets, both ₹30. It asks:" title="Surf ₹10 or ₹20?" />
    </At>
    <At from={57} to={62} name="Paid stamp" enter="none">
      <Stamp x={phone.x + 60} y={phone.y + 430} text="Paid" />
    </At>
    <At from={57.3} to={62} name="Saved 30" delay={motion.exitFrames}>
      <Callout x={side.x} y={Y} maxW={side.maxW} kicker="Saved" title="₹30" />
    </At>
    <At from={58} to={62} name="It asks" delay={motion.stagger}>
      <Hand x={side.x} y={Y + 200} w={side.maxW} style={{ paddingLeft: space.xs }}>
        It asks; it never guesses.
      </Hand>
    </At>
    <At from={62.2} to={65.5} name="Mic off" delay={motion.exitFrames}>
      <Callout x={side.x} y={Y} maxW={side.maxW} title="Mic off" body="Cash sales: one tap." />
    </At>
  </>
);
