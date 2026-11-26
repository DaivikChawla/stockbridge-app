# web/

The Stockbridge distributor dashboard: Next.js (App Router), TypeScript, Tailwind. For now it is a placeholder page; prompt 27 builds the dashboard.

```bash
pnpm install
pnpm dev          # http://localhost:3000 (or scripts/dev-web.sh from the repo root)
pnpm lint && pnpm typecheck && pnpm build
```

- UI strings live in `messages/en.json`, `hi.json` and `pa.json`; no hard-coded copy.
- Tokens come from `design/tokens.json` (prompt 07); no raw colours in components.
- `AGENTS.md` in this folder is written by Next.js for coding agents; the repo rules are in the root `AGENTS.md`.
