---
type: plan
feature: polish-20-overlay-title-legibility
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-20-overlay-title-legibility
---

# Overlay cover titles — legibility on light artwork (F2) — Plan

> Finding **F2** of the 2026-08-03 design review: *"overlay cover titles vanish on light art."*
> One-file defect, but the obvious fix (retune the gradient stops) is **provably insufficient** —
> see [The retune that doesn't work](#the-retune-that-doesnt-work). Scope is the overlay title
> strip only.

## Context

`CoverBottomStrip` renders a `CoverCard`'s title in one of two styles ([[polish-10-cover-layout-revisit-design]]):

- **Caption** — a solid `surfaceVariant` plate fused below the art. `titleColor = onSurfaceVariant`.
  Legible by construction. **Not affected by this plan.**
- **Overlay** — white text painted *on* the art, over a gradient scrim. This is the broken one.

`CoverBadges.kt:207-215`:

```kotlin
Brush.verticalGradient(
    0.35f to Color.Transparent,
    1f to Color.Black.copy(alpha = 0.55f),
)
```

…with `titleColor = Color.White` (`CoverBadges.kt:229`).

### Why it fails — the actual geometry

The gradient is a `background` on the strip's own `Column`, so it spans **exactly** the strip's
bounds and no further. Measured at default font scale, with `labelMedium = 12sp / 16sp lineHeight`
(`ui/theme/Type.kt:137-144`) and `minLines = 2`:

| | dp from strip top | fraction of strip |
|---|---|---|
| strip top | 0 | 0.00 |
| `Spacing.sm` top padding | 8 | 0.167 |
| **title line 1** | 8 → 24 | 0.167 → 0.500 |
| **title line 2** | 24 → 40 | 0.500 → 0.833 |
| `Spacing.sm` bottom padding | 40 → 48 | 0.833 → 1.000 |

Compose clamps below the first stop, so alpha is **flat zero from 0.00 to 0.35** — i.e. through
16.8 dp, which swallows the top padding *and more than half of line 1*. Resulting scrim alpha under
the glyphs:

| Point | Scrim alpha | Contrast, white text over **white** art |
|---|---|---|
| line 1 top | **0.00** | **1.0 : 1** ← invisible |
| line 1 bottom | 0.127 | 1.4 : 1 |
| line 2 bottom | 0.409 | 2.9 : 1 |
| strip's last pixel row | 0.55 | 4.75 : 1 |

The scrim only reaches a legible density on the single row of pixels *below* the text. Even the
existing golden fixture (brand orange `#FF6B35`) is only **2.83:1** against white — this is not an
edge case reserved for white covers, and manga covers with white gutters/backgrounds are common.

### The retune that doesn't work

The review suggested `0f → transparent, 0.55f → 0.35, 1f → 0.80`. Working the same table:

| Point | Scrim alpha | Contrast over white art |
|---|---|---|
| line 1 top | 0.106 | 1.3 : 1 |
| line 1 bottom | 0.318 | 2.2 : 1 |
| line 2 bottom | 0.55 | 4.75 : 1 |

**Still fails.** Any all-in-one gradient confined to the strip's bounds fails for the same reason:
it has to start transparent (or it bands hard against the art above), and the text starts 8 dp
below that start. The ramp and the text are fighting for the same 48 dp.

The threshold that matters:

> White text over `Color.Black.copy(alpha = a)` composited over pure white clears WCAG AA (4.5:1)
> **iff `a ≥ 0.535`**.
>
> Derivation: composite grey `c = 1 − a`; AA needs `L(c) + 0.05 ≤ 1.05/4.5`, so
> `L(c) ≤ 0.1833`; inverting sRGB gamma, `c ≤ 0.4653`, hence `a ≥ 0.5347`.

So **every pixel the title is drawn on needs alpha ≥ 0.535**, and the transparent→opaque ramp has
to live *above* the text, not through it.

## Scope

**In:**
- `CoverBottomStrip`'s overlay branch: scrim geometry + alpha, and the KDoc that describes it.
- New scrim tokens with a documented derivation.
- Tests: a pixel probe (runs in plain `test`), a pure token test, and two light-artwork goldens.
- A reusable light-cover stub for the golden/Robolectric harness.

**Out (deliberately — findings noted, not fixed here):**
- **Caption style.** Opaque plate, already legible. Zero pixels change.
- **`CoverSelectionBadge`'s `Excluded` ring** — `Color.White.copy(alpha = 0.7f)` border over a
  `Black@0.55` disc is ~**1.1:1** against white artwork, i.e. the *ring* is invisible on light art
  even though the disc it rings is not. Same class of bug, different component, match-mode-only.
  Log it as its own finding.
- **`CoverBadge` (6.98:1) and `CoverActionButton` (5.74:1)** — checked, both already clear AA.
- **High-contrast mode.** `rememberIsHighContrast()` exists (`Theme.kt:80`) and could push the
  scrim toward opaque. Deferred: it turns pure tokens into a composition-local read for a
  nice-to-have on top of an already-AA-clearing default.
- **The `design-language` §6 drift** — the doc says *"No 2-line title under grid covers"* and
  *"Rails may show a single-line caption beneath"*; the shipped code does the opposite on both
  counts. Pre-existing and unrelated to F2 — do **not** reconcile it. Task 8 adds exactly one new
  bullet to that section and changes nothing already there.

## Approach

Split the one gradient into **two pieces with different jobs**, so the ramp can never intrude on
the text:

```
┌─────────────────┐  ← art
│                 │
│   (ramp box)    │  fixed 32 dp,  Transparent → Black@0.62
├─────────────────┤  ← every pixel below here is ≥ 0.62
│  Title line 1   │  strip background: Black@0.62 → Black@0.88
│  Title line 2   │
└─────────────────┘  ← art bottom
```

- **Ramp height is fixed in `dp`, not a gradient fraction.** This is the load-bearing choice. The
  strip's own height is variable — 1 vs 2 title lines, the optional inline progress bar, and
  **font scale** (at `fontScale = 2.0` the text block doubles to 64 dp). A fraction-based ramp
  would slide down into the text as the strip grows; a dp ramp cannot.
- **The strip's own gradient runs 0.62 → 0.88.** Both endpoints clear AA, so the strip's height is
  irrelevant to the guarantee — any point inside it is legible. It still deepens downward so the
  card reads as grounded rather than as a flat slab, and so the seeded inline progress bar has
  something dark to sit on.
- **`0.62`, not the mathematical floor `0.535`** — 38% headroom over the AA threshold (6.21:1),
  which absorbs antialiased glyph edges. Bump to `0.66` if you want AAA (7.26:1); the tests assert
  AA, so raising it is a token edit with no test churn.

No layout change: the strip is `align(BottomCenter)` inside the art `Box`, which is sized by
`fillMaxWidth().aspectRatio(2f/3f)`. Its children cannot grow it, so the taller scrim covers more
art and shifts nothing. At the one production call site (`CoverCardMinWidth` = 160 dp → 240 dp of
art) the scrim goes from 48 dp to 80 dp, i.e. 20% → 33% of the art — normal poster-scrim territory.

### Alternatives rejected

- **Give Overlay the Caption plate.** Guaranteed legible and trivially uniform, but Overlay exists
  precisely because rails have no room *below* the art; an opaque plate on the art is strictly
  worse than a gradient that carries the same contrast. Also kills the cover-forward look
  design-language §6 is built on.
- **Text shadow / halo instead of a scrim.** Compose's soft `Shadow` produces no measurable WCAG
  contrast — it makes a screenshot look better while leaving the guarantee unstated and untestable.
  Rejected as a *replacement*; not needed as a complement once the scrim clears AA.

## Tasks

> Commits land straight on `master` (trunk-based, no feature branch). **`git add` only these
> paths** — the working tree carries unrelated in-flight edits (`HeroGround.kt`, `.obsidian/`,
> `.claude/settings.local.json`) from a parallel session. Never `git add -A` / `git commit -a`.
>
> ```
> app/src/main/java/com/jpishimwe/yatta/ui/designsystem/CoverScrim.kt          (new)
> app/src/main/java/com/jpishimwe/yatta/ui/designsystem/CoverBadges.kt
> app/src/test/java/com/jpishimwe/yatta/roborazzi/YattaComposePreviewTester.kt
> app/src/test/java/com/jpishimwe/yatta/roborazzi/YattaGoldenContent.kt
> app/src/test/java/com/jpishimwe/yatta/roborazzi/CoverCardGoldenTest.kt       (new)
> app/src/test/java/com/jpishimwe/yatta/ui/designsystem/CoverScrimTest.kt      (new)
> app/src/test/java/com/jpishimwe/yatta/ui/designsystem/CoverCardOverlayContrastTest.kt (new)
> docs/features/design-language/design-language-plan.md
> docs/features/polish-20-overlay-title-legibility/                            (plan + design)
> ```
>
> No other file should be touched. In particular `CoverCard.kt` stays as it is (see Task 2).

### Task 1 — scrim tokens (new file)

Create `app/src/main/java/com/jpishimwe/yatta/ui/designsystem/CoverScrim.kt`.

```kotlin
package com.jpishimwe.yatta.ui.designsystem

/**
 * Height of the transparent → [CoverScrimTopAlpha] ramp painted directly above an overlay cover
 * title. Fixed in **dp, not as a gradient fraction**: the title strip's own height varies with
 * line count, the optional inline progress bar, and font scale, so a fractional ramp would slide
 * down into the text exactly when the text needs the scrim most.
 */
internal val CoverScrimRampHeight = 32.dp

/**
 * Scrim alpha at the point an overlay title begins — the floor for every pixel a glyph can land on.
 *
 * White text over `Black.copy(alpha = a)` composited over **pure white** artwork (the worst case;
 * manga covers hit it routinely) clears WCAG AA iff `a >= 0.535`: AA needs relative luminance
 * `L <= 1.05/4.5 - 0.05 = 0.1833`, which inverts through sRGB gamma to a composite grey of
 * `0.4653`, i.e. `a = 1 - 0.4653`. 0.62 buys ~38% headroom over that floor (6.21:1) to absorb
 * antialiased glyph edges. Locked by `CoverScrimTest`.
 */
internal const val CoverScrimTopAlpha = 0.62f

/** Scrim alpha at the card's bottom edge. Deepens downward so the card reads as grounded and the
 * seeded inline progress bar has something dark to sit on; also clears AA on its own. */
internal const val CoverScrimBottomAlpha = 0.88f

/** The transparent → [CoverScrimTopAlpha] ramp. Fades the scrim in above the title so no glyph is
 * ever painted on a partly-transparent scrim — see [CoverScrimRampHeight]. */
@Composable
internal fun CoverScrimRamp(modifier: Modifier = Modifier) { /* Box + height + background(brush) */ }

/** Background for the title block itself: [CoverScrimTopAlpha] → [CoverScrimBottomAlpha]. Both
 * endpoints clear AA, so the strip's variable height cannot affect the guarantee. */
internal fun coverTitleScrimBrush(): Brush = /* Brush.verticalGradient(...) */
```

### Task 2 — rewire `CoverBottomStrip`

`CoverBadges.kt`. Wrap the existing `Column` in an outer `Column` that carries the incoming
`modifier`; the inner one keeps the padding/content and swaps its background:

```kotlin
Column(modifier.fillMaxWidth()) {
    if (isOverlay) CoverScrimRamp(Modifier.fillMaxWidth())
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isOverlay) coverTitleScrimBrush() else SolidColor(plateColor))
            .padding(/* unchanged */),
    ) { /* unchanged content */ }
}
```

Also in this task:

- Add `Modifier.testTag(CoverTitleTestTag)` to the title `Text`, with
  `internal const val CoverTitleTestTag = "cover_title"` beside it. Task 4's probe needs to locate
  the title's bounds without depending on measured geometry. Precedent: `CoverCard`'s existing
  `testTag("cover_card")` macrobenchmark anchor.
- Update `CoverBottomStrip`'s KDoc — it currently says overlay *"paints a text-only scrim behind
  itself"*, which stops being true.
- Leave `CoverCard.kt` alone. The ramp belongs inside `CoverBottomStrip` so *"overlay mode paints
  its own scrim"* stays a property of the component, not of one call site.

**Guard:** `CoverBadges.kt` is 279 lines and the house limit is 300 (`CLAUDE.md` → File
Organization). Putting Task 1 in its own file is what keeps this under. Don't inline it.

Commit: `fix(designsystem): scrim overlay cover titles so they survive light artwork`

### Task 3 — a light cover stub for the test harness

`app/src/test/java/com/jpishimwe/yatta/roborazzi/YattaComposePreviewTester.kt` currently hardcodes
a private brand-orange `ColorImage` for every `AsyncImage` under capture.

- Promote the color to `internal const val YattaPreviewCoverColor` and add
  `internal const val YattaPreviewLightCoverColor = 0xFFFAF8F5.toInt()` — near-white paper, what a
  scanned manga cover actually looks like.
- Replace the top-level `val YattaPreviewAsyncImageHandler` with a function
  `fun yattaPreviewAsyncImageHandler(color: Int): AsyncImagePreviewHandler` — a bare `val` can't
  carry a color. Keep its KDoc (it explains *why* the stub exists) and fix the two references to it
  in `YattaComposePreviewTester`'s KDoc.
- Parameterise **both** entry points, `coverColor` **first** so the trailing-lambda call syntax at
  all eight existing golden classes keeps compiling untouched:
  - `YattaDeterministicPreviewContent(coverColor: Int = YattaPreviewCoverColor, content: @Composable () -> Unit)`
    — build the handler as `remember(coverColor) { yattaPreviewAsyncImageHandler(coverColor) }`, not
    inline in the `CompositionLocalProvider` call, so it isn't reallocated per recomposition.
  - `ComposeContentTestRule.setYattaGoldenContent(coverColor: Int = YattaPreviewCoverColor, content: @Composable () -> Unit)`
    in `YattaGoldenContent.kt`, forwarding to the above.
- Do **not** change `YattaComposePreviewTester`'s capturer — the generated preview sweep keeps the
  orange stub, so none of the 41 preview goldens move.

### Task 4 — the pixel probe (the real guard)

`app/src/test/java/com/jpishimwe/yatta/ui/designsystem/CoverCardOverlayContrastTest.kt`.

This is the test that actually *proves* the fix rather than pinning it, and — unlike the goldens —
it runs in plain `./gradlew test`, so it gates every push through `ci.yml`.

Recipe (`@RunWith(RobolectricTestRunner::class)`, `@GraphicsMode(NATIVE)`, `@Config(sdk = [34])`,
mirroring `LibraryScreenGoldenTest`'s header):

1. `setYattaGoldenContent(coverColor = 0xFFFFFFFF.toInt())` — **pure white**, the worst case, not
   the paper-white the goldens use.
2. Render one `CoverCard(coverPath = "stub", title = "", titleStyle = CoverTitleStyle.Overlay,
   modifier = Modifier.width(CoverCardMinWidth))`.
   - `coverPath` must be **non-null** or `CoverCard` draws its `surfaceVariant` placeholder instead
     of consulting the stub handler.
   - `title = ""` is deliberate: `minLines` still reserves the line box, so the scrim geometry is
     identical, but there are no white glyphs to pollute the sample. Every pixel in the title's
     bounds is then scrim-over-white and can be asserted directly.
3. `val bounds = rule.onNodeWithTag(CoverTitleTestTag, useUnmergedTree = true).getBoundsInRoot()`
4. `val pixels = rule.onRoot().captureToImage().toPixelMap()`
5. Convert `bounds` (a `DpRect`) → px via `rule.density` (`ComposeTestRule` exposes it), clamp to
   the pixel map's dimensions, and assert over **every** pixel in that rect:
   `contrastRatio(Color.White, pixel) >= 4.5f`.
   - `contrastRatio` is `internal` in `ui/designsystem/CoverSeedColor.kt`; the test source set has
     friend access to `main`'s internals, so import it directly rather than re-deriving the math.
   - Report the *minimum* ratio found in the failure message, not just a boolean.
6. Sanity-assert the rect is non-empty (a silently-zero-area rect would make this vacuous).

### Task 5 — the pure token test

`app/src/test/java/com/jpishimwe/yatta/ui/designsystem/CoverScrimTest.kt`. Plain JUnit, no
Robolectric — the tokens are pure Kotlin and `Color.luminance()` / `Color.compositeOver()` are
pure Compose (no `android.graphics`, which this module stubs to defaults).

- `CoverScrimTopAlpha` composited over `Color.White` clears 4.5:1 against white text.
- `CoverScrimBottomAlpha` likewise, and `>= CoverScrimTopAlpha` (the ramp only ever deepens).
- A `WCAG_AA_NORMAL_TEXT = 4.5f` constant, not a bare literal.

Class KDoc should record *why* this is a token test rather than a geometry test: the tokens are the
guarantee, Task 4 is what proves the geometry actually delivers it.

Commit (tasks 3–5): `test(designsystem): lock the overlay-title scrim contrast on light artwork`

### Task 6 — the two goldens

`app/src/test/java/com/jpishimwe/yatta/roborazzi/CoverCardGoldenTest.kt`, using
`setYattaGoldenContent(coverColor = YattaPreviewLightCoverColor)`:

- `overlay_lightArtwork` — `titleStyle = Overlay`, a title long enough to wrap to 2 lines, a
  `badgeLabel`.
- `caption_lightArtwork` — same card, `titleStyle = Caption`. The control. It can't prove anything
  *about this change* (it's new, there's no before), but it pins Caption-on-light-art so a future
  scrim edit can't quietly reach into the branch this plan deliberately left alone. The actual
  cross-change control is that **no existing Caption golden moves** — see the churn table below.

Both at `YattaDeviceQualifiers.PHONE` only. The card is width-pinned at `CoverCardMinWidth` and
does not reflow, so a second qualifier would re-pin the same layout at a different density and
regression-test nothing. Say so in the class KDoc — every other golden class documents its
qualifier choice.

Note in the KDoc why the existing `CoverCardOverlayRailPreview` golden didn't catch F2: it passes
`coverPath = null`, so it renders the placeholder and never puts the scrim over artwork at all.

Commit: `test(roborazzi): add light-artwork cover-card goldens`

### Task 7 (optional, separate commit, revert-friendly)

`minLines = if (isOverlay) 1 else 2` in `CoverBottomStrip`.

In **Caption** mode `minLines = 2` earns its keep — it equalises card heights across a grid. In
**Overlay** mode the strip floats inside the art `Box` and contributes nothing to card height, so
reserving a second line only makes a short title carry ~16 dp more scrim than it needs. Since this
change makes the scrim denser, giving it back the art it doesn't need is the natural mitigation.

**Trade-off, decide with your eyes:** scrim heights become ragged across a rail (64 dp for 1-line
titles, 80 dp for 2-line) instead of uniform. Per-card scrims that hug their own title is the
normal poster-rail idiom, but it is a judgement call — hence its own commit, so it can be dropped
without touching tasks 1–6. Caption mode is untouched either way.

Commit: `refactor(designsystem): let an overlay scrim hug a one-line title`

### Task 8 — docs

1. Write `docs/features/polish-20-overlay-title-legibility/polish-20-overlay-title-legibility-design.md`
   (`type: design`, `status: implemented`, `feature: polish-20-overlay-title-legibility`, tags per
   `CLAUDE.md` → Obsidian Doc Format). Keep it short — this is a one-component fix, not a phase:
   what shipped, the final token values and their contrast ratios, why the ramp is dp and not a
   fraction, what the three test layers each guarantee, and what was deferred (high-contrast mode,
   the `CoverSelectionBadge` ring, Task 7 if it was dropped).
2. Flip this plan's frontmatter `status: planned` → `implemented` and its `status/planned` tag.
3. Add one **Do** bullet to `design-language-plan.md` §6 → CoverCard: an overlay title carries a
   scrim that clears ≥4.5:1 against *white* artwork, with the ramp above the text rather than
   through it. Do not touch anything else in that file — it has known, unrelated drift (see Scope).

Commit: `docs(designsystem): record the overlay-title scrim fix`

## Verification

Set `JAVA_HOME` first — the machine default is JDK 24 and Robolectric needs 21:

```bash
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
```

Then, **in order**, each run to completion and each exit code read directly (never pipe `gradlew`
through `tail`/`head` — it masks failure as exit 0; read `build/reports/` instead):

```bash
./gradlew.bat ktlintFormat
./gradlew.bat ktlintCheck
./gradlew.bat assembleDebug
./gradlew.bat test
```

- `test` must be green, **including** the new `CoverCardOverlayContrastTest` and `CoverScrimTest`.
- `./gradlew.bat test --tests '*CoverCardGoldenTest*'` — proves the new golden class compiles and
  its composition renders. With no record/compare/verify flag set, Roborazzi's `captureRoboImage`
  no-ops while `setContent` still runs, so this exercises the render path without producing PNGs.

### Goldens: do not record, do not verify — locally

Robolectric renders through per-OS native binaries. A golden recorded on this Windows machine
fails `verifyRoborazzi` on `ubuntu-latest`, and a *local* `verifyRoborazzi` failure is not
evidence of anything. So:

- **Never run `recordRoborazzi` or `verifyRoborazzi` locally.** Not even scoped with `--tests`.
- Before committing, confirm `git status app/src/test/screenshots` is **clean** — no new or
  modified PNGs in the commit.
- Recording is a separate, deliberate act by the orchestrating session after this lands:
  `gh workflow run record-goldens.yml --ref master`, which commits the PNGs back as
  `github-actions[bot]` (precedent: `a853ac0`).

**Expected golden churn for whoever curates that diff** — all overlay-only, all intended:

| Golden | Why |
|---|---|
| `CoverCardGoldenTest.overlay_lightArtwork` | new |
| `CoverCardGoldenTest.caption_lightArtwork` | new |
| `CoverCardKt.CoverCardOverlayRailPreview` | denser scrim over the placeholder |
| `LibraryScreenGoldenTest.loaded_{phone,tabletPortrait,tabletLandscape}` | the recently-added rail is the one production `CoverTitleStyle.Overlay` call site |

Anything **else** changing — any Caption-mode card, any series-detail or recently-added golden —
means the fix leaked out of the overlay branch. Stop and investigate rather than re-recording.

### Manual, on the tablet (for the orchestrating session, after CI records)

Library → Recently added rail, against a series whose cover is light (white/pastel manga art):
the title reads cleanly at a glance, the scrim's top edge is a smooth fade with no visible band,
and dark covers show no heavy black slab. Confirm at a large font scale too — the dp ramp is
exactly what that case is designed for.

## Open questions

- **Task 7 (`minLines` in overlay)** — recommended, but it is a look call. Ragged scrim heights
  across a rail vs. more art covered on short titles. Shipped as its own commit so it can go away
  cleanly.
- **AAA instead of AA.** `CoverScrimTopAlpha = 0.66f` yields 7.26:1 (AAA for normal text) and is
  visually indistinguishable from 0.62. The tests assert AA, so raising it is a one-token edit with
  no test churn. Left at 0.62 because design-language §2's stated guarantee is ≥4.5:1 and matching
  the documented bar beats quietly exceeding it.
- **`CoverSelectionBadge`'s `Excluded` ring (~1.1:1 on white art).** Same defect class, out of
  scope here. Worth its own finding rather than a drive-by.
