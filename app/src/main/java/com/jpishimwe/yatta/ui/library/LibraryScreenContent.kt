package com.jpishimwe.yatta.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.HeroKind
import com.jpishimwe.yatta.model.HeroSubject
import com.jpishimwe.yatta.model.HeroSubjects
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.ScanState
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.comic.ComicSheet
import com.jpishimwe.yatta.ui.designsystem.CoverCard
import com.jpishimwe.yatta.ui.designsystem.CoverCardMinWidth
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.CoverPrimaryAction
import com.jpishimwe.yatta.ui.designsystem.CoverTitleStyle
import com.jpishimwe.yatta.ui.designsystem.EmptyState
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.designsystem.HeroCarousel
import com.jpishimwe.yatta.ui.designsystem.HeroGround
import com.jpishimwe.yatta.ui.designsystem.HeroGroundOverhang
import com.jpishimwe.yatta.ui.designsystem.MaxContentWidth
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.SectionHeader
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.rememberCoverSeedColor
import com.jpishimwe.yatta.ui.designsystem.rememberHeroHeight
import com.jpishimwe.yatta.ui.designsystem.requireGlassModalController
import com.jpishimwe.yatta.ui.series.SeriesSheet
import com.jpishimwe.yatta.ui.settings.SettingsSheet
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * Selects and groups recently added comics by their series, preserving the recency order.
 */
fun selectRecentlyAddedSeries(
    recentlyAdded: List<ComicWithProgress>,
    series: List<Series>,
): List<Series> {
    val recentSeriesIds = recentlyAdded.map { it.comic.seriesId }.distinct()
    val seriesById = series.associateBy { it.id }
    return recentSeriesIds.mapNotNull { seriesById[it] }
}

/**
 * Selects hero subjects from the three library lists using the fallback chain:
 * in-progress tomes → recently-added-deduped-to-series → full series list → null.
 *
 * Metadata is *not* a parameter: `fetched_json` has to be read from Room, which a pure selector
 * can't do, so the ViewModel layers it on afterwards via [HeroSubjects.withMetadata] — one pass of
 * this chain per emission instead of one before the decode and one after.
 */
fun selectHeroSubjects(
    continueReading: List<ComicWithProgress>,
    recentlyAdded: List<ComicWithProgress>,
    series: List<Series>,
): HeroSubjects? {
    if (continueReading.isNotEmpty()) {
        return HeroSubjects(
            subjects = continueReading.map { HeroSubject.Tome(it) },
            kind = HeroKind.ContinueReading,
        )
    }

    val recentSeries = selectRecentlyAddedSeries(recentlyAdded, series)
    if (recentSeries.isNotEmpty()) {
        // The just-added volume of each series, taken straight from the recency-ordered list the
        // rung was built from — free, and it's the right target twice over: it's what the primary
        // button should open, and it's the numeral the marquee ghosts behind the name. Without it
        // a Collection hero has no numeral at all, which is the whole hook of the marquee.
        val newestBySeries = recentlyAdded.associateBy { it.comic.seriesId }
        return HeroSubjects(
            subjects = recentSeries.map { HeroSubject.Collection(it, newestBySeries[it.id]) },
            kind = HeroKind.RecentlyAdded,
        )
    }

    if (series.isNotEmpty()) {
        // Reachable only when the library has series but no comics at all (a scan that found
        // folders and nothing else), so there is no volume to nominate and no numeral to show —
        // the primary action opens the series page.
        return HeroSubjects(
            subjects = series.map { HeroSubject.Collection(it, next = null) },
            kind = HeroKind.Library,
        )
    }

    return null
}

@Composable
fun LibraryScreenContent(
    uiState: LibraryUiState,
    paletteCache: CoverPaletteCache,
    onSeriesTap: (seriesId: Long) -> Unit,
    onComicTap: (ComicWithProgress) -> Unit,
    onAddLibraryRoot: () -> Unit,
    onRescan: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onSeeAllRecentlyAdded: () -> Unit,
    modifier: Modifier = Modifier,
    onSeriesRead: (Long) -> Unit = {},
    onRemoveLibrary: (Long) -> Unit = {},
    onFindMetadata: (Long) -> Unit = {},
    onRescanLibrary: (Library) -> Unit = {},
) {
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var actionsSheetSeries by remember { mutableStateOf<Series?>(null) }
    var actionsSheetComic by remember { mutableStateOf<ComicWithProgress?>(null) }
    var actionsSheetAnchor by remember { mutableStateOf<ModalAnchor?>(null) }
    var manageLibrariesOpen by rememberSaveable { mutableStateOf(false) }
    var manageLibrariesAnchor by remember { mutableStateOf<ModalAnchor?>(null) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var settingsAnchor by remember { mutableStateOf<ModalAnchor?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        // Keyed on the state's class, not the state itself, so a Loaded->Loaded refresh (a new
        // data-class instance on every scan tick / search keystroke) never restarts this
        // transition — only an actual Loading/Empty/Loaded crossing does. Content fades into
        // already-reserved space on Motion.effects instead of a hard `when` cut
        // (motion-grounding §4.1) — the skeleton below gives Loading the same architecture as
        // Loaded so nothing pops when the swap happens.
        AnimatedContent(
            targetState = uiState,
            contentKey = { it::class },
            transitionSpec = { fadeIn(Motion.effects).togetherWith(fadeOut(Motion.effects)) },
            label = "LibraryStateCrossfade",
        ) { currentState ->
            when (currentState) {
                LibraryUiState.Loading -> LibrarySkeleton()

                LibraryUiState.Empty ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = YattaIcons.Book,
                            title = stringResource(R.string.library_empty_title),
                            subtitle = stringResource(R.string.library_empty_subtitle),
                        )
                    }

                is LibraryUiState.Loaded -> {
                    val heroSubjects = currentState.heroSubjects
                    val heroHeight = rememberHeroHeight()
                    var heroPageIndex by remember { mutableIntStateOf(0) }
                    val currentSubject = heroSubjects?.subjects?.getOrNull(heroPageIndex)
                    val seedColor =
                        rememberCoverSeedColor(
                            coverPath = currentSubject?.coverPath,
                            paletteCache = paletteCache,
                        )

                    Box(Modifier.fillMaxSize()) {
                        LibraryGrid(
                            uiState = currentState,
                            heroSubjects = heroSubjects,
                            paletteCache = paletteCache,
                            onSeriesTap = onSeriesTap,
                            onComicTap = onComicTap,
                            onSeriesRead = onSeriesRead,
                            onSeriesLongPress = { series, anchor ->
                                actionsSheetSeries = series
                                actionsSheetAnchor = anchor
                            },
                            onSeeAllRecentlyAdded = onSeeAllRecentlyAdded,
                            // Clears the *ground*, not just the hero: the ground draws above the
                            // grid and runs HeroGroundOverhang past the hero's base, so a grid that
                            // only cleared heroHeight had its first item's top 120 dp painted over —
                            // on device that hid the recently-added rail's section header and the
                            // top half of its cover cards, which read as cropped art on a smear.
                            topPadding = heroHeight + HeroGroundOverhang,
                            modifier = Modifier.fillMaxSize(),
                        )

                        actionsSheetSeries?.let { series ->
                            SeriesSheet(
                                seriesId = series.id,
                                onDismiss = { actionsSheetSeries = null },
                                anchor = actionsSheetAnchor,
                                onReadNext = {
                                    onSeriesRead(series.id)
                                    actionsSheetSeries = null
                                },
                                onMatchMetadata = {
                                    onFindMetadata(series.id)
                                    actionsSheetSeries = null
                                },
                            )
                        }

                        actionsSheetComic?.let { cwp ->
                            ComicSheet(
                                comicId = cwp.comic.id,
                                onDismiss = { actionsSheetComic = null },
                                anchor = actionsSheetAnchor,
                                onRead = {
                                    onComicTap(cwp)
                                    actionsSheetComic = null
                                },
                            )
                        }

                        // The ground is a sibling *above* the grid, immediately beneath the hero it
                        // grounds — see HeroGround's own KDoc for why it can't live under the grid.
                        // It crossfades between pages while the pager slides: two different covers
                        // can't share one blurred layer, and a hard swap under a sliding foreground
                        // reads as a flicker rather than a change of subject.
                        Crossfade(
                            targetState = currentSubject?.coverPath,
                            animationSpec = Motion.effects,
                            label = "heroGroundCrossfade",
                            modifier = Modifier.align(Alignment.TopCenter),
                        ) { coverPath ->
                            HeroGround(
                                coverPath = coverPath,
                                seedColor = seedColor,
                                heroHeight = heroHeight,
                            )
                        }

                        if (heroSubjects != null) {
                            HeroCarousel(
                                heroSubjects = heroSubjects,
                                seedColor = seedColor,
                                heroHeight = heroHeight,
                                // A tome opens the reader; a series opens its page, where the
                                // marquee reappears as that series' own hero.
                                onPrimaryClick = { subject ->
                                    when (subject) {
                                        is HeroSubject.Tome -> onComicTap(subject.comic)
                                        is HeroSubject.Collection -> onSeriesTap(subject.series.id)
                                    }
                                },
                                onInfoClick = { subject, anchor ->
                                    actionsSheetAnchor = anchor
                                    when (subject) {
                                        is HeroSubject.Tome -> actionsSheetComic = subject.comic
                                        is HeroSubject.Collection ->
                                            actionsSheetSeries = subject.series
                                    }
                                },
                                onPageChanged = { page -> heroPageIndex = page },
                                modifier =
                                    Modifier
                                        .widthIn(max = MaxContentWidth)
                                        .align(Alignment.TopStart),
                            )
                        }

                        if (manageLibrariesOpen) {
                            ManageLibrariesSheet(
                                libraries = currentState.libraries,
                                libraryStats = currentState.libraryStats,
                                onRemove = onRemoveLibrary,
                                onRescan = onRescanLibrary,
                                onAddLibraryRoot = onAddLibraryRoot,
                                onDismiss = { manageLibrariesOpen = false },
                                anchor = manageLibrariesAnchor,
                            )
                        }
                    }
                }
            }
        }

        // One hoisted top bar for both Empty and Loaded, drawn above the hero/grid. Loading keeps
        // just its spinner (no chrome). Manage-libraries is offered only when a library is loaded.
        if (uiState !is LibraryUiState.Loading) {
            val loaded = uiState as? LibraryUiState.Loaded
            LibraryTopBar(
                searchActive = searchActive,
                searchQuery = loaded?.searchQuery ?: "",
                matchCount = loaded?.takeIf { it.searchQuery.isNotBlank() }?.series?.size,
                onSearchActivate = { searchActive = true },
                onSearchClose = {
                    searchActive = false
                    onSearchQueryChanged("")
                },
                onSearchQuery = onSearchQueryChanged,
                onRescan = onRescan,
                onAddLibraryRoot = onAddLibraryRoot,
                onManageLibraries =
                    loaded?.let {
                        { anchor: ModalAnchor? ->
                            manageLibrariesAnchor = anchor
                            manageLibrariesOpen = true
                        }
                    },
                onOpenSettings = { anchor ->
                    settingsAnchor = anchor
                    settingsOpen = true
                },
                modifier = Modifier.align(Alignment.TopStart),
            )
        }

        if (settingsOpen) {
            SettingsSheet(
                onDismiss = { settingsOpen = false },
                anchor = settingsAnchor,
            )
        }
    }
}

/**
 * Loading's structural stand-in for the hero + grid it's about to become — a dim hero-height block
 * plus a few caption-less card placeholders, so the page's architecture is stable from frame one
 * and the [LibraryUiState.Loaded] crossfade lands into already-reserved space instead of a hard cut
 * (motion-grounding §4.1).
 */
@Composable
private fun LibrarySkeleton() {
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
private fun LibraryGrid(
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

@Preview
@Composable
private fun LibraryScreenContentLoadingPreview() {
    YattaTheme {
        LibraryScreenContent(
            uiState = LibraryUiState.Loading,
            paletteCache = CoverPaletteCache(),
            onSeriesTap = {},
            onComicTap = {},
            onAddLibraryRoot = {},
            onRescan = {},
            onSearchQueryChanged = {},
            onSeeAllRecentlyAdded = {},
        )
    }
}

@Preview
@Composable
private fun LibraryScreenContentEmptyPreview() {
    YattaTheme {
        // LibraryScreenContent reaches requireGlassModalController() (CoverCard's modalAnchor,
        // ComicSheet) during composition, so the preview must mirror the real composition root
        // (YattaNavHost) by wrapping in GlassModalHost — otherwise it throws instead of rendering.
        GlassModalHost {
            LibraryScreenContent(
                uiState = LibraryUiState.Empty,
                paletteCache = CoverPaletteCache(),
                onSeriesTap = {},
                onComicTap = {},
                onAddLibraryRoot = {},
                onRescan = {},
                onSearchQueryChanged = {},
                onSeeAllRecentlyAdded = {},
            )
        }
    }
}

@Preview
@Composable
private fun LibraryScreenContentLoadedPreview() {
    YattaTheme {
        // See LibraryScreenContentEmptyPreview above for why GlassModalHost is required here.
        GlassModalHost {
            LibraryScreenContent(
                uiState = fakeLibraryUiStateLoaded(),
                paletteCache = CoverPaletteCache(),
                onSeriesTap = {},
                onComicTap = {},
                onAddLibraryRoot = {},
                onRescan = {},
                onSearchQueryChanged = {},
                onSeeAllRecentlyAdded = {},
            )
        }
    }
}
