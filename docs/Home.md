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
- [[project-history]] — what has shipped, phase by phase (narrative, not state)

## Features
Feature plans and design docs live under `docs/features/<feature-name>/`:
- `<feature-name>-plan.md` — written and approved **before** implementation
- `<feature-name>-design.md` — written **after**, documenting what was actually built

## Outstanding Work
**GitHub Issues is the source of truth for state** — `gh issue list`, or
[github.com/jishimwe/Yatta/issues](https://github.com/jishimwe/Yatta/issues). Labels: `bug`,
`needs-device`, `audit-pass-3`, `polish`, `question`, `chore`. A commit closes an issue with
`Fixes #N`; nothing closes because someone remembered to edit a file.

Docs stay authoritative for *narrative*: a design doc's **Known gaps** section explains the gap and
cites its issue number rather than restating status. [[bug-tracking-plan]] records why it works this
way, and what was verified on 2026-08-09 so it is not re-investigated.

## Phase Tracker
Current phase and next milestone are recorded at the bottom of [[../CLAUDE|CLAUDE.md]]
("Current Status"), which is now orientation only. The make-or-break milestone is **Phase 1**: reader
fidelity must beat Mihon before moving on. What has already shipped is in [[project-history]]; the
most recent evidence about actual behaviour is [[project-state-2026-08-10]].
