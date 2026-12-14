// 2:25 to 2:45. Beat 5, what we measured. Numbers and labels as in the deck (slide 6).
import React from "react";
import { interpolate } from "remotion";
import { ClipLayer, Shell } from "../components/footage";
import { AfterLanding, CountUp, Outline, Source, Tag } from "../components/paper";
import { At, useFramesSince } from "../components/time";
import { BROWSER_BAR, BROWSER_BORDER, colour, grid, leading, motion, type Rect, tracking, type } from "../design";
import { numbers as n } from "../numbers";
import { cuts } from "../timeline";
import { font, radius, space } from "../tokens";

const HALF = grid.span(6);
const BAR_MAX = 300;
const title: React.CSSProperties = { fontSize: type.title, fontWeight: font.weight.extrabold, fontStretch: "112%", letterSpacing: tracking.title, lineHeight: leading.title };
const big: React.CSSProperties = { fontSize: type.displaySmall, fontWeight: font.weight.extrabold, fontStretch: "112%", letterSpacing: tracking.display, lineHeight: 1 };
/** The two rows of the Results table that matter, cropped and scaled up across the page. */
const STRIP_Y = 272;
const STRIP: Rect = { x: grid.x(0), y: STRIP_Y, w: grid.span(12), h: BROWSER_BAR + 2 * BROWSER_BORDER + 157 };
const NUM_Y = STRIP.y + STRIP.h + 72;

/** A bar that grows or shrinks over the count, eased like the number beside it. */
const Bar: React.FC<{ at: number; from: number; to: number; colour: string; max: number }> = ({ at, from, to, colour: c, max }) => {
  const since = useFramesSince(at);
  const w = interpolate(since, [0, motion.countFrames + 8], [from, to], { extrapolateLeft: "clamp", extrapolateRight: "clamp", easing: motion.countEase });
  return <div style={{ height: 36, width: Math.max(4, (w / max) * BAR_MAX), background: c, borderRadius: radius.extraSmall }} />;
};

const Heading: React.FC = () => (
  <div style={{ position: "absolute", left: grid.x(0), top: grid.stageTop + 40, width: grid.span(12), display: "flex", alignItems: "center", gap: space.xl }}>
    <div style={title}>Bills saved wrong without warning</div>
    <Tag kind="Synthetic" text={`Synthetic: ${n.upiBills} UPI sales`} />
  </div>
);

/** One of the two hero numbers: what it is, then the count, as big as the page allows. */
const Hero: React.FC<{ x: number; label: string; from?: number; to: number; at: number }> = ({ x, label, from, to, at }) => (
  <div style={{ position: "absolute", left: x, top: NUM_Y, width: HALF }}>
    <div style={{ fontSize: type.calloutTitle + 4, fontWeight: font.weight.semibold, color: colour.ink }}>{label}</div>
    <div style={{ ...big, fontSize: type.display + 70, marginTop: space.m }}>
      <CountUp from={from} to={to} at={at} />
    </div>
  </div>
);

const Backtest: React.FC = () => (
  <div style={{ position: "absolute", left: grid.x(0), top: 240, width: grid.span(12) }}>
    <div style={title}>Expired stock, a year of a simulated distributor</div>
    <div style={{ display: "flex", alignItems: "baseline", gap: space.xxxl, marginTop: space.xl }}>
      <Outline at={162.6} until={164.7}>
        <span style={{ ...big, fontSize: type.display }}>
          −<CountUp to={n.expiredDropPct} at={157.6} />%
        </span>
      </Outline>
      <span style={{ fontSize: type.body + 8, fontWeight: font.weight.bold }}>
        {n.backtestShops} shops, {n.backtestYears} year
      </span>
    </div>
    <AfterLanding at={157.6} style={{ marginTop: space.l }}>
      <Tag kind="Synthetic" />
    </AfterLanding>
    <div style={{ display: "grid", gridTemplateColumns: `${grid.span(3)}px 1fr`, alignItems: "center", rowGap: space.m, marginTop: space.xxl, fontSize: type.calloutBody }}>
      <span>Without the agent: ₹{n.expiredBeforeLakh} lakh</span>
      <Bar at={158.2} from={0} to={n.expiredBeforeLakh} colour={colour.quiet} max={n.expiredBeforeLakh / 2.4} />
      <span>With the agent: ₹{n.expiredAfterLakh} lakh</span>
      <Bar at={158.8} from={0} to={n.expiredAfterLakh} colour={colour.ink} max={n.expiredBeforeLakh / 2.4} />
    </div>
    <Source style={{ marginTop: space.xl }}>A simulated distributor with {n.backtestShops} shops, over a full year, 6 runs</Source>
  </div>
);

export const Evals: React.FC = () => (
  <>
    <At from={145.0} to={157.0} name="Heading">
      <Heading />
    </At>
    <Shell kind="browser" rect={STRIP} from={145} to={157.0} name="Dashboard: results, the checksum rows" delay={motion.stagger}>
      <ClipLayer cut={cuts.b5Evals} enter="none" />
    </Shell>
    <At from={145.4} to={157.0} name="Reading the words only" delay={2 * motion.stagger}>
      <Hero x={grid.x(0)} label="Words only: bills saved wrong" to={n.wrongWordsOnly} at={145.8} />
    </At>
    <At from={153.2} to={157.0} name="Checked against the UPI amount">
      <Hero x={grid.x(6)} label="With the UPI check: wrong" from={n.wrongWordsOnly} to={n.wrongWithChecksum} at={153.4} />
    </At>
    <At from={157.0} to={165.5} name="Backtest numbers" delay={motion.exitFrames}>
      <Backtest />
    </At>
  </>
);
