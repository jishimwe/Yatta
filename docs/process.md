---
type: guide
tags:
  - type/guide
---

# Implementation Process

This document outlines the step-by-step workflow for implementing features in Yatta.

## When to Stop and Ask

Before starting any work, stop and ask for clarification if:

- The user's request is ambiguous or could be interpreted multiple ways
- Multiple valid approaches exist (present options with trade-offs)
- The design decision will significantly affect future features — especially the `ComicSource`
  contract, the decode pipeline, the Room schema, or the reading-direction model
- You're unsure about scope (what's included vs. what should be separate)

## Feature Implementation Workflow

### Step 1: Confirm Scope

If the request is ambiguous, ask clarifying questions before writing any plan or code.

**Example clarifying questions:**
- "Should this handle CBR now, or only CBZ/folder until the Phase 5 archive work?"
- "Do you want approach A (simpler, less flexible) or B (more complex, more extensible)?"
- "Should the reader remember this setting per-comic or per-series?"

### Step 2: Write Plan Doc

For any new feature or significant change:

1. **Read existing code first** to understand current structure
2. **Create** `docs/features/<feature-name>/<feature-name>-plan.md` following the required sections:
   - Context
   - Scope
   - Approach
   - Tasks
   - Dependencies (delete if none)
   - Open questions (delete if none)
   - Verification
3. **Verify dependency versions** (only for NEW or UPDATED dependencies):
   - Search the web for the latest stable version
   - Verify compatibility with AGP 9 / Kotlin 2.2.10 / min SDK 34
   - Check correct group/artifact names
   - For existing dependencies in `libs.versions.toml`, assume they're current
4. **Note any required user actions** in Layer 1 if the feature needs external setup
   (e.g., a SAF folder permission, a test corpus of comics, a signing key)
5. **Present the plan** and **WAIT for explicit approval**
   - Approval signals: "approved", "proceed", "looks good", "go ahead"
   - If changes requested, revise the plan before proceeding
   - Do NOT start coding until explicitly approved

### Step 3: Implement Incrementally

After receiving approval, implement in small, compilable layers. **Never write all files before the first build.**

#### Layer 1: Dependencies and Build Config
- Add new dependencies to `gradle/libs.versions.toml`
- Update `build.gradle.kts` files
- Run `assembleDebug` and fix any build errors
- Briefly explain what was added and why

#### Layer 2: Models, Domain, and Data Layer
- Add or modify data classes in `model/` and use-cases in `domain/`
- Add or modify DAOs, database entities in `data/local/`
- Add or modify repositories in `data/`
- For reader work: implement or extend a `ComicSource` in `reader/source/`
- Run `assembleDebug` and fix any build errors
- Explain the data structure and flow

#### Layer 3: Dependency Injection and ViewModel
- Add DI modules in `di/` if needed
- Create or modify ViewModel with state and event handling
- Run `assembleDebug` and fix any build errors
- Explain the state management approach

#### Layer 4: UI Composables
- Create screen composable with ViewModel
- Create content composable for testing
- Create any supporting composables
- Wire up navigation if needed (adaptive list-detail where appropriate)
- Run `assembleDebug` and fix any build errors
- Explain the component hierarchy and user flow

#### Layer 5: Tests
- Add unit tests for ViewModel and repository
- For `ComicSource`/decode work: test against a corpus of weird real files (mixed image
  types, nested folders, broken archives, giant pages, missing/odd `ComicInfo.xml`, RTL manga)
- Add UI tests if critical user flow
- Run `test` and fix any failures
- Explain test coverage

### Step 4: Write Design Doc

After implementation is complete and builds successfully:

1. Create or update `docs/features/<feature-name>/<feature-name>-design.md`
2. Follow the required sections: Overview, What was built, Design decisions, Known gaps (delete if none)
3. Document what was **actually** built (may differ from plan)
4. Include key design decisions and trade-offs
5. **Open an issue for every entry under Known gaps**, and cite its number in the doc

### Step 5: Iterate if Needed

If changes are requested after initial implementation: make the change, re-test with
`assembleDebug` and `test`, and update the design doc if decisions changed.

## Code Development Guidelines

### Before Writing Code
- **Read existing files** to understand current structure
- **Follow existing patterns** (MVVM, naming conventions, file organization)
- **Plan minimal changes** focused on what was requested

### While Writing Code
- **Explain before each layer**: Briefly describe what and why
- **Build incrementally**: Don't skip the `assembleDebug` steps
- **Fix errors immediately**: Don't accumulate build failures
- **Stay focused**: No drive-by refactors or style changes

### Dependency Management
- **Never hardcode versions** in `build.gradle.kts`
- All dependencies go in `gradle/libs.versions.toml`
- When adding a **NEW** dependency: search web for latest stable, verify AGP 9 / Kotlin 2.2.10
  compatibility, check correct group/artifact names
- When **updating** an existing dependency: search web to verify compatibility
- For dependencies already in the catalog with no changes requested: assume versions are current

### Testing Strategy
- Write unit tests for all ViewModels (state transitions, event handling)
- Write unit tests for repositories and every `ComicSource`
- Use Turbine for testing StateFlow / Flow emissions
- Write UI tests for critical flows (reader gestures, library navigation) when requested
- Ensure tests pass before marking a feature complete

## Quality Checklist

Before considering a feature complete, verify:

- ✅ `.\gradlew.bat ktlintFormat` auto-fixes formatting
- ✅ `.\gradlew.bat ktlintCheck` passes
- ✅ `.\gradlew.bat assembleDebug` succeeds
- ✅ `.\gradlew.bat test` passes
- ✅ Follows style-guide.md patterns (MVVM, naming, state hoisting)
- ✅ No hardcoded strings
- ✅ Files under 300 lines
- ✅ Error states handled in UI
- ✅ Testable composable pattern is followed (Screen + ScreenContent)
- ✅ Files are in correct packages per architecture.md
- ✅ All required sections in the design doc are complete

## Documentation Standards

### Plan Doc Template

```markdown
---
type: plan
feature: <feature-name>
status: planned
tags:
  - type/plan
  - status/planned
  - feature/<feature-name>
---

# <Feature Name> - Plan

## Context
[Why is this needed? What problem does it solve?]

## Scope
**Included:**
- [What's being built]

**Excluded:**
- [What's explicitly not included]

## Approach
[What will be done and WHY this approach over alternatives]

## Tasks
1. [Concrete step with what and why]
2. [Another concrete step]

## Dependencies
[New or updated libraries with verified versions, or delete this section]

## Open questions
[Anything uncertain or needing user input, or delete this section]

## Verification
- `assembleDebug` succeeds after each task
- `test` passes all tests
- Manual: [How to manually verify it works — e.g., open this CBZ on a tablet and zoom]
```

### Design Doc Template

```markdown
---
type: design
feature: <feature-name>
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/<feature-name>
---

# <Feature Name> - Design

## Overview
[One paragraph: what was built]

## What was built
- `path/to/File.kt`: [Brief description]

## Design decisions
- **Decision 1**: [What was chosen and why]

## Known gaps
- **[gap] — #N**: [why it is a gap, what would close it]
- **[gap]** — *no issue: [why it is deliberately untracked — excluded scope, accepted risk, a
  standing process]*
- **~~[gap]~~ — closed [date]**: [the evidence that closed it]
```

Every bullet under `Known gaps` is in exactly one of those three states and has to say which:
**tracked** (cites `#N`), **deliberately untracked** (`no issue`, and why), or **closed**
(`closed`/`fixed`/`resolved`/`moot`, and the evidence). `track.py check` enforces it — a described
gap that names none of the three is invisible to `gh issue list`, which is how 25 docs' worth
accumulated before #67. Delete the section entirely if there are no gaps.

`status:` takes exactly four values — `planned`, `in-progress`, `implemented`, `superseded` — defined
in `CLAUDE.md` § *Obsidian Doc Format*, along with the filename rule for supplementary docs. Keep the
`status/*` tag in step with the field.

## Tracking Outstanding Work

**GitHub Issues holds state; docs hold narrative.** The two do not compete, and neither restates the
other.

| Where | Holds | Rule |
|---|---|---|
| **Issues** | anything actionable and unfinished | the single source of truth for *state* |
| **Design docs** | why it was built that way, what is known-broken | each gap cites its issue number |
| **`CLAUDE.md`** | orientation only | never a backlog |

### The three scales

Work is tracked at three sizes. Each has exactly one owner and a **mechanical** close, so nothing
depends on someone remembering to edit a file:

| Scale | Owner | Closes by |
|---|---|---|
| **Item** — a bug, chore, question, device check | a GitHub Issue | `Fixes #N` in the commit |
| **Task** — one step inside a feature | a `- [ ]` line in the plan's **Task board** | checking the box in the commit that lands it |
| **Feature** — a plan-sized unit | *derived*, never hand-typed | computed from the two above |

Every active plan opens with a `## Task board` — a flat checklist that is the feature's state. The
sections below it stay authoritative for *how*; the board is *what's left*. When a plan has no board,
its progress is untrackable and `track.py check` says so.

### `docs/tools/track.py`

```bash
python docs/tools/track.py board   # what's live: per-feature progress, open tasks, linked issues
python docs/tools/track.py check   # exit 1 on drift — runs in pre-push
python docs/tools/track.py fix     # repair the mechanical drift, regenerate the Home.md index
```

`check` enforces: frontmatter present and in-vocabulary, `status:` in step with its `status/*` tag,
filenames matching their directory, every wikilink resolving, no links to Claude memory slugs, an
active feature having a task board, every design doc's **Known gaps** bullets each naming an issue or
saying why they need none, the `Home.md` index being current — and the one that matters most,
**declared status agreeing with the evidence**.

Status is treated as a *claim to verify*, not a fact. A design doc proves the feature was built; a
`> **Superseded**` banner proves a doc was retired; task boxes prove progress. Where the artefacts
prove nothing, the declared value stands — absence of a design doc is not evidence of anything, since
plenty of shipped features never got one. `fix` rewrites only what is proven; the rest it reports and
leaves to a human.

Issues roll up to features through a `feature/<name>` label. Issues without one are item-scale work
and appear on the board under *not tied to a feature* — that is normal, not a defect.

The decisive property is that an issue closes **mechanically** — `Fixes #N` in a commit — so "open"
means something. A markdown checklist, and plan frontmatter `status:`, both close only when a human
remembers to edit a file; the `status:` field is already recorded as unreliable evidence of shipped
state.

Conventions:

- **Labels**: `bug`, `polish`, `needs-device` (hardware verification, a genuinely different kind of
  debt from a code defect), `audit-pass-3`, `question` (a design call, not a defect), `chore`.
- **Close with the commit**, via `Fixes #N` — not by editing a doc afterwards.
- **A design call is an issue too.** "Decide whether X is intended" is actionable and unfinished; it
  is labelled `question`, not left in prose.
- Feature-sized work stays a **plan doc** under `docs/features/`. Issues are for items smaller than a
  plan, or for the residue a plan left behind.

See [[bug-tracking-plan]] for the reasoning and the honest counter-argument (issues sit outside the
Obsidian `[[wikilink]]` graph and need an explicit `gh` call).

## Working Efficiently with Claude Code

Context is finite; when it fills, details get missed. These habits keep sessions lean.

- **Be specific.** "Fix the EXIF rotation in `reader/decode/PageDecoder.kt` — pages shot in portrait
  render sideways" reads one file. "Fix the reader" reads two whole packages.
- **One layer per turn**, per the workflow above. Each layer touches only its own files.
- **Reference, don't duplicate.** In plan/design docs, link instead of pasting — `[[architecture]]`
  for the MVVM/`ComicSource` pattern, a real file path for an example of a pattern in use. A doc that
  restates another doc is a doc that will disagree with it later.
- **Paste the actual error**, not "figure out what's wrong" — a compiler message plus its file is a
  targeted read; a vague symptom is a search.
- **Start a new conversation** when a feature is done, when switching features, or when moving from
  implementation to testing. Write the design doc *first* so the context lands in documentation
  rather than dying with the session, then carry forward one paragraph — not the whole history.

## Anti-Patterns to Avoid

- ❌ Writing all files before first build
- ❌ Skipping `assembleDebug` between layers
- ❌ Making unrelated refactors
- ❌ Hardcoding dependency versions
- ❌ Copying code from old projects without adapting
- ❌ Adding features not in the approved plan
- ❌ Ignoring build warnings
- ❌ Committing code that doesn't compile
- ❌ Decoding images on the main thread or loading a whole archive into memory
- ❌ Nearest-neighbor / low-quality downscaling — fidelity is the product
- ❌ Putting format-specific logic in the reader UI — it belongs behind `ComicSource`
- ❌ Using `fallbackToDestructiveMigration` — write explicit `Migration` objects
- ❌ Putting Context-dependent code (SAF launchers, ActivityResultLauncher) in ViewModels — keep it in composables, pass results via events
- ❌ Removing debug logs without asking — they are runtime evidence, not noise
- ❌ Cleaning code that isn't working yet — clean only after it builds, passes tests, and is confirmed correct
