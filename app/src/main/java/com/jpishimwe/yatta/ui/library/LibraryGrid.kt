package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.HeroKind
import com.jpishimwe.yatta.model.HeroSubjects
import com.jpishimwe.yatta.model.ScanState
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.designsystem.CoverCard
import com.jpishimwe.yatta.ui.designsystem.CoverCardMinWidth
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.CoverPrimaryAction
import com.jpishimwe.yatta.ui.designsystem.CoverTitleStyle
import com.jpishimwe.yatta.ui.designsystem.EmptyState
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.SectionHeader
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.rememberHeroHeight
import com.jpishimwe.yatta.ui.designsystem.requireGlassModalController

/**
 * Loading's structural stand-in for the hero + grid it's about to become — a dim hero-height block
 * plus a few caption-less card placeholders, so the page's architecture is stable from frame one
 * and the [LibraryUiState.Loaded] crossfade lands into already-reserved space instead of a hard cut
 * (motion-grounding §4.1).
 */
@Composable
internal fun LibrarySkeleton() {
    val heroHeight = rememberHeroHeight()
    val placeholderColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(heroHeight).background(placeholderColor))
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            repeat(3) {
                Box(
                    Modifier
                        .weight(1f)
                        .aspectRatio(2f / 3f)
                        .clip(YattaShapes.cover)
                        .background(placeholderColor),
                )
            }
        }
    }
}

@Composable
private fun ScanBanner(scanState: ScanState) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
    ) {
        if (scanState.error != null) {
            Text(
                text = stringResource(R.string.library_scan_failed, scanState.error ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        } else if (scanState.running) {
            val progress =
                if (scanState.total > 0) scanState.done.toFloat() / scanState.total else -1f
            if (progress < 0) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
            Text(
                text =
                    if (scanState.total > 0) {
                        stringResource(
                            R.string.library_scanning_progress,
                            scanState.done,
                            scanState.total,
                        )
                    } else {
                        stringResource(R.string.library_scanning_generic)
                    },
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
    }
}

@Composable
internal fun LibraryGrid(
    uiState: LibraryUiState.Loaded,
    heroSubjects: HeroSubjects?,
    paletteCache: CoverPaletteCache,
    onSeriesTap: (Long) -> Unit,
    onComicTap: (ComicWithProgress) -> Unit,
    onSeriesRead: (Long) -> Unit,
    onSeriesLongPress: (Series, ModalAnchor?) -> Unit,
    onSeeAllRecentlyAdded: () -> Unit,
    topPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val modalController = requireGlassModalController()

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = CoverCardMinWidth),
        modifier = modifier.fillMaxWidth(),
        contentPadding =
            PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = topPadding,
                // Nav-bar insets, not a fixed guess — a 3-button nav bar otherwise underlaps the
                // grid's last row (matches SeriesDetailGrid's identical formula).
                bottom =
                    WindowInsets.navigationBars
                        .asPaddingValues()
                        .calculateBottomPadding() + Spacing.lg,
            ),
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        uiState.scanState?.let { scanState ->
            item(span = { GridItemSpan(maxLineSpan) }) { ScanBanner(scanState) }
        }

        val recentSeries = selectRecentlyAddedSeries(uiState.recentlyAdded, uiState.series).take(15)
        if (uiState.recentlyAdded.isNotEmpty() &&
            heroSubjects?.kind != HeroKind.RecentlyAdded
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .35f),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier =
                            Modifier.padding(
                                horizontal = Spacing.md,
                                vertical = Spacing.sm,
                            ),
                    ) {
                        SectionHeader(
                            title = stringResource(R.string.library_section_recently_added),
                            actionLabel = stringResource(R.string.library_see_all),
                            onAction = onSeeAllRecentlyAdded,
                            topPadding = 0.dp,
                        )
                        LazyRow(
                            contentPadding = PaddingValues(bottom = Spacing.md),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        ) {
                            this.items(recentSeries, key = { it.id }) { series ->
                                val badgeLabel =
                                    LocalResources.current.getQuantityString(
                                        R.plurals.library_volume_count_badge,
                                        series.comicCount,
                                        series.comicCount,
                                    )
                                val anchorKey = "series-recent-anchor-${series.id}"
                                CoverCard(
                                    coverPath = series.coverThumbPath,
                                    title = series.name,
                                    titleStyle = CoverTitleStyle.Overlay,
                                    badgeLabel = badgeLabel,
                                    onClick = { onSeriesTap(series.id) },
                                    onLongClick = {
                                        onSeriesLongPress(
                                            series,
                                            modalController.anchorFor(anchorKey),
                                        )
                                    },
                                    modifier =
                                        Modifier
                                            .width(
                                                CoverCardMinWidth,
                                            ).modalAnchor(anchorKey),
                                )
                            }
                        }
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            val seriesCountText =
                LocalResources.current.getQuantityString(
                    R.plurals.library_series_count,
                    uiState.series.size,
                    uiState.series.size,
                )
            SectionHeader(title = seriesCountText)
        }

        if (uiState.series.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    icon = YattaIcons.Book,
                    title = stringResource(R.string.library_search_empty_title),
                    subtitle =
                        if (uiState.searchQuery.isNotBlank()) {
                            stringResource(R.string.library_search_empty_subtitle)
                        } else {
                            stringResource(R.string.library_rescan_empty_subtitle)
                        },
                )
            }
        } else {
            items(
                items = uiState.series,
                key = { it.id },
                contentType = { "series_card" },
            ) { series ->
                val badgeLabel =
                    LocalResources.current.getQuantityString(
                        R.plurals.library_volume_count_badge,
                        series.comicCount,
                        series.comicCount,
                    )
                val anchorKey = "series-grid-anchor-${series.id}"
                CoverCard(
                    coverPath = series.coverThumbPath,
                    title = series.name,
                    sharedElementKey = "series-cover-${series.id}",
                    badgeLabel = badgeLabel,
                    primaryAction = CoverPrimaryAction.Read(onClick = { onSeriesRead(series.id) }),
                    onClick = { onSeriesTap(series.id) },
                    onLongClick = {
                        onSeriesLongPress(
                            series,
                            modalController.anchorFor(anchorKey),
                        )
                    },
                    modifier = Modifier.modalAnchor(anchorKey),
                )
            }
        }
    }
}
