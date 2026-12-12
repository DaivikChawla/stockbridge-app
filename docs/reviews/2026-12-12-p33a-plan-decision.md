# Plan decision: task 33a (12 Dec 2026)

**Review used:** none on the plan itself. Daivik's instruction for this task was "one Codex review, fix only real problems, no reviewer subagents unless Codex fails". That one review is spent on the output, as the hostile judge pass of prompt 33 Step 2 item 5 (deck text and README), where it can catch wrong or unlabelled numbers. Gemini (agy) is skipped for the same reason.

**What was checked before building instead:** the plan was read against `playbook/prompts/33_submission_pack.md` Step 2, AGENTS.md sections 5, 6 and 8, and the sources of every number.

**Choices:**
- Deck built from HTML, not native PPTX shapes: no LibreOffice and no python-pptx on this Mac (7 GB free disk), and Anek Latin and Kalam would fall back to other fonts in PowerPoint. The PDF is the copy to submit; the PPTX carries the same renders plus the text in notes.
- Android stills come from the emulator captures already in `docs/screens/android/`, labelled as emulator, not S24.
- Scalability and job creation share a slide, and the title slide carries the team, to stay at 12 slides.
