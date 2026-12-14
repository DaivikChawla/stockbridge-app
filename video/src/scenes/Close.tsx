// 2:45 to 3:00. Beat 6: the business model, the team, then the final card.
import React from "react";
import { Img, staticFile } from "remotion";
import { AfterLanding, CountUp, Hand, LedgerPage, Outline, Source, Tag } from "../components/paper";
import { At } from "../components/time";
import { colour, grid, leading, motion, tracking, type } from "../design";
import { numbers as n } from "../numbers";
import { FINAL_CARD_AT } from "../timeline";
import { font, radius, space } from "../tokens";

const display: React.CSSProperties = { fontSize: type.display, fontWeight: font.weight.extrabold, fontStretch: "112%", letterSpacing: tracking.display, lineHeight: 1 };

const Fee: React.FC = () => (
  <div style={{ position: "absolute", left: grid.x(0), top: 170, width: grid.span(6) }}>
    <Outline at={165.8} until={170.6}>
      <span style={display}>
        <CountUp to={n.feePerShop} at={165.4} prefix="₹" />
      </span>
    </Outline>
    <div style={{ fontSize: type.calloutTitle, lineHeight: leading.body, marginTop: space.xl, fontWeight: font.weight.semibold }}>per active shop a month, paid by the distributor</div>
    <AfterLanding at={165.4} style={{ marginTop: space.m }}>
      <Tag kind="Our estimate" />
    </AfterLanding>
    <div style={{ fontSize: type.calloutTitle, marginTop: space.xl, color: colour.ink }}>Shops use it free.</div>
  </div>
);

const Helpers: React.FC = () => (
  <div style={{ position: "absolute", left: grid.x(0), top: 700, width: grid.span(12) }}>
    <Outline at={170.9} until={173.8}>
      <span style={{ fontSize: type.title - 8, fontWeight: font.weight.semibold, color: colour.ink }}>JanAI Café helpers earn by setting shops up.</span>
    </Outline>
  </div>
);

const Market: React.FC = () => (
  <div style={{ position: "absolute", left: grid.x(7), top: 170, width: grid.span(5) }}>
    <div style={{ ...display, fontSize: type.displaySmall - 24, lineHeight: 1.05 }}>
      <CountUp to={n.kiranaCroreLow} decimals={1} at={166.2} /> to <CountUp to={n.kiranaCroreHigh} decimals={1} at={166.2} />
      <br />
      crore
    </div>
    <div style={{ fontSize: type.calloutTitle, marginTop: space.l, fontWeight: font.weight.semibold }}>kirana stores in India</div>
    <AfterLanding at={166.2}>
      <Source style={{ marginTop: space.s }}>Source: AICPDF; DPIIT/ONDC</Source>
    </AfterLanding>
  </div>
);

const team = ["Daivik Chawla", "Amogh Anand", "Parv Dua"];

const TeamCard: React.FC = () => (
  <div
    style={{
      position: "absolute",
      left: grid.x(2),
      top: 190,
      width: grid.span(8),
      boxSizing: "border-box",
      padding: `${space.xxxl}px ${space.xxxl}px`,
      background: colour.card,
      border: `1.5px solid ${colour.ink}`,
      borderRadius: radius.large,
    }}
  >
    <div style={{ fontSize: type.displaySmall - 24, fontWeight: font.weight.extrabold, fontStretch: "112%", letterSpacing: tracking.display, lineHeight: 1.05 }}>Team Terra</div>
    <div style={{ marginTop: space.xl }}>
      {team.map((name) => (
        <div key={name} style={{ fontSize: type.calloutTitle + 4, fontWeight: font.weight.semibold, lineHeight: 1.4 }}>
          {name}
        </div>
      ))}
    </div>
    <div style={{ marginTop: space.xl, paddingTop: space.l, borderTop: `1.5px solid ${colour.rule}`, fontSize: type.body, lineHeight: 1.3, color: colour.quiet }}>
      Thapar Institute of Engineering and Technology, Patiala
    </div>
  </div>
);

/** The closing card: the carbon sheet again, so the film ends where it began. */
const Final: React.FC = () => (
  <LedgerPage sheet="carbon">
    <Img src={staticFile("brand/wordmark-reversed.svg")} style={{ position: "absolute", left: grid.x(0), top: 200, width: 900 }} />
    <Hand x={grid.x(0)} y={440} w={grid.span(12)} fontSize={type.hand + 24} sheet="carbon">
      Less stock expires. People still decide.
    </Hand>
    <div style={{ position: "absolute", left: grid.x(0), top: 600, fontSize: type.label + 4, color: colour.dark.inkSoft }}>Try the live dashboard</div>
    <div style={{ position: "absolute", left: grid.x(0), top: 636, fontSize: type.title + 12, fontWeight: font.weight.extrabold, fontStretch: "112%", letterSpacing: tracking.title, color: colour.dark.ink }}>
      stockbridge-three.vercel.app
    </div>
    <div style={{ position: "absolute", left: grid.x(0), top: 790, fontSize: type.label + 4, color: colour.dark.inkSoft }}>
      Team Terra · Thapar Institute, Patiala · Tech4Bharat GAVS Hackathon 2026, problem statement 5.1
    </div>
  </LedgerPage>
);

export const Close: React.FC = () => (
  <>
    <At from={165.2} to={173.8} name="Fee">
      <Fee />
    </At>
    <At from={166.0} to={173.8} name="Market" delay={5}>
      <Market />
    </At>
    <At from={170.8} to={173.8} name="Helpers">
      <Helpers />
    </At>
    <At from={173.8} to={FINAL_CARD_AT} name="Team card" delay={motion.exitFrames}>
      <TeamCard />
    </At>
    <At from={FINAL_CARD_AT} to={180} name="Final card" exit="none" enter="fade">
      <Final />
    </At>
  </>
);
