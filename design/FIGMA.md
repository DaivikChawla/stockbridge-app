# Figma

> **Old look (5 Dec 2026, ADR-021).** The Figma file holds the p07 "Bahi v1" sheets and is out of date. **Build to design v2** (`design/v2/README.md`; tokens `design/tokens.json` v2.0.0; logo `design/brand/logo/`). The design v2 source is the Claude Design export `design/v2/final/canvas-export.html`.

| File | Link | What |
|---|---|---|
| Stockbridge – Hand-off | https://www.figma.com/design/mxxgvtWXeIOOhBrHzHaynn | Prompt 07: the component sheet (light and dark) and the shop and dashboard kitchen sinks, as images on one page |

Notes:
- The source of truth is `design/tokens.json`, not Figma. The images come from `design/system/render.sh`; re-upload them after a token change.
- Parv's Figma seat is a View seat on the Starter plan, with low MCP call limits, so the file holds images rather than Figma variables and components, and tokens and components share one page instead of two. If the team gets an editor seat, turn `tokens.json` into Figma variables (prompt 08 or later).
