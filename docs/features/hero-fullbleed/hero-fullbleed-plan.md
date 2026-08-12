---
type: plan
feature: hero-fullbleed
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/hero-fullbleed
---

# Hero Carousel — Full-Height Cover + Bottom-Edge CTA Strip

## Context

The current `HeroCarousel` renders the cover as a padded thumbnail. The user wants:

1. The cover to fill the **entire** hero height (edge-to-edge, top-to-bottom, behind the status bar).
2. The **page dots** overlaid at the bottom of the cover image (not in the bottom strip).
3. A **Resume + progress bar + page count** strip that straddles the hero's bottom edge — the
   button's vertical centre exactly on that edge (half inside the backdrop, half in the grid below).

`HeroBackdrop` is unchanged.

---

## Corrected layout

```
┌──────────────────────────────────────────────────────┐  ← top of screen
│ ╔══════╗                                             │
│ ║      ║  CONTINUE READING                           │
│ ║cover ║  Monster v01                                │
│ ║ full ║  Page 8 of 437                              │  heroHeight
│ ║height║                                             │
│ ╚═● ○○═╝                                             │  ← dots on cover, bottom-centre
└───────────  [Resume]════████░░░░  p.8/437 ───────────┘  ← bottom edge (CTA strip straddles it)
              ↕ button centre on hero bottom edge
──────────────────────────────────────────────────────────   ← first grid item
```

---

## Files to change

### 1. `app/src/main/java/com/jpishimwe/yatta/ui/designsystem/HeroCarousel.kt`

**a) Add constants (file-level):**

```kotlin
val HeroCoverBottomOverflow: Dp = 20.dp  // half of M3 Button height (40 dp)
private val HeroCoverAspect = 2f / 3f     // portrait comic cover
```

New imports required: `androidx.compose.ui.unit.Dp` (only `...unit.dp` is imported today) and
`androidx.compose.foundation.layout.offset` (for `offset(y = ...)`).

**b) Restructure `HeroCarousel`:**

- Compute `val coverWidth = heroHeight * HeroCoverAspect` (used for dot Box width).
- Outer Box: **no `clipToBounds()`** — allows the bottom strip to draw below.
- Inner Box (`Modifier.fillMaxSize().clipToBounds()`): holds backdrop Crossfade + HorizontalPager.
- Dot overlay inside the **inner** Box (so it's still clipped at `heroHeight`):

  ```kotlin
  if (pages.size > 1) {
      Box(
          modifier = Modifier
              .align(Alignment.BottomStart)
              .width(coverWidth)
              .padding(bottom = Spacing.md),
          contentAlignment = Alignment.BottomCenter,
      ) {
          HeroDots(pageCount = pages.size, current = pagerState.currentPage)
      }
  }
  ```

  This naturally centres the dots within the cover's column on expanded/medium layouts.
  On compact (no cover thumb visible), dots still render at the bottom-left — acceptable fallback
  since there is no cover to overlap.
- New `HeroBottomStrip` composable in the **outer** Box at `Alignment.BottomStart` +
  `offset(y = HeroCoverBottomOverflow)` — **no dots here**.
- Remove the old standalone `HeroDots` call from the outer Box.

**c) `HeroForegroundRow` (tablet/medium layout):**

- Remove `statusBarsPadding()` **and all `padding(...)`** from the Row — including
  `padding(horizontal = Spacing.xl)`, not just the vertical/status-bar padding. The cover must now
  touch the top, bottom, and **left** edges; otherwise the `.width(coverWidth)` dot column at
  `BottomStart` won't line up with the cover.
- Apply `statusBarsPadding() + padding(start = Spacing.md, vertical = Spacing.lg)` to the title
  Column only.
- Remove `HeroCta` and `HeroProgressRow` calls (CTA moves to `HeroBottomStrip`; progress is rebuilt
  there).

**d) `HeroForegroundColumn` (compact/phone layout):**

- Remove `HeroCta` and `HeroProgressRow` calls (they move to `HeroBottomStrip`).
- Keep the centred text block with `statusBarsPadding()`.

**e) Delete `HeroProgressRow`.** After (c) and (d) its only two call sites are gone, and
`HeroBottomStrip` calls `CoverProgress` directly rather than reusing it — so leaving it in place
would be an unused private function (ktlint / compiler warning). Remove it.

**f) New private `HeroBottomStrip`:**

```kotlin
@Composable
private fun HeroBottomStrip(
    page: HeroPage,
    kind: HeroKind,
    onComicTap: (ComicWithProgress) -> Unit,
    onSeriesTap: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        HeroCta(page, kind, onComicTap, onSeriesTap)
        if (page is HeroPage.Tome) {
            CoverProgress(page.comic.progressFraction, modifier = Modifier.weight(1f))
            Text(
                "p. ${(page.comic.progress?.page ?: 0) + 1}/${page.comic.comic.pageCount}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.75f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}
```

Placed at `Alignment.BottomStart` + `offset(y = HeroCoverBottomOverflow)`.
With a Button height of 40 dp: strip draws from `heroHeight − 20 dp` to `heroHeight + 20 dp`,
so the button's centre sits exactly on the hero's bottom edge. `HeroCta` is retained and reused
here.

### 2. `app/src/main/java/com/jpishimwe/yatta/ui/library/LibraryScreenContent.kt`

- Import `HeroCoverBottomOverflow`.
- Change `topPadding = heroHeight` → `topPadding = heroHeight + HeroCoverBottomOverflow` in the
  `LibraryGrid` call (currently `LibraryScreenContent.kt:155`).

This ensures the first grid item begins exactly where the button's bottom edge ends — no overlap.

---

## What does NOT change

- `HeroBackdrop.kt` — untouched.
- `HeroCoverThumb`, `HeroTextBlock`, `HeroCta`, `HeroDots` — these private helpers remain; only their
  call sites change. (`HeroProgressRow` is the exception — it is deleted, see step **e**.)
- `SeriesDetailScreenContent.kt` — unaffected.
- No data layer, ViewModel, or Room changes.

---

## Verification

1. `.\gradlew.bat ktlintFormat && .\gradlew.bat assembleDebug` — clean (no unused-symbol warning
   for the removed `HeroProgressRow`).
2. `.\gradlew.bat test` — unit tests pass.
3. Visually (tablet emulator, expanded/medium):
   - Cover fills edge-to-edge, top-to-bottom of the hero (including the left edge).
   - Page dots appear centred at the bottom of the cover image.
   - Resume button straddles the hero/grid boundary (half in, half out).
   - **The Resume button is tappable across its full height** — including the lower half that sits
     below the hero bounds over the grid's top padding (no ancestor clips, so it should hit-test;
     verify because the offset places it outside the inner Box).
   - Progress bar bleeds right from Resume to the page count label.
   - Scrolling — first grid item is not hidden under the button.
4. Compact (phone) — backdrop visible, bottom strip correct, no crash.
