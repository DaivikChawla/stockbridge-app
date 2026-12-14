// 2:45 to 3:00. Beat 6: the business model, the team, then the final card.
import React from "react";
import { Img, staticFile } from "remotion";
import { AfterLanding, CountUp, Hand, Outline, Source, Tag } from "../components/paper";
import { At } from "../components/time";
import { colour, grid, leading, motion, tracking, type } from "../design";
import { numbers as n } from "../numbers";
import { font, radius, space } from "../tokens";

const display: React.CSSProperties = { fontSize: type.display, fontWeight: font.weight.extrabold, fontStretch: "112%", letterSpacing: tracking.display, lineHeight: 1 };

const Fee: React.FC = () => (
  <div style={{ position: "absolute", left: grid.x(0), top: 200, width: grid.span(6) }}>
    <Outline at={165.8} until={170.6}>
      <span style={display}>
        <CountUp to={n.feePerShop} at={165.4} prefix="₹" />
      </span>
    </Outline>
    <div style={{ fontSize: type.body + 4, lineHeight: leading.body, marginTop: space.xl, fontWeight: font.weight.semibold }}>per active shop a month, paid by the distributor</div>
    <AfterLanding at={165.4} style={{ marginTop: space.m }}>
      <Tag kind="Our estimate" />
    </AfterLanding>
    <div style={{ fontSize: type.body, marginTop: space.xxl, color: colour.ink }}>Shops use it free.</div>
  </div>
);

const Helpers: React.FC = () => (
  <div style={{ position: "absolute", left: grid.x(0), top: 640, width: grid.span(6) }}>
    <Outline at={170.9} until={173.8}>
      <span style={{ fontSize: type.body, color: colour.ink }}>JanAI Café helpers earn by setting shops up.</span>
    </Outline>
  </div>
);

const Market: React.FC = () => (
  <div style={{ position: "absolute", left: grid.x(7), top: 200, width: grid.span(5) }}>
    <div style={{ ...display, fontSize: type.stat + 8 }}>
      <CountUp to={n.kiranaCroreLow} decimals={1} at={166.2} /> to <CountUp to={n.kiranaCroreHigh} decimals={1} at={166.2} /> crore
    </div>
    <div style={{ fontSize: type.body, marginTop: space.m }}>kirana stores in India</div>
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
      left: grid.x(3),
      top: 230,
      width: grid.span(6),
      boxSizing: "border-box",
      padding: `${space.xxl}px ${space.xxxl}px`,
      background: colour.card,
      border: `1.5px solid ${colour.ink}`,
      borderRadius: radius.large,
    }}
  >
    <div style={{ fontSize: type.title + 12, fontWeight: font.weight.extrabold, fontStretch: "112%", letterSpacing: tracking.title, lineHeight: 1.05 }}>Team Terra</div>
    <div style={{ marginTop: space.xl }}>
      {team.map((name) => (
        <div key={name} style={{ fontSize: type.body + 4, fontWeight: font.weight.semibold, lineHeight: 1.45 }}>
          {name}
        </div>
      ))}
    </div>
    <div style={{ marginTop: space.xl, paddingTop: space.l, borderTop: `1.5px solid ${colour.rule}`, fontSize: type.calloutBody, lineHeight: 1.3, color: colour.quiet }}>
      Thapar Institute of Engineering and Technology, Patiala
    </div>
  </div>
);

const Final: React.FC = () => (
  <div style={{ position: "absolute", left: grid.x(1), top: 180, width: grid.span(10) }}>
    <Img src={staticFile("brand/wordmark.svg")} style={{ width: 620, display: "block" }} />
    <Hand fontSize={type.title + 4} style={{ marginTop: space.xxxl }}>
      Less stock expires. People still decide.
    </Hand>
    <div style={{ marginTop: space.xxxl, fontSize: type.label + 2, color: colour.quiet }}>Try the live dashboard</div>
    <div style={{ fontSize: type.title, fontWeight: font.weight.extrabold, fontStretch: "112%", letterSpacing: tracking.title, marginTop: space.xs }}>stockbridge-three.vercel.app</div>
    <div style={{ marginTop: space.xxxl, fontSize: type.calloutBody, color: colour.ink }}>Team Terra · Thapar Institute, Patiala · Tech4Bharat GAVS Hackathon 2026, problem statement 5.1</div>
  </div>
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
    <At from={173.8} to={176.4} name="Team card" delay={motion.exitFrames}>
      <TeamCard />
    </At>
    <At from={176.4} to={180} name="Final card" exit="none" delay={motion.exitFrames}>
      <Final />
    </At>
  </>
);
