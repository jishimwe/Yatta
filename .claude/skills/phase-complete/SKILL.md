---
name: phase-complete
description: Mark a development phase as complete — updates plans, design docs, and checks for discrepancies
---

# Phase Complete Workflow
1. Update `docs/comic-reader-android-plan.md` and any `docs/features/**/-plan.md` to mark completed items with resolution notes
2. Update `docs/features/` with any new design docs needed
3. Check `dependencies.md` and the "Current Status" block in `CLAUDE.md` for discrepancies with the actual codebase
4. Write all files to the `docs/` directory (never `.claude/plans/`)
5. Summarize what was updated
