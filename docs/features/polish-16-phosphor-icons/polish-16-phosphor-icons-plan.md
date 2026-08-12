---
type: plan
feature: polish-16-phosphor-icons
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-16-phosphor-icons
---

> **Status:** implemented 2026-07-17 — see [[polish-16-phosphor-icons-design]] for what actually
> shipped (notably: the plan's own SVG example came from `phosphor-icons/core`'s `assets/` folder,
> not `raw/` — worth knowing before a future re-import).

# Phosphor Icons — Plan

## Context

Yatta's visual language is deliberate everywhere except its icons. The typography is a curated
dual-typeface pairing (Bricolage Grotesque + Hanken Grotesk, both vendored with their licences under
`licenses/`), the chrome is a bespoke glass system ([[floating-glass-chrome-plan]]), the shapes
are tokenised in `YattaShapes`, and [[unified-controls-plan]] is currently pulling buttons/sheets/dialogs
into one set of primitives. The icons, meanwhile, are **stock Material Filled** — pulled ad-hoc from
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

Three facts from reading the call sites and the dependency graph shape the whole approach:

1. **Every one of the 22 usages is an `imageVector = …` / `icon = …` argument evaluated inside a
   `@Composable` function** (including previews). No `ImageVector` is stored in a pure data model —
   `CoverAction` / `SheetAction` take the icon at the composable call site, not in the sealed type.
   So a `@Composable`-getter icon facade drops in with no restructuring of the pure layer.
2. **Nothing today routes through a design-system icon token.** Every call site names Material
   directly, so this migration is also the chance to add the missing indirection.
3. **`material-icons-extended` is the *only* path by which Material icons reach the classpath.**
   `material3:1.4.0` (per Compose BOM 2026.01.01) depends on foundation / ui / ui-text / ui-util —
   **not** on icons; `material-icons-extended:1.7.8` is what drags in `material-icons-core:1.7.8`.
   Removing the one dependency removes both, which is what makes the migration compiler-provable.

## Scope

**Included:**
- A `YattaIcons` facade in `ui/designsystem/` — the single place the app names an icon.
- 20 Phosphor icons vendored as VectorDrawables (`res/drawable/ph_*.xml`), plus the MIT licence file
  alongside the existing vendored-font licences.
- Migrating all 22 call sites across 21 files off `androidx.compose.material.icons.*`.
- **Removing the `material-icons-extended` dependency** — this migration is what makes that possible.
- Weight choices per icon (Regular default; Fill / Bold / Duotone where the role justifies it).

**Excluded:**
- Any icon *placement* or *behaviour* change. Where an icon sits and what it does is untouched.
- Icon **size** changes — deliberately deferred, see Open question 2. This lands as a like-for-like
  swap so any visual regression is attributable to the glyphs, not to a size tweak bundled in.
- Adding icons that aren't already used, or a full Phosphor catalogue.
- The app launcher icon (`ic_launcher_*`) — unrelated, stays as-is.

## Approach

### Vendor 20 VectorDrawables behind a `YattaIcons` facade (chosen)

Phosphor's upstream source ([`phosphor-icons/core`](https://github.com/phosphor-icons/core), MIT,
1,512 icons × 6 weights) is unusually friendly to vendoring. I verified against the repo tree that
all 20 icons exist in the exact weights needed, and that **every one is a single `<path>` on a
`0 0 256 256` viewBox with `fill="currentColor"`** — no `<g>`, no transforms, and (checked
explicitly) **no `fill-rule`/`clip-rule` on any of the 20**, so no `evenOdd` handling is needed:

```
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256" fill="currentColor"><path d="M224,128a8,8,0,0,1-8,8H59.31l58.35,58.34a8,8,0,0,1-11.32,11.32l-72-72a8,8,0,0,1,0-11.32l72-72a8,8,0,0,1,11.32,11.32L59.31,120H216A8,8,0,0,1,224,128Z"/></svg>
```

That converts mechanically to a VectorDrawable — the SVG `d` copies verbatim into
`android:pathData` (VectorDrawable supports every command Phosphor emits, arcs included), the
viewBox becomes `viewportWidth/Height="256"`, and `android:width/height="24dp"` matches Material's
24dp default. The only non-trivial case is Duotone (`Book`), which is 2 paths where the first
carries `opacity="0.2"` → `android:fillAlpha="0.2"`.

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

- **It's a 26.6 MB AAR** for 20 icons, carrying ~9,000 generated `ImageVector`s.
- **It's stale and thinly published.** Last release 1.0.0, Nov 2024 — built against Kotlin 2.0.21 /
  Compose Multiplatform 1.7.1, ~20 months behind this project's Kotlin 2.2.10 / Compose BOM
  2026.01.01 / AGP 9. Its Gradle module metadata declares **only `kotlin-stdlib`** — no Compose
  dependency at all, so it links against whatever Compose the consumer happens to provide. It
  resolves for us, but it's an unowned smell on a load-bearing UI dependency.
- **It can't auto-mirror.** Its `ArrowLeft` is a plain `ImageVector` with no `autoMirror` flag,
  which would silently regress RTL — see below.
- **It gives no curation.** Call sites would name `PhosphorIcons.Regular.MagnifyingGlass` directly,
  re-creating today's problem: no design-system seam, and a weight change means touching every file.

Vendoring is **exactly the precedent this repo already set for fonts**, licences and all. And it
lets us delete a dependency rather than add one.

**The facade earns its keep beyond the swap**: it's where `autoMirror` lives, where the weight
decision per icon is recorded, and the reason a future "make all the chrome icons Bold" is a
20-line diff instead of a 21-file one.

### What removing `material-icons-extended` actually buys

| | AAR size |
|---|---|
| `material-icons-extended-android:1.7.8` | **35.7 MB** |
| `material-icons-core-android:1.7.8` (transitive, no other consumer) | **0.8 MB** |
| → replaced by 20 vector XMLs | **~20 KB** |

**Honest caveat, because it would be easy to oversell this:** that is a *build-time and
dependency-hygiene* win, not a 36 MB APK win. R8 already strips the unused Material icons from
release builds today, so shipped APK size barely moves. What improves is what every debug build has
to chew through, and the fact that a 36 MB transitive dependency stops existing to serve 20 glyphs.

### RTL / auto-mirroring — the one real correctness risk

`Icons.AutoMirrored.Filled.ArrowBack` (6 uses — every back button in the app) mirrors itself under
RTL. A naive Phosphor `arrow-left` **does not**, so a straight swap would point every back button
the wrong way for RTL locales. VectorDrawable handles this natively via `android:autoMirrored="true"`.

I verified this end-to-end in AOSP rather than trusting the docs, because the whole RTL story hangs
on it: `XmlVectorParser.android.kt:150` reads the `autoMirrored` attribute → passes it to
`ImageVector.Builder(autoMirror = …)` (`:248`) → `VectorPainter` mirrors on draw under RTL. So
`ph_arrow_left.xml` is the one drawable that sets it. This is a correctness item, not a polish item,
and it gets an explicit verification step.

### Weight strategy

Regular is the default voice; a glyph goes elsewhere only when its **role** justifies it:

| Weight | Count | Where | Why |
|---|---|---|---|
| **Regular** | 16 | All chrome / sheet / nav icons | Phosphor's natural voice; matches the grotesk type and hairline glass |
| **Fill** | 2 | `Play` (primary Read CTA), `MarkRead` (`check-circle`) | Solid reads as "primary" / "state is on" — the Phosphor-native way to show emphasis |
| **Bold** | 1 | `Check` | Renders at **14dp inside a 20dp badge** (`CoverBadges.kt:73`). At that size Regular's stroke goes mushy; Bold holds up |
| **Duotone** | 1 | `Book` | See below |

**`Book` is the interesting one.** Its 8 uses are actually *two* roles Material had conflated:

- **missing-cover placeholder** — `CoverCard.kt:148` @ 40dp, `HeroCarousel.kt:425` @ 40dp,
  `SeriesDetailScreenContent.kt:338` @ 72dp, `MetadataSearchResultCard.kt:67`
- **empty state** — `LibraryScreenContent.kt:137` & `:359`, `RecentlyAddedScreen.kt:83`, plus the
  `EmptyState` preview, all @ 72dp

Both roles are **large and decorative** rather than small and functional — which is precisely what
Phosphor's Duotone weight is designed for. So `Book` → `book-open` **Duotone**. The two roles keep a
single token for now (both mean "a comic"); the split is recorded here so a future designer can
diverge them without re-deriving it.

Duotone survives `Icon(tint = …)`: `ColorFilter.tint` is `BlendMode.SrcIn`, which replaces RGB but
**preserves alpha**, so the `fillAlpha="0.2"` path stays at 20% of the tint rather than flattening
to solid. That said, this is the one weight choice I'd want eyes on before calling it final — it's a
one-line revert to Regular in the facade if it doesn't land.

### Glyph mapping

| Current symbol | Phosphor asset | Weight | `YattaIcons` token |
|---|---|---|---|
| `AutoMirrored.Filled.ArrowBack` | `regular/arrow-left` | Regular | `ArrowBack` *(autoMirrored)* |
| `Default.Search` | `regular/magnifying-glass` | Regular | `Search` |
| `Default/Filled.Close` | `regular/x` | Regular | `Close` |
| `Default/Filled.Add` | `regular/plus` | Regular | `Add` |
| `Filled.Share` | `regular/share-network` | Regular | `Share` |
| `Filled.Info` | `regular/info` | Regular | `Info` |
| `Filled.Image` | `regular/image` | Regular | `Image` |
| `Filled.GridView` | `regular/squares-four` *(changed from `grid-four` post-ship)* | Regular | `Grid` |
| `Filled.Delete` | `regular/trash` | Regular | `Delete` |
| `Default.Refresh` | `regular/arrow-clockwise` | Regular | `Refresh` |
| `Filled.Autorenew` | `regular/arrows-clockwise` | Regular | `Convert` |
| `Default.FolderOpen` | `regular/folder-open` | Regular | `FolderOpen` |
| `Filled.Edit` | `regular/pencil-simple` | Regular | `Edit` |
| `Filled.MoreVert` | `regular/dots-three-vertical` | Regular | `MoreVert` |
| `Filled.Bookmark` | `regular/bookmark-simple` | Regular | `Bookmark` |
| `Filled.RadioButtonUnchecked` | `regular/circle` | Regular | `MarkUnread` |
| `Default.Book` | `duotone/book-open-duotone` | **Duotone** | `Book` |
| `Filled.PlayArrow` | `fill/play-fill` | **Fill** | `Play` |
| `Filled.CheckCircle` | `fill/check-circle-fill` | **Fill** | `MarkRead` |
| `Default.Check` | `bold/check-bold` | **Bold** | `Check` |

Two renames encode intent the Material names lost: `Autorenew` → `Convert` (it's the CBZ repack
action) and `RadioButtonUnchecked` → `MarkUnread` (it was never a radio button).

## Tasks

1. **Vendor the licence.** Add `licenses/phosphor-icons-MIT.txt` from `phosphor-icons/core`,
   matching the existing vendored-font licence convention. Do this first — it's what makes the rest
   legitimate.
2. **Generate the 20 VectorDrawables** into `app/src/main/res/drawable/ph_*.xml` from the pinned
   upstream SVGs: viewBox → `viewportWidth/Height="256"`, `d` → `android:pathData`,
   `android:width/height="24dp"`, `android:fillColor="#FF000000"` (`Icon(tint =)` colour-filters over
   it). `ph_arrow_left.xml` additionally gets `android:autoMirrored="true"`; `ph_book_open_duotone.xml`
   is the one 2-path file, first path `android:fillAlpha="0.2"`.
3. **Add `ui/designsystem/YattaIcons.kt`** — the facade, one `@Composable`-getter property per icon,
   KDoc recording the upstream commit, the weight strategy, and the recipe for adding a 21st icon.
   Build.
4. **Migrate the 21 call-site files** off `androidx.compose.material.icons.*` onto `YattaIcons`,
   in dependency order so each step compiles: `designsystem/` (`SheetAction` consumers, `CoverCard`,
   `CoverBadges`, `FloatingGlass`, `EmptyState`, `HeroCarousel`, `YattaBottomSheet`) → `library/` →
   `reader/` → `metadata/`. Imports and symbols only — no size/tint/placement changes. Build.
5. **Drop the dependency.** Remove `implementation(libs.androidx.compose.material.icons.extended)`
   from `app/build.gradle.kts` and the `androidx-compose-material-icons-extended` entry from
   `gradle/libs.versions.toml`. Because nothing else pulls in `material-icons-core` (verified — see
   Context 3), this takes **all** Material icons off the classpath, so `assembleDebug` failing is
   proof a call site was missed and `assembleDebug` passing is proof none was. Build.
6. **Update `docs/dependencies.md`** — drop the Material Icons Extended row, add a short
   "Vendored assets" note covering the fonts and now the icons.

## Dependencies

**None added.** Net **removal** of `androidx.compose.material:material-icons-extended` (and with it,
transitively, `material-icons-core`).

Vendored (not a Gradle dependency): [`phosphor-icons/core`](https://github.com/phosphor-icons/core)
@ MIT, 20 SVGs pinned from `main` at time of import — record the commit SHA in the design doc so a
future re-import is reproducible.

## Open questions

1. **Sequencing vs. [[unified-controls-plan]].** That work is in-flight and uncommitted, and it touches
   ~10 of the same files (`SheetAction.kt`, `YattaBottomSheet.kt`, `CoverActionsSheet.kt`,
   `PageActionsSheet.kt`, `HeroCarousel.kt`, `SeriesDetailScreenContent.kt`, …). Doing both at once
   means avoidable conflicts. **Recommendation: land/commit unified-controls first, then this.**
2. **Phosphor glyphs run larger than Material at the same box — measured, not guessed.** Comparing
   rendered path bounds as a share of the viewport:

   | | Material | Phosphor | delta |
   |---|---|---|---|
   | back arrow | 66.7% wide | 75.0% | **+8.3pp** |
   | search / magnifying-glass | 72.9% | 81.3% | **+8.4pp** |
   | close / x | 58.3% | 62.5% | **+4.2pp** |
   | check | 73.3% | 81.3% | **+8.0pp** |

   So at an unchanged `Modifier.size()`, Phosphor will read **~6–12% larger**. On the 20dp glass
   chrome icons (`FloatingGlass.kt`) the back arrow goes from ~13.3dp of ink to ~15dp. That may well
   be *welcome* — heavier presence on glass over bright comic pages is the exact legibility problem
   [[polish-15-reader-bottom-chrome-design]] fought. This plan deliberately **changes no sizes**, so the swap
   is judged on its own; trimming sizes is a follow-up once it's on screen.
3. **Duotone `Book`** — the one weight choice wanting a human eye (see Weight strategy). One-line
   revert if it doesn't land.

## Verification

- `.\gradlew.bat ktlintFormat` then `ktlintCheck` clean. Two rules checked ahead of time rather than
  discovered the hard way: the 100-char `max_line_length` can't be tripped because path data lives in
  XML, not Kotlin string literals (a reason for the VectorDrawable route over `PathParser` + `const`
  strings); and `property-naming` does **not** fire on PascalCase `val ArrowBack` — ktlint's
  `PropertyNamingRule` explicitly exempts properties that have a custom getter or live in an
  `object`, and `YattaIcons`' are both. No `.editorconfig` change needed.
- `.\gradlew.bat assembleDebug` succeeds after each of tasks 3, 4, 5 — with task 5 doubling as the
  completeness proof (see Task 5).
- `.\gradlew.bat test` passes — no test asserts on icons, so this is a regression check only.
- `.\gradlew.bat assembleRelease` succeeds and the `ph_*` drawables survive resource shrinking
  (they're statically referenced via `R.drawable`, so they should; Phase 6 has shrinking on, so
  confirm rather than assume).
- **Grep proof:** `grep -r "androidx.compose.material.icons" app/src` returns nothing.
- **Manual — RTL back button (the correctness one):** force RTL via
  `adb shell settings put global debug.force_rtl 1` (or Developer Options → Force RTL) and confirm
  every back button flips. Regressing this is the one way this change can actually break something.
- **Manual — visual sweep:** library grid (badges, Read CTA), series detail, cover long-press sheet,
  reader chrome (`FloatingGlass` 20dp icons, `PageTracker` grid button), metadata edit sheet, and an
  empty library (Duotone `Book` @ 72dp). Compose previews (`EmptyStatePreview` etc.) cover some of
  this without a device.
- ⚠️ **No emulator was available in the recent sessions** that shipped
  [[polish-12-multiple-library-roots-design]] and [[polish-13-metadata-edit-sheet-design]], both of
  which still carry outstanding on-device verification. If that's still true, the RTL and visual
  checks above must be logged as outstanding rather than quietly skipped — and given Open questions 2
  and 3 both resolve on sight, this feature is *unusually* poorly suited to shipping unseen.
