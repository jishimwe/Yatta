---
type: design
feature: polish-16-phosphor-icons
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/polish-16-phosphor-icons
---

# Phosphor Icons — Design

## Overview

Replaced all 20 stock Material Filled icons (across 20 files — the plan estimated 21, one fewer
turned out to have residual usage once `unified-controls` had already landed) with vendored
Phosphor glyphs behind a single `YattaIcons` facade, and removed the
`material-icons-extended`/`material-icons-core` dependency entirely. Like-for-like glyph swap only —
no size, placement, or behavior change.

## What was built

- `licenses/phosphor-icons-MIT.txt` — vendored MIT license, matching the existing vendored-font
  convention (`bricolage-grotesque-OFL.txt`, `hanken-grotesque-OFL.txt`).
- 20 VectorDrawables in `app/src/main/res/drawable/ph_*.xml`, generated mechanically from the
  pinned SVGs (`viewBox` → `viewportWidth/Height="256"`, `d` → `android:pathData` verbatim,
  `24dp` default size). `ph_arrow_left.xml` carries `android:autoMirrored="true"`;
  `ph_book_open_duotone.xml` is the one 2-path file (`fillAlpha="0.2"` on the first path).
- `ui/designsystem/YattaIcons.kt` — the facade, one `@Composable`-getter `ImageVector` property
  per icon, KDoc recording the pinned commit and the "how to add a 21st icon" recipe.
- All 20 call-site files migrated off `androidx.compose.material.icons.*` onto `YattaIcons.*`.
- `material-icons-extended` removed from `app/build.gradle.kts` and `gradle/libs.versions.toml`.
- `docs/dependencies.md` — dropped the Material Icons Extended row, added a "Vendored Assets"
  section covering both fonts and the new icons.

## Design decisions

- **Source folder correction.** The plan's own worked example (`assets/regular/arrow-left.svg`,
  single `<path fill="currentColor">`) is real, but `phosphor-icons/core`'s **`raw/` folder is not
  that** — `raw/` holds the hand-drawn, multi-shape, `stroke`-based source SVGs (lines, circles,
  polylines with `stroke-width="16"`), which is what a naive "pull from `raw/`" instruction would
  have fetched. The correct folder is **`assets/<weight>/<name>.svg`** — Phosphor's own
  Icomoon-processed, single-path, fill-based output. Confirmed by fetching both for `arrow-left`
  and diffing; only `assets/` matches the plan's stated technical premise (single path, no
  transforms, no `fill-rule`). `YattaIcons.kt`'s KDoc records this explicitly so a future 21st-icon
  addition doesn't repeat the mistake.
- **Pinned commit `2b75f3ad12b420c9504ef05df8d2564a28f8500e`** (`phosphor-icons/core@main`, fetched
  2026-07-17) — recorded in the license file, the facade KDoc, and here for a reproducible re-import.
- **Mechanical SVG→VectorDrawable conversion, not hand-transcription.** A small Python script
  regex-extracted each `<path d="..." opacity="...">` and wrote the XML, eliminating the risk of a
  transcription typo in a 60–400-character path string across 20 files.
- **One file count correction vs. the plan.** The plan's call-site table describes 22 usages
  across 21 files; the actual `grep` at implementation time found 20 files with Material icon
  imports (some counted symbols appear more than once per file, e.g. `CoverActionsSheet.kt` alone
  has 7). The delta is explained by `unified-controls` having already consolidated some call sites
  before this feature started — not a miscount in either doc.
- Renames from the plan carried through unchanged: `Autorenew` → `Convert` (names the CBZ-repack
  role, not the Material glyph), `RadioButtonUnchecked` → `MarkUnread` (it was never a radio
  button).
- **Post-ship swap: `Grid` moved from `regular/grid-four` to `regular/squares-four`.** Same role
  (`YattaIcons.Grid`, the page-grid toggle), same weight, same pinned commit — `grid-four`'s glyph
  reads as a literal 2×2 window/sash, `squares-four` as four discrete tiles, which is the closer
  match for "switch to grid view". The drawable was renamed `ph_grid_four.xml` →
  `ph_squares_four.xml` to keep the filename-mirrors-source-name convention intact.

## Verification

- `ktlintFormat` / `ktlintCheck` — clean, no manual fixes needed.
- `assembleDebug` — succeeded after the facade (task 3), after all 20 call-site files (task 4),
  and again after the dependency removal (task 5) — the last one is the completeness proof per the
  plan: `material-icons-core` has no other consumer, so a missed call site would have failed this
  build.
- `test` — all existing unit tests pass (no test asserts on icons; regression check only).
- **Grep proof:** `grep -r "androidx.compose.material.icons" app/src` returns nothing.
- `assembleRelease` — **not run.** It fails immediately on the release-signing gate
  (`RELEASE_KEYSTORE_PATH` etc. unset), which is the same secret-bearing gate noted as outstanding
  in [[ship-to-device-design]]. R8/resource-shrinking survival of the `ph_*` drawables is therefore
  unverified, though they're referenced the same way `ic_launcher_foreground.xml` already is
  (statically via `R.drawable`), which R8 always keeps.

## Known gaps

- **No on-device verification.** No emulator or adb-visible device was available in this session —
  the same gap noted in [[polish-12-multiple-library-roots-design]] and
  [[polish-13-metadata-edit-sheet-design]]. Two items from the plan are explicitly unverified:
  - **RTL back-button flip** — the one correctness-risk item in the plan (auto-mirroring). The code
    path was verified by reading AOSP's `XmlVectorParser`/`ImageVector.Builder`/`VectorPainter`
    (per the plan's own citation), and `ph_arrow_left.xml` carries `android:autoMirrored="true"`,
    but it was not seen flipping on a live RTL-forced device.
  - **Visual sweep** — library grid, series detail, cover long-press sheet, reader chrome, metadata
    edit sheet, empty-library Duotone `Book` @ 72dp. None of these were seen rendered.
- **`assembleRelease` unverified**, per Verification above — needs the release keystore secrets the
  user holds.
- **Duotone `Book` weight** — flagged in the plan (Open question 3) as the one choice wanting a
  human eye before calling it final. Still open; one-line revert to Regular in `YattaIcons.kt` if
  it doesn't land.
- **Icon size (Open question 2)** — deliberately out of scope here per the plan; Phosphor glyphs
  measure ~6–12% larger than Material at an unchanged `Modifier.size()`. Whether that's welcome
  (more legible on glass chrome) or needs trimming is a follow-up once it's actually seen.
