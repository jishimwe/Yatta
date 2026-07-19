package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalResources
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
import com.jpishimwe.yatta.ui.designsystem.CoverProgress
import com.jpishimwe.yatta.ui.designsystem.HeroBackdrop
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaPrimaryButton
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.coverSharedElement
import com.jpishimwe.yatta.ui.designsystem.rememberHeroHeight
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.HankenGrotesk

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
) {
    val seriesId = series?.id
    val heroHeight = rememberHeroHeight()
    val coverWidth = (heroHeight - topInset) * (2f / 3f)
    val isInProgress = featured?.progress?.let { !it.completed && it.page > 0 } == true

    Column {
        Box(
            modifier =
                Modifier
                    // The grid's own contentPadding insets every item by Spacing.lg on each
                    // side; bleed past it here so the backdrop reaches the true screen edges
                    // like HeroCarousel's, instead of showing background margins beside it.
                    .gridHorizontalBleed(Spacing.lg)
                    .fillMaxWidth()
                    .height(heroHeight),
        ) {
            Box(Modifier.fillMaxSize().clipToBounds()) {
                HeroBackdrop(
                    coverPath = featured?.comic?.coverThumbPath ?: series?.coverThumbPath,
                    seedColor = seedColor,
                    modifier = Modifier.fillMaxSize(),
                )

                Row(
                    // Foreground content keeps the grid's original inset (now applied locally
                    // since the Box above no longer gets it for free) so the cover/title don't
                    // touch the bled edges.
                    modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xl),
                ) {
                    val coverPath = featured?.comic?.coverThumbPath ?: series?.coverThumbPath
                    val sharedElementKey = seriesId?.let { "series-cover-$it" }

                    // Background/placeholder clip lives on this outer Box; the shared-element
                    // image below carries its own resting clip via coverSharedElement, so flight
                    // and rest are the same shape by construction (motion-grounding §0.4).
                    Box(
                        modifier =
                            Modifier
                                .padding(top = topInset)
                                .fillMaxHeight()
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
                                contentDescription = series?.name,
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

                    SeriesHeaderText(
                        series = series,
                        isInProgress = isInProgress,
                        topInset = topInset,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (featured != null) {
                    SeriesBottomStrip(
                        featured = featured,
                        isInProgress = isInProgress,
                        coverWidth = coverWidth,
                        onComicTap = onComicTap,
                        modifier =
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = Spacing.lg),
                    )
                }
            }
        }

        HorizontalDivider()
    }
}

/** Eyebrow, name, count, summary — the text column beside the hero cover. */
@Composable
private fun SeriesHeaderText(
    series: Series?,
    isInProgress: Boolean,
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
        Text(
            text = eyebrow,
            style =
                MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HankenGrotesk,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.24.em,
                    color = MaterialTheme.colorScheme.primary,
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
        val count = series?.comicCount ?: 0
        Text(
            text =
                LocalResources.current
                    .getQuantityString(R.plurals.series_issue_count, count, count)
                    .let { issueCount ->
                        series?.status?.let {
                            "$issueCount · ${it.replaceFirstChar(Char::uppercase)}"
                        } ?: issueCount
                    },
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
        series?.let {
            val matchedRes =
                if (it.matched) R.string.series_info_matched else R.string.series_info_unmatched
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = stringResource(matchedRes),
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        color = Color.White.copy(alpha = 0.6f),
                    ),
            )
        }
    }
}

/** Start/Continue plus, mid-read, the progress bar and page count — inset to clear the cover. */
@Composable
private fun SeriesBottomStrip(
    featured: ComicWithProgress,
    isInProgress: Boolean,
    coverWidth: Dp,
    onComicTap: (ComicWithProgress) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = coverWidth + Spacing.xl + Spacing.md)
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
        layout(placeable.width, placeable.height) {
            placeable.placeRelative(-insetPx, 0)
        }
    }
