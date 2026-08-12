---
type: plan
feature: audit-housekeeping
status: in-progress
tags:
  - type/plan
  - status/in-progress
  - feature/audit-housekeeping
---

# Audit Housekeeping — Plan

Closes the three **housekeeping** findings from the 1 Aug 2026 full audit. The audit's
correctness findings (F1 reader RTL, F2 overlay scrim, F3 `xN` filenames) are **not** in this
plan — they are user-visible behaviour fixes and are tracked separately.

Source: *Yatta — Full Audit, 1 Aug 2026* — F6, plus the two "Drift" rows in the Quality &
hygiene ledger.

## Task board

<!-- Tracked by docs/tools/track.py: check a box in the commit that lands the work.
     The sections below stay authoritative for HOW; this board is the state. -->

- [x] Backfill `year` / `edition` in the rescan heal path + `MediumDetector` Volume rule (`9844666`)
- [x] Correct the stale Phase 4 status block in `CLAUDE.md` (`8525577`)
- [x] Split `LibraryScreenContent` and `ComicSheetContent` under the 300-line cap (`d4e4bf7`)
- [ ] Device check: rescan actually populates the ~126 rows, and no label gains a year suffix
- [ ] Deferred: the `AnchoredGlassSheet` split (tracked as its own feature, [[anchored-modals-plan]])

## Scope

| # | Item | Audit ref |
|---|------|-----------|
| 1 | Backfill `comics.year` / `comics.edition` in the rescan heal path | F6 |
| 2 | Correct the stale Phase 4 status in `CLAUDE.md` | Ledger — Drift |
| 3 | Split two files over the 300-line cap | Ledger — Drift |

**Explicitly out of scope**, and why:

- **Task 10 of Phase 4** (write `window-adaptivity-design.md`, run the Tab S11 verification
  matrix, flip the phase markers). Item 2 only corrects what `CLAUDE.md` *claims*; it does not
  close the phase. Task 10 needs a device.
- **`AnchoredGlassSheet.kt` (516 lines)** — see §3.
- **The `Air Gear Omnibus` zero-comic series row.** The audit flagged it "for completeness, not
  for action": every query filters it via `HAVING COUNT(c.id) > 0` and the repository documents
  it as expected.
- The uncommitted `HeroGround.kt` tweak, `.obsidian/workspace.json` and
  `.claude/settings.local.json` in the working tree — these belong to another session.

---

## 1. Backfill `year` / `edition` in the heal path

### The finding

`comics.year` and `comics.edition` are populated for **0 of 329** rows on the live device, even
though 126 filenames carry a `(YYYY)` token `ComicNameParser` already knows how to read. The
columns landed in the `number_kind` migration; the fast rescan path carries the stored `null`
forward verbatim, so no amount of rescanning fills them.

`LibraryScanWorker.kt` heals `number_kind` this way but deliberately skips these two:

```kotlin
// `year`/`edition` share the same migration gap and are deliberately left
// alone here: nothing observed depends on them and re-deriving is not free of risk.
```

### Why "nothing depends on them" is not quite true

`year` **does** have a live consumer chain, which is what makes the backfill worth doing and
also what makes it risky:

```
ComicDisplayName.label()          → builds ParsedComicName(year = comic.year, …)
  └─ MediumDetector.detect()      → rule: numberKind == Volume && year == null ⇒ Manga
       └─ ComicNameFormatter      → Manga branch prints NO year suffix
                                     Unknown branch prints " (YYYY)"
```

`MediumDetector.detect` has exactly **one** production caller (`ComicDisplayName.kt:28`), so the
blast radius is bounded and fully analysable.

Today every row has `year == null`, so every Volume-kind comic without a language/RTL signal
resolves to `Medium.Manga` and renders `"Series Vol. 01"`. **Backfilling `year` alone would flip
those 126 rows to `Medium.Unknown`**, and their labels would silently gain a ` (2006)` suffix
across the library grid, series detail and hero. That is the risk the code comment was gesturing
at, and it is why this is not a one-line change.

`edition` has no such chain — it is written into `ParsedComicName` but `ComicNameFormatter` never
reads it. Backfilling it is inert today.

### The decision

**Backfill both columns, and simultaneously make `MediumDetector` independent of the backfill**
by dropping the `&& parsedName.year == null` clause from the Volume rule.

Rationale: with `year` null everywhere today, that clause is *already* always true in practice —
Volume ⇒ Manga is the observed behaviour on all 329 rows. Removing the clause therefore
**preserves exactly what the app renders today** while making the outcome independent of whether
`year` is populated. The alternative — backfilling and accepting the reclassification — would
change 126 visible labels as a side effect of a housekeeping pass, which is not acceptable.

Chapter- and Issue-kind rows are unaffected by the ordering change: Chapter-kind already falls
through to `Unknown`, and the `Issue && year != null ⇒ Comic` rule is untouched (and only becomes
*reachable* once `year` is populated, which is the intended improvement).

Dropping the columns instead was considered and rejected: `year` has a real consumer, the parser
already derives both for free, and the `Issue + year ⇒ Comic` rule is dead code without them.

### Changes

1. **`data/scan/LibraryScanWorker.kt`** (~lines 249–250) — in the fast path, mirror the existing
   `healedNumberKind` treatment:
   ```kotlin
   year = existing.year ?: comicNameParser.parse(displayName).year,
   edition = existing.edition ?: comicNameParser.parse(displayName).edition,
   ```
   Reuse the single existing `parse(displayName)` result rather than parsing three times — the
   `healedNumberKind` line above already calls it. Backfill **only when absent**, same rule as
   `number_kind`: a stored value may have come from richer evidence (`ComicInfo.xml`) than the
   filename.
2. Replace the "deliberately left alone" comment with a short note recording that they are now
   healed and that `MediumDetector` no longer routes on `year` being null.
3. **`model/MediumDetector.kt`** — change the Volume rule to `numberKind == Volume ⇒ Manga`,
   dropping the year clause. Comment it with the reason (a populated `year` must not reclassify a
   volume-numbered release).

`ComicDao`'s upsert already does `year = entity.year ?: existing.year`, so healed values persist
correctly. **No schema change, no migration** — the columns already exist.

### Tests

- `MediumDetectorTest` — add: Volume-kind **with** a year still resolves to `Manga`; `Issue` +
  year still resolves to `Comic`.
- `ComicDisplayNameTest` — add a regression case: a Volume-kind comic with `year = 2006` set
  renders **without** a ` (2006)` suffix (this is the guard on the 126 rows).
- `LibraryScanWorker` heal test (mirror whatever covers `healedNumberKind`) — a stored row with
  null `year`/`edition` and a filename carrying `(2006)` comes back populated; a row with an
  existing value is **not** overwritten.

---

## 2. Correct the stale Phase 4 status in `CLAUDE.md`

### The finding

The `Current Status` block is ~3 weeks stale on the most active workstream. It states Pillars
B/C/D remain and that Pillar B's plan needs refreshing before work starts. Reality, per
`docs/features/window-adaptivity/window-adaptivity-plan.md` and the git history:

- **Pillar B** — built (`18b4135`), tested on device, **rejected and reverted** (`ea79a33`). The
  list-detail scaffold crushed the editorial library into a ~360 dp column beside an empty pane.
  Series detail stays a pushed route.
- **Pillar C** — shipped `6430fe5` (2026-07-25), keyboard paging for DeX / hardware keyboards.
- **Pillar D** — fully implemented, incl. the `1800.dp` max-content-width cap.
- **Device-verified 2026-08-01** on a real Tab S11 Ultra; that pass found and fixed a real
  grid focus-drop bug (`5879576`).
- **Still open:** Task 10 only (design doc + verification matrix + flipping the markers), and the
  known arrow-key-traversal gap in the page grid (focus lands on the wrapping `Column`, not a
  cell).

A cold session reading the current block would start work that is either already finished or
already abandoned. That is the concrete cost.

### Changes

Edit `CLAUDE.md` only — two places:

1. The **Phase** bullet: Phase 4 is *implementation-complete and device-verified 2026-08-01*, with
   **Task 10 the only open task**; Pillar B was built and rejected on device evidence, C and D are
   done. Remove the "Pillar B's plan is known-stale / needs a refresh before work starts" claim
   entirely — it is the most actively misleading sentence in the file.
2. The **Next** bullet: replace "Pillar B / Pillar C / Pillar D remainder" with Task 10, then the
   Phase 5 remainder. Carry the arrow-key gap forward as a named known gap.

Keep the existing voice and density. Do **not** restructure the status block, and do not touch the
Done / Test-layer entries — they are current.

---

## 3. Split two files over the 300-line cap

`CLAUDE.md` sets a 300-line cap. 17 files exceed it. This pass takes the **two largest that split
cleanly**, both named in the audit.

These are **pure extractions**: move declarations into new sibling files in the *same package*,
change visibility from `private` to `internal` only where a moved declaration is still referenced
by its original file. No behaviour change, no signature change, no logic edits, no renames of
anything that survives.

### 3a. `ui/library/LibraryScreenContent.kt` — 634 lines

| Move | To |
|---|---|
| `selectRecentlyAddedSeries`, `selectHeroSubjects` (pure, non-composable) | the existing library selectors file if one exists, else `LibrarySelectors.kt` |
| `LibrarySkeleton`, `ScanBanner`, `LibraryGrid` | `LibraryGrid.kt` |
| the three `@Preview` composables | `LibraryScreenContentPreviews.kt` (precedent: `ui/comic/ComicSheetContentPreview.kt`) |

Leaves `LibraryScreenContent` itself at ~220 lines.

### 3b. `ui/comic/ComicSheetContent.kt` — 554 lines

| Move | To |
|---|---|
| `mimeTypeForComicFormat`, `shareComic`, `showComicInFiles` (non-composable) | `ComicSheetActions.kt` |
| `ComicSheetHeader`, `ComicSheetTitleFlip` | `ComicSheetHeader.kt` |
| `ComicSheetSkeleton`, `ComicSheetErrorBody` | `ComicSheetStates.kt` |

Target ≤300 lines. If it lands slightly over, move `ComicSheetViewBody` alongside the existing
`ComicSheetViewSections.kt` rather than inventing a fourth file.

### Deferred: `AnchoredGlassSheet.kt` — 516 lines

**Not in this pass.** It is one ~330-line stateful composable, not a stack of extractable siblings.
Splitting it means moving `remember`/state across a file boundary in the app's most motion-sensitive
code — Haze only re-samples on placement passes, so the animated glass has to move *and resize* in
the layout phase, and that behaviour was hard-won. A mechanical split risks it for a line count.
Revisit deliberately, with the goldens as the gate, not as housekeeping.

The two pure helpers `revealFraction` / `fadeSegment` could be lifted, but 40 lines does not get
the file under the cap, so it buys nothing on its own.

---

## Verification

Standard gate for every item, in order:

```
.\gradlew.bat ktlintFormat
.\gradlew.bat ktlintCheck
.\gradlew.bat assembleDebug
.\gradlew.bat test
.\gradlew.bat verifyRoborazzi
```

`verifyRoborazzi` matters most for §3 — 67 goldens are the proof the extraction changed nothing
visible. Goldens are **recorded in CI only**; a golden recorded locally will fail on the runner, so
do not re-record. If a golden legitimately fails, stop and report rather than re-recording.

`JAVA_HOME` must point at Android Studio's bundled JBR 21 for `test` / `verifyRoborazzi`.

Do not pipe gradle through `tail`/`head` — it masks a failure as exit 0. Capture gradle's own exit
code and read the ktlint report file.

## Commits

Trunk-based, straight to master, one commit per item:

```
fix(scan): heal year and edition on rescan
docs: correct the Phase 4 status block
refactor(ui): split LibraryScreenContent and ComicSheetContent under the line cap
```

Scope `git add` to the files each item touches. The working tree carries unrelated modifications
from another session (`HeroGround.kt`, `.obsidian/workspace.json`,
`.claude/settings.local.json`) — never `git add -A`, never commit those.

## Not done here

Item 1 changes rescan behaviour, so the backfill only lands on a real library after a rescan on a
device. Verifying that 126 rows actually populate — and that no label gains a year suffix — is a
device check this pass cannot make.
