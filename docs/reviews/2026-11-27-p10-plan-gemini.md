# Gemini review: p10-plan (2026-11-27 20:46)

**Question:** Do not run commands or open files: all context is in the text above. Review this dashboard mock-up plan against the AGENTS.md rules and PRD rows included. Rank the top 6 issues with a concrete change each. Under 400 words.

Here are the top 6 issues in the prompt 10 plan, ranked by severity:

1. **Critical — Touch-target floor and 200% font-scaling omitted (`Plan > Rules` vs `AGENTS.md §6`)**  
   The plan allows `44–48 px targets` and omits font-scaling verification. `AGENTS.md §6` requires `48 dp touch targets` and `font scaling to 200% without breaking`.  
   *Change:* Enforce `min-width: 48px; min-height: 48px` on all interactive elements in `src/dashboard.css` and add a 200% root font-size pass to `render.sh`.

2. **High — Scope creep into PRD `OUT` (`Plan > Screens #10` vs `PRD > Distributor dashboard`)**  
   Settings includes `users and roles (owner, staff)`, which conflicts with PRD `OUT: User management beyond a demo login`.  
   *Change:* Remove the users/roles UI from `Screens #10`; show only a single demo-session indicator alongside policy and consent records.

3. **High — Incomplete synthetic/citation labels (`Plan > Screens #1, #9` vs `AGENTS.md §5`)**  
   In `Screens #1`, only `expiry avoided ₹` is tagged `(Synthetic)`, leaving `moved this week` and `stock-outs flagged` untagged. In `Screens #9`, `backtest.json` is tagged Synthetic, but `capture_rules.json` lacks a visible synthetic/dataset tag.  
   *Change:* Add `Synthetic` tags to all simulated KPIs in Overview and explicitly label the capture eval's synthetic dataset/source in `Screens #9`.

4. **High — Partial vernacular coverage (`Plan > Strings` vs `AGENTS.md §5`)**  
   Falling back to English (`"–"` in `STRINGS.md`) for screens 2–11 conflicts with `AGENTS.md §5` ("Every user-facing string comes from resources in English, Hindi and Punjabi").  
   *Change:* Populate `hi` and `pa` entries (marked `needs native review`) for all screens in `src/strings.js`, not just Overview and Agent run.

5. **Medium — Output path & treatment taxonomy drift (`Plan > Output`, `Screens #3` vs `PRD`)**  
   Writing to `design/screens/dashboard/` diverges from the prompt's `design/screens/web/`, and `Screens #3` adds a `Too far out` treatment absent from PRD (`take back, clearance, refuse`).  
   *Change:* Standardize on `design/screens/web/` and restrict `Screens #3` segmented filters to the three PRD treatments (demonstrating empty states on a dedicated state board or zero-match filter).

6. **Medium — Missing live-twin indicator & automated token checks (`Plan > Screens #2`, `After building` vs `PRD`, `AGENTS.md §6–7`)**  
   `Screens #2` omits the PRD MUST `updating live when a sale saves` state, and `After building` lacks an automated check for raw hex values or missing `strings.js` keys.  
   *Change:* Add a live-sync timestamp/status to `Screens #2` and fail `render.sh` if any CSS uses raw hex or unresolved string keys.
