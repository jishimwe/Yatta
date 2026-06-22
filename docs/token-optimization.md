---
type: guide
tags:
  - type/guide
---

# Token Optimization Guide

How to work efficiently with Claude Code on Yatta and avoid running out of context.

## The Problem

Every file read, response, and doc consumes context. When it fills up, responses slow down, details
get missed, and you may have to restart. The fixes below keep sessions lean.

## Quick Wins

### 1. Be specific in prompts
```
❌ "Fix the reader"           → reads the whole ui/reader/ + reader/ packages
✅ "Fix the EXIF rotation in reader/decode/PageDecoder.kt — pages shot in portrait render sideways"
```

### 2. Work in layers (this is the process)
One layer per focused turn, building after each: deps → models/domain → reader engine / data →
ViewModel → UI → tests → design doc. Each layer touches only the files relevant to it.

### 3. Start fresh between features
Feature complete (plan → implement → test → design doc)? Switching features? Moving from
implementation to testing? Start a new conversation and carry forward a one-paragraph summary, not
the whole history.

## Reference, Don't Duplicate

In plan/design docs, link instead of pasting:

```markdown
✅ Architecture: MVVM + ComicSource engine (see docs/architecture.md).
✅ State: sealed-interface UiState pattern (see ui/reader/ReaderViewModel.kt for an example).
```

## Carry Context Forward

When starting fresh, give minimal context:

```
"Continue the reader engine. ComicSource + ZipComicSource + the decode pipeline are done and build.
Next: add PdfComicSource (PDFium) behind the same interface. See ui/reader and reader/source."
```

Not a paste of the previous five sessions.

## Modular Docs (already set up)

Claude only reads what a task needs:
- `CLAUDE.md` — core essentials, loaded first
- `process.md` — when implementing
- `architecture.md` — when architecting
- `dependencies.md` — when touching deps
- `style-guide.md` / `coding-guidelines.md` — when coding
- `docs/features/<feature>/*-plan.md` — only for the feature in flight

## Session Boundaries

Start a new conversation when a feature is complete, when switching features, when moving from
implementation to testing, or when context feels cluttered. Write the design doc first so context is
preserved in documentation rather than the conversation.

## Let the Build Guide You

Paste the actual compiler error and the file, rather than asking Claude to "figure out what's wrong"
(which forces broad reading):

```
✅ "assembleDebug failed: 'Unresolved reference: hiltViewModel' in ReaderScreen.kt — fix the import/dep"
```
