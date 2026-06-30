---
type: design
feature: library-redesign
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/library-redesign
---

# Hero Carousel — Full-Height Cover + Bottom-Edge CTA Strip

## What Changes

The `HeroCarousel` cover grows to fill the entire hero area edge-to-edge (top/bottom/left), page dots move onto the cover image, and a new `HeroBottomStrip` row straddles the hero/grid boundary — button centre exactly on the bottom edge. `HeroBackdrop`, the data layer, and `SeriesDetailScreenContent` are untouched.

---

## Layout

```
┌──────────────────────────────────────────────────────┐  ← top of screen / status bar
│ ╔══════╗                                             │
│ ║      ║  CONTINUE READING                           │
│ ║cover ║  Monster v01                                │
│ ║ full ║  Page 8 of 437                              │  heroHeight
│ ║height║                                             │
│ ╚═● ○○═╝                                             │  ← dots on cover, bottom-centre
└───────────  [Resume]════████░░░░  p.8/437 ───────────┘  ← CTA strip straddles hero bottom edge
──────────────────────────────────────────────────────────  ← first grid item
```

---

## File Changes

### `HeroCarousel.kt`

**New constants** (file-level, after `HeroContent`):
```kotlin
val HeroCoverBottomOverflow: Dp = 20.dp   // half of M3 Button height (40 dp)
private val HeroCoverAspect = 2f / 3f
```

**New imports**:
- `androidx.compose.ui.unit.Dp`
- `androidx.compose.foundation.layout.offset`

**`HeroCarousel`** — two-Box restructure:
- Outer `Box(modifier.fillMaxWidth().height(heroHeight))` — NO `clipToBounds()` → strip can draw below.
- Inner `Box(Modifier.fillMaxSize().clipToBounds())` — backdrop Crossfade + HorizontalPager, same as today.
- Dots move inside inner Box at `BottomStart`, width = `heroHeight * HeroCoverAspect`, centred within that column.
- `HeroBottomStrip` added to outer Box at `BottomStart + offset(y = HeroCoverBottomOverflow)`.

**`HeroForegroundRow`**:
- Remove ALL padding+statusBarsPadding from the Row (cover must reach all edges).
- Move `statusBarsPadding() + padding(start = Spacing.md, vertical = Spacing.lg)` onto the title Column only.
- Remove `HeroCta` and `HeroProgressRow` calls (both move to `HeroBottomStrip`).

**`HeroForegroundColumn`**:
- Remove `HeroCta` and `HeroProgressRow` calls only. Text block and padding unchanged.

**Delete `HeroProgressRow`** — no remaining call sites.

**New `HeroBottomStrip`**:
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
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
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

### `LibraryScreenContent.kt`

- Import `HeroCoverBottomOverflow`.
- `topPadding = heroHeight` → `topPadding = heroHeight + HeroCoverBottomOverflow` (line ~155).

---

## Verification

1. `ktlintFormat && ktlintCheck` — no unused-symbol warning for removed `HeroProgressRow`.
2. `assembleDebug` — succeeds.
3. `test` — unit tests pass.
4. Visual (tablet/expanded): cover edge-to-edge; dots centred under cover; Resume button straddles boundary and is fully tappable; progress bar runs to page count; first grid item not obscured.
5. Visual (compact/phone): text block centred, bottom strip correct, no crash.