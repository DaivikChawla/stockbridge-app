# PROGRESS.md: the hand-off log

Newest entry at the top. Every session, by any person or any agent, adds one entry before it stops. This file is how a fresh session on another account picks up with zero context.

## Template (copy this)

```
## YYYY-MM-DD HH:MM · p<NN> <prompt name> · <who> (<tool / account>)
**Branch / PR:** p<NN>-slug · #PR
**Done:** what now works (link files, screenshots in docs/screens/)
**Not done / next step:** the exact next action, so the next session can start immediately
**Decisions:** anything new (also add to docs/DECISIONS.md)
**Gates:** backend tests ✓/✗ · android build ✓/✗ · web build ✓/✗ · reviewed by codex/agy ✓/✗
**Blockers / questions for Daivik:**
```

---

## 2026-11-26 · p04 market research · Parv
**Branch / PR:** p04-market-research
**Done:** `docs/research/MARKET.md`: the raw deep-research report (`docs/research/raw/research_brief.md`) fact-checked source by source. Contents: 10 deck numbers with labels (VERIFIED / VENDOR CLAIM / ESTIMATE), competitor table, rebuilt market size (₹702 Cr India / ~₹15 Cr Punjab, counting each shop once), ROI check at ₹150/shop/month, and a corrections log. Major fixes: VoiceKhata is now free; Punjab counts use the 2.19% population share; the ₹3,645 Cr figure (counts shops several times) moved to the appendix.
**Not done / next step:** a second deep-research report was not run (optional). Replace the vendor-only expiry numbers with real distributor answers from interviews (05).
**Decisions:** price ₹150/active shop/month throughout.
**Gates:** docs only, no code changed.
**Blockers / questions for Daivik:** at ₹150/shop/month the ROI only works for distributors above ~₹10 Cr turnover. Consider outcome-based pricing, or brands as a payer (ONDC says brands spend ₹200–250 per kirana per month). Are interviews (05) happening?

---

## 2026-11-26 · repo move · Claude (lead session)
**Done:** Development moved to this private repo (`DaivikChawla/stockbridge-app`), with full history. Repo links in the playbook point here now.
The public `DaivikChawla/stockbridge` is the frozen Homingo submission; the playbook files were removed from it. A `homingo-v1` tag or release still needs to be created on GitHub by Daivik.
**Next step:** add Parv (ParvIsGood) and Amogh as collaborators here; everyone runs prompt 00; Daivik runs prompt 01.
**Decisions:** GAVS work stays private until submission (prompt 33 decides public vs clean copy).
**Gates:** backend tests ✓ (15 passed).

---

## 2026-11-25 · playbook · Claude (lead session)
**Done:**
- Added the build playbook: `playbook/` (master workflow, criteria, tools setup, budget, prompts 00–34).
- Added the agent rules (`AGENTS.md`, `CLAUDE.md`), the committed MCP config (`.mcp.json`), helper scripts (`scripts/`) and the `second-opinion` skill.

The code is unchanged: the Python agent still runs from the root, as in the README.

**Next step:** everyone runs `playbook/prompts/00_setup.md`. Then Daivik runs `01_plan_master.md`.
**Decisions:** stack fixed as in AGENTS.md section 4 (native Kotlin + Compose, Next.js, FastAPI); online-first with an outbox.
**Gates:** backend tests ✓ (15 passed).
