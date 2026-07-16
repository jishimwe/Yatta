---
type: plan
feature: polish-16-phosphor-icons
status: planned
tags:
  - type/plan
  - status/planned
  - feature/polish-16-phosphor-icons
---

# Phosphor Icons — Plan

## Context

Yatta's visual language is deliberate everywhere except its icons. The typography is a curated
dual-typeface pairing (Bricolage Grotesque + Hanken Grotesk, both vendored under `licenses/`), the
chrome is a bespoke glass system ([[project-floating-glass-chrome]]), the shapes are tokenised in
`YattaShapes`, and [[unified-controls]] is currently pulling buttons/sheets/dialogs into one set of
primitives. The icons, meanwhile, are **stock Material Filled** — pulled ad-hoc from
`material-icons-extended` at 22 call sites across 21 files, with no design-system indirection at all.

That's a fidelity gap. Material Filled icons are heavy, geometric, and instantly read as "default
Android". [Phosphor](https://phosphoricons.com) is a flexible, hand-drawn-feeling set at six weights
that sits much better next to the grotesk typefaces and the thin-hairline glass chrome.

The set in use is small and fully enumerable — **20 distinct icons**:

| Uses | Current symbol | | Uses | Current symbol |
|---|---|---|---|---|
| 8 | `Icons.Default.Book` | | 1 | `Icons.Default.Refresh` |
| 6 | `Icons.AutoMirrored.Filled.ArrowBack` | | 1 | `Icons.Filled.Autorenew` |
| 4 | `Icons.Default.Search` | | 1 | `Icons.Default.FolderOpen` |
| 3 | `Icons.Default/Filled.Close` | | 1 | `Icons.Filled.Edit` |
| 2 | `Icons.Default/Filled.Add` | | 1 | `Icons.Filled.MoreVert` |
| 2 | `Icons.Filled.Share` | | 1 | `Icons.Filled.Bookmark` |
| 2 | `Icons.Filled.Info` | | 1 | `Icons.Filled.RadioButtonUnchecked` |
| 2 | `Icons.Filled.Image` | | 1 | `Icons.Filled.PlayArrow` |
| 2 | `Icons.Filled.GridView` | | 1 | `Icons.Filled.CheckCircle` |
| 2 | `Icons.Filled.Delete` | | 1 | `Icons.Default.Check` |

Two facts from reading the call sites shape the whole approach:

1. **Every one of the 22 usages is an `imageVector = …` / `icon = …` argument evaluated inside a
   `@Composable` function** (including previews). No `ImageVector` is stored in a pure data model —
   `CoverAction` / `SheetAction` take the icon at the composable call site, not in the sealed type.
   So a `@Composable`-getter icon facade drops in with no restructuring of the pure layer.
2. **Nothing today routes through a design-system icon token.** Every call site names Material
   directly, so this migration is also the chance to add the missing indirection.

## Scope

**Included:**
- A `YattaIcons` facade in `ui/designsystem/` — the single place the app names an icon.
- 20 Phosphor icons vendored as VectorDrawables (`res/drawable/ph_*.xml`), plus the MIT licence file
  alongside the existing vendored-font licences.
- Migrating all 22 call sites across 21 files off `androidx.compose.material.icons.*`.
- **Removing the `material-icons-extended` dependency** — this migration is what makes that possible.
- Weight choices per icon (Regular default; Fill/Bold where the glyph carries state or is small).

**Excluded:**
- Any icon *behaviour*, placement, size, or tint change. This is a glyph swap behind a new facade —
  where an icon sits and what it does is untouched.
- Adding icons that aren't already used, or a full Phosphor catalogue.
- Duotone/Thin/Light weights — not needed by the 20.
- The app launcher icon (`ic_launcher_*`) — unrelated, stays as-is.

## Approach

### Vendor 20 VectorDrawables behind a `YattaIcons` facade (chosen)

Phosphor's upstream source ([`phosphor-icons/core`](https://github.com/phosphor-icons/core), MIT,
1,512 icons × 6 weights) is unusually friendly to vendoring — I verified every icon we need, in every
weight we need, is a **single `<path>` on a `0 0 256 256` viewBox with `fill="currentColor"`** and no
`<g>`/`<circle>`/transform nodes:

```
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256" fill="currentColor"><path d="M224,128a8,8,0,0,1-8,8H59.31l58.35,58.34a8,8,0,0,1-11.32,11.32l-72-72a8,8,0,0,1,0-11.32l72-72a8,8,0,0,1,11.32,11.32L59.31,120H216A8,8,0,0,1,224,128Z"/></svg>
```

That converts mechanically to a VectorDrawable — the SVG `d` string is copied verbatim into
`android:pathData` (VectorDrawable supports every command Phosphor emits, arcs included), the
viewBox becomes `viewportWidth/Height="256"`, and `android:width/height="24dp"` matches Material's
24dp default so no call site changes size.

`YattaIcons` then exposes them as `ImageVector`s:

```kotlin
object YattaIcons {
    val ArrowBack: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_arrow_left)
    val Play: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ph_play_fill)
    // …18 more
}
```

Call sites change by one import and one symbol: `Icons.Filled.Delete` → `YattaIcons.Delete`.

**Why this over adding the library** (`com.adamglin:phosphor-icon:1.0.0`, the only real Phosphor
Compose artifact on Maven Central — I checked):

- **It's a 26.6 MB AAR** for 20 icons. It carries ~9,000 generated `ImageVector`s; R8 strips the
  unused ones in release, but every debug build pays the dex/compile cost.
- **It's stale and thinly published.** Last release 1.0.0, Nov 2024 — built against Kotlin 2.0.21 /
  Compose Multiplatform 1.7.1, ~20 months behind this project's Kotlin 2.2.10 / Compose BOM
  2026.01.01 / AGP 9. Its Gradle module metadata declares **only `kotlin-stdlib`** — no Compose
  dependency at all, so it links against whatever Compose the consumer happens to provide. It
  resolves for us, but it's an unowned smell on a load-bearing UI dependency.
- **It can't auto-mirror.** Its `ArrowLeft` is a plain `ImageVector` with no `autoMirror` flag,
  which would silently regress RTL — the one thing this app must not get wrong (see below).
- **It gives no curation.** Call sites would name `PhosphorIcons.Regular.MagnifyingGlass` directly,
  re-creating today's problem: no design-system seam, and a weight change means touching every file.

Vendoring is also **exactly the precedent this repo already set for fonts** — Bricolage Grotesque and
Hanken Grotesk are vendored with their licences in `licenses/`. Phosphor is MIT; `licenses/phosphor-icons-MIT.txt`
follows the same pattern. And it lets us delete a dependency rather than add one.

**The facade earns its keep beyond the swap**: it's where `autoMirror` lives, where the weight
decision per icon is recorded, and the reason a future "make all the chrome icons Bold" is a
20-line diff instead of a 21-file one.

### RTL / auto-mirroring — the one real correctness risk

`Icons.AutoMirrored.Filled.ArrowBack` (6 uses — every back button in the app) mirrors itself under
RTL layout. A naive Phosphor `arrow-left` **does not**, so a straight swap would point every back
button the wrong way for RTL locales. VectorDrawable handles this natively:

```xml
<vector android:autoMirrored="true" … >
```

which Compose's `ImageVector.vectorResource` reads into `ImageVector.autoMirror`. `ph_arrow_left.xml`
is the one drawable that sets it. This is a correctness item, not a polish item — it gets an explicit
verification step.

### Weight strategy

Regular is the default; a glyph goes heavier only when it's carrying state or is rendered small:

| Weight | Where | Why |
|---|---|---|
| **Regular** | 17 of 20 — all chrome/sheet/nav icons | Phosphor's natural voice; matches the grotesk type and hairline glass |
| **Fill** | `Play` (primary Read CTA), `MarkRead` (`check-circle`) | Solid reads as "primary" / "state is on" — the Phosphor-native way to show emphasis |
| **Bold** | `Check` (inside `CoverCheckBadge`) | Sits at badge size on a small chip; Regular's 1.5px stroke goes mushy there |

### Glyph mapping

| Current symbol | Phosphor asset | Weight | `YattaIcons` token |
|---|---|---|---|
| `AutoMirrored.Filled.ArrowBack` | `regular/arrow-left` | Regular | `ArrowBack` *(autoMirrored)* |
| `Default.Book` | `regular/book-open` | Regular | `Book` |
| `Default.Search` | `regular/magnifying-glass` | Regular | `Search` |
| `Default/Filled.Close` | `regular/x` | Regular | `Close` |
| `Default/Filled.Add` | `regular/plus` | Regular | `Add` |
| `Filled.Share` | `regular/share-network` | Regular | `Share` |
| `Filled.Info` | `regular/info` | Regular | `Info` |
| `Filled.Image` | `regular/image` | Regular | `Image` |
| `Filled.GridView` | `regular/grid-four` | Regular | `Grid` |
| `Filled.Delete` | `regular/trash` | Regular | `Delete` |
| `Default.Refresh` | `regular/arrow-clockwise` | Regular | `Refresh` |
| `Filled.Autorenew` | `regular/arrows-clockwise` | Regular | `Convert` |
| `Default.FolderOpen` | `regular/folder-open` | Regular | `FolderOpen` |
| `Filled.Edit` | `regular/pencil-simple` | Regular | `Edit` |
| `Filled.MoreVert` | `regular/dots-three-vertical` | Regular | `MoreVert` |
| `Filled.Bookmark` | `regular/bookmark-simple` | Regular | `Bookmark` |
| `Filled.RadioButtonUnchecked` | `regular/circle` | Regular | `MarkUnread` |
| `Filled.PlayArrow` | `fill/play-fill` | **Fill** | `Play` |
| `Filled.CheckCircle` | `fill/check-circle-fill` | **Fill** | `MarkRead` |
| `Default.Check` | `bold/check-bold` | **Bold** | `Check` |

Two renames encode intent the Material names lost: `Autorenew` → `Convert` (it's the CBZ repack
action) and `RadioButtonUnchecked` → `MarkUnread` (it was never a radio button).

## Tasks

1. **Vendor the licence.** Add `licenses/phosphor-icons-MIT.txt` from `phosphor-icons/core`,
   matching the existing vendored-font licence convention. Do this first — it's the thing that
   makes the rest legitimate.
2. **Generate the 20 VectorDrawables** into `app/src/main/res/drawable/ph_*.xml` from the pinned
   upstream SVGs. Conversion is mechanical (viewBox → viewport, `d` → `android:pathData`,
   `android:fillColor="#FF000000"` since `Icon(tint =)` colour-filters over it). `ph_arrow_left.xml`
   additionally gets `android:autoMirrored="true"`. Carry `fill-rule="evenodd"` →
   `android:fillType="evenOdd"` if any source SVG declares it (none of the 20 appear to; verify
   during conversion rather than assuming).
3. **Add `ui/designsystem/YattaIcons.kt`** — the facade, one `@Composable`-getter property per icon,
   KDoc recording the source, the weight strategy, and the recipe for adding a 21st icon. Build.
4. **Migrate the 21 call-site files** off `androidx.compose.material.icons.*` onto `YattaIcons`,
   in dependency order so each step compiles: `designsystem/` (`SheetAction` consumers, `CoverCard`,
   `CoverBadges`, `FloatingGlass`, `EmptyState`, `HeroCarousel`, `YattaBottomSheet`) → `library/` →
   `reader/` → `metadata/`. Imports and symbols only — no size/tint/placement changes. Build.
5. **Drop the dependency.** Remove `implementation(libs.androidx.compose.material.icons.extended)`
   from `app/build.gradle.kts` and the `androidx-compose-material-icons-extended` entry from
   `gradle/libs.versions.toml`. `assembleDebug` now proves no Material icon import survives — if one
   does, it won't compile. (`material-icons-core` may still arrive transitively via material3; that's
   fine and not ours to prune. We just stop importing from it.)
6. **Update `docs/dependencies.md`** — drop the Material Icons Extended row, add a short
   "Vendored assets" note covering the fonts and now the icons.

## Dependencies

**None added.** Net **removal** of `androidx.compose.material:material-icons-extended`.

Vendored (not a Gradle dependency): [`phosphor-icons/core`](https://github.com/phosphor-icons/core)
@ MIT, 20 SVGs pinned from `main` at time of import — record the commit SHA in the design doc so a
future re-import is reproducible.

## Open questions

1. **Sequencing vs. [[unified-controls]].** That work is in-flight and uncommitted, and it touches
   ~10 of the same files (`SheetAction.kt`, `YattaBottomSheet.kt`, `CoverActionsSheet.kt`,
   `PageActionsSheet.kt`, `HeroCarousel.kt`, `SeriesDetailScreenContent.kt`, …). Doing both at once
   means avoidable conflicts. **Recommendation: land/commit unified-controls first, then this.**
2. **`Book` at 72dp in `EmptyState`.** Phosphor Regular is a 1.5px-ish stroke on a 256 viewport; at
   72dp the empty-state glyph will read markedly lighter than today's solid Material `Book`. That may
   be exactly the wanted elegance, or may look weedy on the empty library screen. Worth eyeballing
   and possibly promoting that one call site to Duotone/Fill.
3. **Optical size.** Phosphor glyphs fill more of their viewport than Material's (which insets ~2dp),
   so at identical `Modifier.size()` Phosphor reads slightly larger. Most call sites use the 24dp
   default and will be fine; the 20dp glass icons in `FloatingGlass.kt` are the ones to check.

## Verification

- `.\gradlew.bat ktlintFormat` then `ktlintCheck` clean. (Note the 100-char `max_line_length`: path
  data lives in XML, not Kotlin string literals, so it can't trip the limit — one of the reasons for
  the VectorDrawable route over `PathParser` + `const` strings.)
- `.\gradlew.bat assembleDebug` succeeds after each of tasks 3, 4, 5.
- `.\gradlew.bat test` passes — no test asserts on icons, so this is a regression check only.
- `.\gradlew.bat assembleRelease` succeeds and the `ph_*` drawables survive resource shrinking
  (they're statically referenced via `R.drawable`, so they should; Phase 6 has shrinking on, so
  confirm rather than assume).
- **Grep proof:** `grep -r "androidx.compose.material.icons" app/src` returns nothing.
- **Manual — RTL back button (the correctness one):** force RTL via
  `adb shell settings put global debug.force_rtl 1` (or Developer Options → Force RTL) and confirm
  every back button flips. Regressing this is the one way this change can actually break something.
- **Manual — visual sweep:** library grid (badges, Read CTA), series detail, cover long-press sheet,
  reader chrome (`FloatingGlass` 20dp icons, `PageTracker` grid button), metadata edit sheet. Compose
  previews (`EmptyStatePreview` etc.) cover some of this without a device.
- ⚠️ **No emulator was available in the recent sessions** that shipped
  [[polish-12-multiple-library-roots-design]] and [[polish-13-metadata-edit-sheet-design]], both of
  which still carry outstanding on-device verification. If that's still true, the RTL and visual
  checks above must be logged as outstanding rather than quietly skipped.
