---
type: home
tags:
  - type/home
---

# Yatta — Docs Home

Local-first, tablet-first comic reader for Android. Start at [[../CLAUDE|CLAUDE.md]] for the overview.

## The Plan
- [[comic-reader-android-plan]] — product vision, market analysis, format decisions, phased roadmap.

## Working Docs
- [[process]] — implementation workflow (plan → layers → tests → design doc)
- [[architecture]] — MVVM + the `ComicSource` reader engine and decode pipeline
- [[dependencies]] — tech stack, versions, AGP 9 notes
- [[style-guide]] — project coding conventions
- [[coding-guidelines]] — official Android/Compose/Kotlin guidance
- [[token-optimization]] — working efficiently with Claude Code

## Features
Feature plans and design docs live under `docs/features/<feature-name>/`:
- `<feature-name>-plan.md` — written and approved **before** implementation
- `<feature-name>-design.md` — written **after**, documenting what was actually built

## Outstanding Work
[[bug-tracking-plan]] holds the current open-item list (code defects, the `needs-device` block, the
settings audit's Pass 3), what has been verified and should not be re-investigated, and two undecided
questions: where outstanding work should live, and whether in-app bug reporting folds into
[[crash-visibility-plan]].

## Phase Tracker
Current phase and next milestone are recorded at the bottom of [[../CLAUDE|CLAUDE.md]]
("Current Status"). The make-or-break milestone is **Phase 1**: reader fidelity must beat Mihon
before moving on. Note that section has drifted from the code — see [[bug-tracking-plan]]'s Context.
