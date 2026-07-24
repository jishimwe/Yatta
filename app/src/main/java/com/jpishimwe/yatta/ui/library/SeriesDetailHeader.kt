package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.model.seriesFacts
import com.jpishimwe.yatta.ui.designsystem.CoverProgress
import com.jpishimwe.yatta.ui.designsystem.HeroBackdrop
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaPrimaryButton
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.clampSeed
import com.jpishimwe.yatta.ui.designsystem.coverSharedElement
import com.jpishimwe.yatta.ui.designsystem.rememberHeroHeight
import com.jpishimwe.yatta.ui.designsystem.seriesFactsStrings
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.HankenGrotesk

/**
 * Below this width, the bottom strip has no room beside a full-height cover (polish review: a
 * phone-width hero left a "Continue Reading" button only ~138dp to work with, wrapping the label
 * and collapsing the progress bar to zero). Mirrors Material's own compact/medium window-width
 * boundary (`WindowWidthSizeClass.COMPACT` is `< 600dp`), but measured off this hero's own
 * [BoxWithConstraints] rather than the window size class so it reacts to the hero's actual
 * available width — and so it renders correctly in an `@Preview` sized below the threshold.
 */
private val SeriesHeroCompactMaxWidth = 600.dp

/** The cover's share of available width once it can no longer be sized off hero height alone. */
private const val COMPACT_COVER_WIDTH_FRACTION = 0.34f

/**
 * The series' hero: its cover at full bleed, its name, and the one button that resumes reading.
 *
 * Spans the grid's full width as its first item, so it scrolls away with the covers rather than
 * pinning — the art is the interface, and a header that never leaves is a header that never stops
 * costing rows.
 */
@Composable
internal fun SeriesHeader(
    series: Series?,
    featured: ComicWithProgress?,
    seedColor: Color,
    onComicTap: (ComicWithProgress) -> Unit,
    topInset: Dp = 0.dp,
    /** True while match mode's grid of match tiles is active (item 6, series-page review): the
     * strip's Continue/Start button would otherwise open the reader on top of the in-progress
     * match session, so it's suppressed for the duration. The header text/cover stay. */
    matchActive: Boolean = false,
) {
    val seriesId = series?.id
    val heroHeight = rememberHeroHeight()
    val isInProgress = featured?.progress?.let { !it.completed && it.page > 0 } == true
    val coverPath = featured?.comic?.coverThumbPath ?: series?.coverThumbPath
    val sharedElementKey = seriesId?.let { "series-cover-$it" }

    BoxWithConstraints(
        modifier =
            Modifier
                // The grid's own contentPadding insets every item by Spacing.lg on each
                // side; bleed past it here so the backdrop reaches the true screen edges
                // like HeroCarousel's, instead of showing background margins beside it.
                .gridHorizontalBleed(Spacing.lg)
                .fillMaxWidth()
                .height(heroHeight),
    ) {
        val isCompact = maxWidth < SeriesHeroCompactMaxWidth
        // Spacing.lg clearance above and below the cover, matching the home hero's cover — the
        // pager foreground in HeroCarousel is padded Spacing.lg on every side (atop the status-bar
        // inset both heroes already share), so its cover is inset Spacing.lg top and bottom.
        // Subtracting a single Spacing.lg here left this cover a full Spacing.lg taller — and, at a
        // fixed 2:3, wider — than the library hero's, the size mismatch this now removes.
        val coverWidth = (heroHeight - topInset - Spacing.lg * 2) * (2f / 3f)
        // Computed here, not inside the Column below: BoxWithConstraintsScope.maxWidth needs
        // an unambiguous implicit receiver, and nesting under ColumnScope's own receiver
        // requires an explicit qualifier.
        val compactCoverWidth = minOf(coverWidth, maxWidth * COMPACT_COVER_WIDTH_FRACTION)

        Box(Modifier.fillMaxSize().clipToBounds()) {
            HeroBackdrop(
                coverPath = coverPath,
                seedColor = seedColor,
                modifier = Modifier.fillMaxSize(),
            )

            if (isCompact) {
                // Tablet's Row-beside-strip geometry doesn't fit here: stack cover+text above
                // the strip instead of beside it, so the strip can claim the hero's full width
                // rather than starve in whatever's left to the right of the cover. Anchored to
                // the bottom (not centered/top) so it reads as one contiguous block sitting at
                // the base of the band.
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(
                                start = Spacing.lg,
                                end = Spacing.lg,
                                // Only the cover ever sits flush against the band's bottom
                                // edge here — when there's a featured comic, the strip
                                // below it already occupies that edge (and stays flush,
                                // matching the tablet branch and HeroCarousel's strip). Match
                                // mode suppresses the strip (item 6), so it counts as "no strip"
                                // for this purpose too.
                                bottom = if (featured == null || matchActive) Spacing.lg else 0.dp,
                            ),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = topInset),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xl),
                    ) {
                        SeriesCoverArt(
                            coverPath = coverPath,
                            seriesName = series?.name,
                            sharedElementKey = sharedElementKey,
                            sizeModifier = Modifier.width(compactCoverWidth),
                        )
                        SeriesHeaderText(
                            series = series,
                            isInProgress = isInProgress,
                            seedColor = seedColor,
                            topInset = 0.dp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (featured != null && !matchActive) {
                        Spacer(Modifier.height(Spacing.md))
                        SeriesBottomStrip(
                            featured = featured,
                            isInProgress = isInProgress,
                            startInset = 0.dp,
                            onComicTap = onComicTap,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                Row(
                    // Foreground content keeps the grid's original inset (now applied locally
                    // since the Box above no longer gets it for free) so the cover/title don't
                    // touch the bled edges.
                    modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xl),
                ) {
                    SeriesCoverArt(
                        coverPath = coverPath,
                        seriesName = series?.name,
                        sharedElementKey = sharedElementKey,
                        sizeModifier = Modifier.fillMaxHeight().padding(vertical = Spacing.lg),
                        topInset = topInset,
                    )

                    SeriesHeaderText(
                        series = series,
                        isInProgress = isInProgress,
                        seedColor = seedColor,
                        topInset = topInset,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (featured != null && !matchActive) {
                    SeriesBottomStrip(
                        featured = featured,
                        isInProgress = isInProgress,
                        startInset = coverWidth + Spacing.xl + Spacing.md,
                        onComicTap = onComicTap,
                        modifier =
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = Spacing.lg),
                    )
                }
            }
        }
    }
}

/**
 * The hero cover thumbnail. [sizeModifier] decides how it's sized — full hero height (tablet, via
 * [Modifier.fillMaxHeight]) or a capped width (compact, via [Modifier.width]) — everything else
 * (aspect ratio, clip, shared-element, placeholder) is identical either way.
 */
@Composable
private fun SeriesCoverArt(
    coverPath: String?,
    seriesName: String?,
    sharedElementKey: String?,
    sizeModifier: Modifier,
    topInset: Dp = 0.dp,
) {
    // Background/placeholder clip lives on this outer Box; the shared-element image below carries
    // its own resting clip via coverSharedElement, so flight and rest are the same shape by
    // construction (motion-grounding §0.4).
    Box(
        modifier =
            Modifier
                .padding(top = topInset)
                .then(sizeModifier)
                .aspectRatio(2f / 3f)
                .clip(YattaShapes.cover)
                .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        val imageModifier =
            Modifier.fillMaxSize().coverSharedElement(
                sharedElementKey,
                YattaShapes.cover,
            )
        if (coverPath != null) {
            AsyncImage(
                model = coverPath,
                contentDescription = seriesName,
                contentScale = ContentScale.Crop,
                modifier = imageModifier,
            )
        } else {
            Box(imageModifier, contentAlignment = Alignment.Center) {
                Icon(
                    YattaIcons.Book,
                    contentDescription = null,
                    modifier = Modifier.size(72.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Eyebrow, name, count, summary — the text column beside the hero cover. */
@Composable
private fun SeriesHeaderText(
    series: Series?,
    isInProgress: Boolean,
    seedColor: Color,
    topInset: Dp,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier.padding(
                top = topInset,
                start = Spacing.md,
                end = Spacing.lg,
                bottom = Spacing.lg,
            ),
    ) {
        val eyebrow =
            if (isInProgress) {
                stringResource(R.string.series_eyebrow_continue)
            } else {
                stringResource(R.string.series_eyebrow_default)
            }
        // HeroBackdrop is always dark (40% black overlay + scrims) regardless of app theme, so
        // `colorScheme.primary` reads fine in dark theme's orange but is unreadable light-theme
        // blue over scrimmed art; anchor to the seed instead and clamp it for contrast, same as
        // HeroCarousel's eyebrow (design-language §2).
        val eyebrowColor = remember(seedColor) { clampSeed(seedColor) }
        Text(
            text = eyebrow,
            style =
                MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HankenGrotesk,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.24.em,
                    color = eyebrowColor,
                ),
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = series?.name ?: "",
            style =
                MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = BricolageGrotesque,
                    color = Color.White,
                ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        // Facts read through the same SeriesFacts formatter every other long-press/match surface
        // uses (modal-grammar plan, finding 3) — this line used to say "N issues", the hero's own
        // third phrasing of the same volume count the library grid and match sheet already called
        // "vols"; now all three agree.
        val facts = series?.let { seriesFactsStrings(seriesFacts(it)) }
        Text(
            text =
                facts?.let { f -> f.status?.let { "${f.volumeCount} · $it" } ?: f.volumeCount }
                    ?: "",
            style =
                MaterialTheme.typography.bodyMedium.copy(
                    color = Color.White.copy(alpha = 0.75f),
                ),
        )
        series?.summary?.let { summary ->
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = summary,
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        color = Color.White.copy(alpha = 0.75f),
                    ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        facts?.let {
            // Read-progress fact, not the matched/unmatched sync state (item 1, series-page
            // review) — that plumbing detail moved to a dot indicator on the find-metadata
            // button instead, where the action that would fix it actually lives.
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = it.completedCount,
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        color = Color.White.copy(alpha = 0.6f),
                    ),
            )
        }
    }
}

/**
 * Start/Continue plus, mid-read, the progress bar and page count. [startInset] clears the cover
 * beside it (tablet) or is zero when the strip instead sits full-width beneath the cover row
 * (compact) — see [SeriesHeader].
 */
@Composable
private fun SeriesBottomStrip(
    featured: ComicWithProgress,
    isInProgress: Boolean,
    startInset: Dp,
    onComicTap: (ComicWithProgress) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = startInset)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.3f)),
                    ),
                ).padding(top = 20.dp, bottom = Spacing.md)
                .padding(end = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        YattaPrimaryButton(
            text =
                if (isInProgress) {
                    stringResource(R.string.series_featured_continue)
                } else {
                    stringResource(R.string.series_featured_start)
                },
            onClick = { onComicTap(featured) },
        )
        if (isInProgress) {
            CoverProgress(fraction = featured.progressFraction, modifier = Modifier.weight(1f))
            Text(
                stringResource(
                    R.string.reader_page_indicator_short,
                    (featured.progress?.page ?: 0) + 1,
                    featured.comic.pageCount,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.75f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

/**
 * Expands this item past a Lazy layout's horizontal `contentPadding` by [inset] on each side,
 * so a single full-span item (the hero) can bleed to the true container edges while every other
 * item still respects the grid's inset. [SeriesHeader] is kept as a scrolling grid item rather
 * than a pinned overlay like [com.jpishimwe.yatta.ui.designsystem.HeroCarousel] (it scrolls away
 * with the covers below it), so it has to claw the inset back itself instead of simply living
 * outside the padded content area.
 */
private fun Modifier.gridHorizontalBleed(inset: Dp) =
    layout { measurable, constraints ->
        val insetPx = inset.roundToPx()
        val bledWidth = constraints.maxWidth + insetPx * 2
        val placeable =
            measurable.measure(
                constraints.copy(minWidth = bledWidth, maxWidth = bledWidth),
            )
        // Report the *incoming* width, not the bled one: the grid measures full-span items with
        // fixed constraints, and a size report that violates them gets coerced with the overflow
        // auto-centered — which shifted this whole header [inset] left (cover flush to the screen
        // edge, backdrop stopping [inset] short of the right). The child still measures at
        // bledWidth and simply draws past our reported bounds on both sides.
        layout(constraints.maxWidth, placeable.height) {
            placeable.placeRelative(-insetPx, 0)
        }
    }
