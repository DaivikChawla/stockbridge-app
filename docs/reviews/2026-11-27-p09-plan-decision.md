# p09 plan: second-opinion decision

Plan: `2026-11-27-p09-plan.md`. Approval waived by Parv.

**Reviewers:** Codex ✓ (`2026-11-27-p09-plan-codex.md`, 9 points). agy ✗: headless mode auto-denied a "command" tool permission, so it produced no answer (empty file removed). It needs an allow-rule in the Antigravity settings; not fixed here.

## Accepted (changed in the build)
1. **Owner approval visible in the re-plan** (Codex 1). The banner now says School Road "said yes to 4 more"; the What changed screen says "approved by both owners"; the board notes say only committed changes reach the driver.
2. **Documents marked as drafts** (Codex 2). Every paper row reads "Draft for the accountant · shop copy" (PRD wording).
3. **Code fallback clearly blocked** (Codex 3, partly). The code sheet stays as a design for when the endpoint exists; the notes say the app hides the link until then and "Owner not there → Retry later" is the working path. Listed in DESIGN.md Open.
4. **Waiting too long** (Codex 5, partly). After 3 minutes without the owner's tap, the stop offers Call and Owner is not there (stop-pickup notes).
5. **Privacy at the counter** (Codex 7). Rule added: a stop screen shows only that stop; re-plan banners and other shops' names appear on the Route screen only.
6. **Map pin size** (Codex 8, partly). Pins 16/19 px radius with 15 px bold numbers; status always icon + words; Listen on Today and on the change.

## Rejected, with reasons
- **"Awaiting approval, do not deliver" state** (Codex 1). The driver projection only carries committed plans (ARCHITECTURE §6): an unapproved change never reaches the driver, so the state cannot occur.
- **More offline states** (Codex 4). Already drawn: Waiting to send, Couldn't send + Send again, and a change that arrived while offline (shown after the outbox sends, so a count is never overwritten). The owner sees both numbers if the plan changed after the count (ARCHITECTURE §6).
- **Full Punjabi on every board** (Codex 6). Same scope as p08: every string has en/hi, Punjabi for shared strings and the three variant screens; the rest is added in prompt 18 (DESIGN.md Open).
- **"Synthetic" tag on distances in the app** (Codex 9). In the app these are real route distances, not claims; the boards' footers and DESIGN.md say the demo route is synthetic.
