package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicDisplayName
import com.jpishimwe.yatta.model.ComicFilePath
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.ui.designsystem.CoverCard
import com.jpishimwe.yatta.ui.designsystem.CoverCardMinWidth
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.CoverPrimaryAction
import com.jpishimwe.yatta.ui.designsystem.SheetCover
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.rememberCoverSeedColor
import com.jpishimwe.yatta.ui.metadata.MatchMode
import com.jpishimwe.yatta.ui.metadata.MatchModeCoverCard
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/**
 * The series' volumes, under its hero.
 *
 * The header is an item rather than a sibling above the grid so the two scroll as one surface — the
 * covers are the content, and the hero is just the first of them.
 */
@Composable
internal fun SeriesDetailGrid(
    state: SeriesDetailUiState.Loaded,
    hazeState: HazeState,
    paletteCache: CoverPaletteCache,
    onComicTap: (ComicWithProgress) -> Unit,
    modifier: Modifier = Modifier,
    match: MatchMode? = null,
    onConvertToCbz: ((ComicWithProgress) -> Unit)? = null,
    onComicGridTap: (ComicWithProgress) -> Unit = {},
    onEditMetadata: ((ComicWithProgress) -> Unit)? = null,
    onMarkComicRead: (ComicWithProgress) -> Unit = {},
    onMarkComicUnread: (ComicWithProgress) -> Unit = {},
    onSetAsSeriesCover: (ComicWithProgress) -> Unit = {},
    matchBarInset: Dp = 0.dp,
) {
    val series = state.series
    val comics = state.comics
    val featured = selectFeaturedComic(comics)
    val seedColor =
        rememberCoverSeedColor(
            coverPath = featured?.comic?.coverThumbPath ?: series?.coverThumbPath,
            paletteCache = paletteCache,
        )
    var actionsSheetComic by remember { mutableStateOf<ComicWithProgress?>(null) }
    var remapComicId by remember { mutableStateOf<Long?>(null) }

    val review = match?.review
    val entriesByComicId =
        remember(review) { review?.entries?.associateBy { it.comic.id }.orEmpty() }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = CoverCardMinWidth),
        modifier = modifier.fillMaxSize().hazeSource(state = hazeState),
        contentPadding =
            PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                bottom =
                    WindowInsets.navigationBars
                        .asPaddingValues()
                        .calculateBottomPadding() + Spacing.lg + matchBarInset,
            ),
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            SeriesHeader(
                series = series,
                featured = featured,
                seedColor = seedColor,
                onComicTap = onComicTap,
                topInset =
                    WindowInsets.statusBars
                        .asPaddingValues()
                        .calculateTopPadding(),
            )
        }
        state.writeState?.let { writeState ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                MetadataWriteBanner(writeState)
            }
        }
        items(comics, key = { it.comic.id }) { cwp ->
            val reviewEntry = entriesByComicId[cwp.comic.id]
            if (review != null && reviewEntry != null) {
                MatchModeCoverCard(
                    cwp = cwp,
                    seriesName = series?.name,
                    entry = reviewEntry.entry,
                    availableVolumes = review.availableVolumes,
                    seriesOnly = review.seriesOnly,
                    menuExpanded = remapComicId == cwp.comic.id,
                    onMenuExpandedChange = { open ->
                        remapComicId = if (open) cwp.comic.id else null
                    },
                    onEvent = match.onEvent,
                )
            } else {
                val badgeLabel =
                    if (cwp.comic.pageCount > 0) {
                        LocalResources.current.getQuantityString(
                            R.plurals.library_page_count_badge,
                            cwp.comic.pageCount,
                            cwp.comic.pageCount,
                        )
                    } else {
                        null
                    }
                CoverCard(
                    coverPath = cwp.comic.coverThumbPath,
                    title = ComicDisplayName.label(cwp.comic, series?.name),
                    sharedElementKey = "comic-cover-${cwp.comic.comicHash}",
                    progressFraction = cwp.progressFraction,
                    badgeLabel = badgeLabel,
                    completed = cwp.progress?.completed == true,
                    primaryAction = CoverPrimaryAction.Grid(onClick = { onComicGridTap(cwp) }),
                    onClick = { onComicTap(cwp) },
                    onLongClick = { actionsSheetComic = cwp },
                )
            }
        }
    }

    actionsSheetComic?.let { cwp ->
        val isConvertible = onConvertToCbz != null && cwp.comic.id in state.convertibleComicIds
        CoverActionsSheet(
            title = ComicDisplayName.label(cwp.comic, series?.name),
            items =
                comicCoverActions(
                    cwp,
                    isConvertible = isConvertible,
                    hasEditMetadata = onEditMetadata != null,
                ),
            onAction = { action ->
                when (action) {
                    CoverAction.MarkRead -> onMarkComicRead(cwp)
                    CoverAction.MarkUnread -> onMarkComicUnread(cwp)
                    CoverAction.SetAsSeriesCover -> onSetAsSeriesCover(cwp)
                    CoverAction.Convert -> onConvertToCbz?.invoke(cwp)
                    CoverAction.EditMetadata -> onEditMetadata?.invoke(cwp)
                }
            },
            onDismiss = { actionsSheetComic = null },
            cover = { SheetCover(cwp.comic.coverThumbPath) },
            detail = { ComicInfoDetail(cwp) },
        )
    }
}

/**
 * The volume's detail lines under the sheet's title: what it is, then where it lives.
 *
 * Emits its `Text`s straight into the caller's column instead of wrapping them in one of its own —
 * it is only ever a [com.jpishimwe.yatta.ui.designsystem.YattaActionSheet] `supporting` slot, which
 * already stacks its children.
 *
 * The path was `comic.fileUri` printed raw and ellipsized: a `content://` SAF URI whose visible half
 * is all scheme and percent-encoding. [ComicFilePath] reduces it to the folders that place the file.
 */
@Composable
private fun ComicInfoDetail(cwp: ComicWithProgress) {
    val pageCountText =
        if (cwp.comic.pageCount > 0) {
            LocalResources.current.getQuantityString(
                R.plurals.library_page_count_badge,
                cwp.comic.pageCount,
                cwp.comic.pageCount,
            )
        } else {
            null
        }
    Text(
        text = listOfNotNull(cwp.comic.format, pageCountText).joinToString(" · "),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ComicFilePath.folderLabel(cwp.comic.fileUri)?.let { folder ->
        Text(
            text = folder,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
