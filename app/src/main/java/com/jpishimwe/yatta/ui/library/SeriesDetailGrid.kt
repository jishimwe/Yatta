package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicDisplayName
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.ui.comic.ComicSheet
import com.jpishimwe.yatta.ui.comic.ComicSheetReadState
import com.jpishimwe.yatta.ui.comic.comicSheetReadState
import com.jpishimwe.yatta.ui.designsystem.CoverCard
import com.jpishimwe.yatta.ui.designsystem.CoverCardMinWidth
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.CoverPrimaryAction
import com.jpishimwe.yatta.ui.designsystem.EmptyState
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.rememberCoverSeedColor
import com.jpishimwe.yatta.ui.designsystem.requireGlassModalController
import com.jpishimwe.yatta.ui.metadata.MatchDiffSheet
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
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
    match: MatchMode? = null,
    onComicGridTap: (ComicWithProgress) -> Unit = {},
    /** "Read again" from the comic sheet (task 2, completed-latch fix) — opens at page 0 rather
     * than [onComicTap]'s resume-at-saved-page behaviour. Only reachable when
     * [comicSheetReadState] resolves to [ComicSheetReadState.ReadAgain]. */
    onReadAgain: (ComicWithProgress) -> Unit = {},
    onRescanLibrary: () -> Unit = {},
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
    val modalController = requireGlassModalController()
    var actionsSheetComic by remember { mutableStateOf<ComicWithProgress?>(null) }
    var actionsSheetAnchor by remember { mutableStateOf<ModalAnchor?>(null) }
    var remapComicId by remember { mutableStateOf<Long?>(null) }

    val review = match?.review
    val entriesByComicId =
        remember(review) { review?.entries?.associateBy { it.comic.id }.orEmpty() }

    LazyVerticalGrid(
        state = gridState,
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
                matchActive = review != null,
            )
        }
        state.writeState?.let { writeState ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                MetadataWriteBanner(writeState)
            }
        }
        if (comics.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    EmptyState(
                        icon = YattaIcons.Book,
                        title = stringResource(R.string.series_empty_title),
                        subtitle = stringResource(R.string.series_empty_subtitle),
                    )
                    Spacer(Modifier.height(Spacing.md))
                    YattaTonalButton(
                        text = stringResource(R.string.series_empty_rescan),
                        onClick = onRescanLibrary,
                    )
                }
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
                    lockedFields = reviewEntry.lockedFields,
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
                val anchorKey = "comic-cover-anchor-${cwp.comic.id}"
                CoverCard(
                    coverPath = cwp.comic.coverThumbPath,
                    title = ComicDisplayName.label(cwp.comic, series?.name),
                    sharedElementKey = "comic-cover-${cwp.comic.comicHash}",
                    progressFraction = cwp.progressFraction,
                    badgeLabel = badgeLabel,
                    completed = cwp.progress?.completed == true,
                    primaryAction = CoverPrimaryAction.Grid(onClick = { onComicGridTap(cwp) }),
                    onClick = { onComicTap(cwp) },
                    onLongClick = {
                        actionsSheetAnchor = modalController.anchorFor(anchorKey)
                        actionsSheetComic = cwp
                    },
                    modifier = Modifier.modalAnchor(anchorKey),
                )
            }
        }
    }

    // The combined comic sheet (D2) replaces CoverActionsSheet for the comic case — view, act, and
    // (from stage 2) edit all live on the one surface now. Anchored to the pressed cover
    // (anchored-modals plan, Stage 4 task 12 — the reference case for the rest of the migration).
    actionsSheetComic?.let { cwp ->
        ComicSheet(
            comicId = cwp.comic.id,
            onDismiss = { actionsSheetComic = null },
            anchor = actionsSheetAnchor,
            // A completed comic's saved page is the last page (natural completion, or
            // LibraryRepository.markComicRead) — "Read again" must restart at page 0 rather than
            // reopen on the final page, so it routes to a dedicated callback instead of onComicTap's
            // resume-at-saved-page behaviour (task 2, completed-latch fix).
            onRead = {
                if (comicSheetReadState(cwp) is ComicSheetReadState.ReadAgain) {
                    onReadAgain(cwp)
                } else {
                    onComicTap(cwp)
                }
                actionsSheetComic = null
            },
        )
    }

    // The per-volume diff (match-review-diff plan Stage 3), opened from a match-mode tile's Info
    // button — the opt-in file-IO tier, loaded only for the row the user opens. review's non-null
    // check alone proves match is non-null too, same as the grid items block above.
    if (review?.openDiff != null) {
        MatchDiffSheet(review = review, seriesName = series?.name, onEvent = match.onEvent)
    }
}
