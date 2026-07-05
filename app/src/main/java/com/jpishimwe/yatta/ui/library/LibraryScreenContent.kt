package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DockedSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.ScanState
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.designsystem.CoverCard
import com.jpishimwe.yatta.ui.designsystem.CoverCardMinWidth
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.CoverPrimaryAction
import com.jpishimwe.yatta.ui.designsystem.CoverTitleStyle
import com.jpishimwe.yatta.ui.designsystem.EmptyState
import com.jpishimwe.yatta.ui.designsystem.HeroCarousel
import com.jpishimwe.yatta.ui.designsystem.HeroContent
import com.jpishimwe.yatta.ui.designsystem.HeroCoverBottomOverflow
import com.jpishimwe.yatta.ui.designsystem.HeroKind
import com.jpishimwe.yatta.ui.designsystem.HeroPage
import com.jpishimwe.yatta.ui.designsystem.SectionHeader
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.rememberHeroHeight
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
 * Selects carousel content from the three library lists using the fallback chain:
 * in-progress tomes → recently-added-deduped-to-series → full series list → null.
 */
fun selectHeroContent(
    continueReading: List<ComicWithProgress>,
    recentlyAdded: List<ComicWithProgress>,
    series: List<Series>,
): HeroContent? {
    if (continueReading.isNotEmpty()) {
        return HeroContent(
            pages = continueReading.map { HeroPage.Tome(it) },
            kind = HeroKind.ContinueReading,
        )
    }

    recentlyAdded.map { it.comic.seriesId }.distinct()
    series.associateBy { it.id }
    val recentSeries = selectRecentlyAddedSeries(recentlyAdded, series)
    if (recentSeries.isNotEmpty()) {
        return HeroContent(
            pages = recentSeries.map { HeroPage.SeriesPage(it) },
            kind = HeroKind.RecentlyAdded,
        )
    }

    if (series.isNotEmpty()) {
        return HeroContent(
            pages = series.map { HeroPage.SeriesPage(it) },
            kind = HeroKind.Library,
        )
    }

    return null
}

@OptIn(ExperimentalMaterial3Api::class)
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
    onMarkSeriesRead: (Long) -> Unit = {},
    onMarkSeriesUnread: (Long) -> Unit = {},
    onRemoveLibrary: (Long) -> Unit = {},
) {
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var actionsSheetSeries by remember { mutableStateOf<Series?>(null) }
    var manageLibrariesOpen by rememberSaveable { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        when (uiState) {
            LibraryUiState.Loading ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

            LibraryUiState.Empty -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = Icons.Default.Book,
                        title = stringResource(R.string.library_empty_title),
                        subtitle = stringResource(R.string.library_empty_subtitle),
                    )
                }
                TopOverlay(
                    searchActive = searchActive,
                    searchQuery = "",
                    onSearchActivate = { searchActive = true },
                    onSearchClose = { searchActive = false },
                    onSearchQuery = onSearchQueryChanged,
                    onRescan = onRescan,
                    onAddLibraryRoot = onAddLibraryRoot,
                    onManageLibraries = null,
                    clusterModifier = Modifier.align(Alignment.TopEnd),
                )
            }

            is LibraryUiState.Loaded -> {
                val heroContent =
                    selectHeroContent(
                        uiState.continueReading,
                        uiState.recentlyAdded,
                        uiState.series,
                    )
                val heroHeight = rememberHeroHeight()

                LibraryGrid(
                    uiState = uiState,
                    heroContent = heroContent,
                    paletteCache = paletteCache,
                    onSeriesTap = onSeriesTap,
                    onComicTap = onComicTap,
                    onSeriesRead = onSeriesRead,
                    onSeriesLongPress = { actionsSheetSeries = it },
                    onSeeAllRecentlyAdded = onSeeAllRecentlyAdded,
                    topPadding = heroHeight + HeroCoverBottomOverflow,
                    modifier = Modifier.fillMaxSize(),
                )

                actionsSheetSeries?.let { series ->
                    CoverActionsSheet(
                        title = series.name,
                        items = seriesCoverActions(series),
                        onAction = { action ->
                            when (action) {
                                CoverAction.MarkRead -> onMarkSeriesRead(series.id)
                                CoverAction.MarkUnread -> onMarkSeriesUnread(series.id)
                                else -> Unit
                            }
                        },
                        onDismiss = { actionsSheetSeries = null },
                        infoDetail = { SeriesInfoDetail(series) },
                    )
                }

                if (heroContent != null) {
                    HeroCarousel(
                        heroContent = heroContent,
                        paletteCache = paletteCache,
                        onComicTap = onComicTap,
                        onSeriesTap = onSeriesTap,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(heroHeight)
                                .align(Alignment.TopStart),
                    )
                }

                TopOverlay(
                    searchActive = searchActive,
                    searchQuery = uiState.searchQuery,
                    onSearchActivate = { searchActive = true },
                    onSearchClose = {
                        searchActive = false
                        onSearchQueryChanged("")
                    },
                    onSearchQuery = onSearchQueryChanged,
                    onRescan = onRescan,
                    onAddLibraryRoot = onAddLibraryRoot,
                    onManageLibraries = { manageLibrariesOpen = true },
                    clusterModifier = Modifier.align(Alignment.TopEnd),
                )

                if (manageLibrariesOpen) {
                    ManageLibrariesSheet(
                        libraries = uiState.libraries,
                        onRemove = onRemoveLibrary,
                        onAddLibraryRoot = onAddLibraryRoot,
                        onDismiss = { manageLibrariesOpen = false },
                    )
                }
            }
        }
    }
}

/**
 * The top-level overlay that is either the pinned cluster (search + menu + add) or, when
 * [searchActive] is true, a full-width search bar. They are mutually exclusive — no z-fighting.
 * [clusterModifier] receives alignment from the caller's BoxScope.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopOverlay(
    searchActive: Boolean,
    searchQuery: String,
    onSearchActivate: () -> Unit,
    onSearchClose: () -> Unit,
    onSearchQuery: (String) -> Unit,
    onRescan: () -> Unit,
    onAddLibraryRoot: () -> Unit,
    onManageLibraries: (() -> Unit)?,
    clusterModifier: Modifier = Modifier,
) {
    if (searchActive) {
        DockedSearchBar(
            query = searchQuery,
            onQueryChange = onSearchQuery,
            onSearch = { onSearchClose() },
            active = true,
            onActiveChange = { if (!it) onSearchClose() },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = Spacing.lg),
            placeholder = { Text(stringResource(R.string.library_search_placeholder)) },
            leadingIcon = {
                IconButton(onClick = onSearchClose) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.library_search_close_desc),
                    )
                }
            },
        ) {}
    } else {
        Row(
            modifier =
                clusterModifier
                    .statusBarsPadding()
                    .padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                shadowElevation = 2.dp,
                onClick = onSearchActivate,
            ) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = stringResource(R.string.library_search_icon_desc),
                    modifier = Modifier.padding(Spacing.sm),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (onManageLibraries != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    shadowElevation = 2.dp,
                    onClick = onManageLibraries,
                ) {
                    Icon(
                        Icons.Default.FolderOpen,
                        contentDescription = stringResource(R.string.manage_libraries_icon_desc),
                        modifier = Modifier.padding(Spacing.sm),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                shadowElevation = 2.dp,
                onClick = onRescan,
            ) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.library_rescan_desc),
                    modifier = Modifier.padding(Spacing.sm),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            FloatingActionButton(
                onClick = onAddLibraryRoot,
                shape = YattaShapes.fab,
                containerColor = MaterialTheme.colorScheme.primary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = stringResource(R.string.library_add_folder_desc),
                    tint = MaterialTheme.colorScheme.onPrimary,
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
    heroContent: HeroContent?,
    paletteCache: CoverPaletteCache,
    onSeriesTap: (Long) -> Unit,
    onComicTap: (ComicWithProgress) -> Unit,
    onSeriesRead: (Long) -> Unit,
    onSeriesLongPress: (Series) -> Unit,
    onSeeAllRecentlyAdded: () -> Unit,
    topPadding: Dp,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = CoverCardMinWidth),
        modifier = modifier.fillMaxWidth(),
        contentPadding =
            PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = topPadding,
                bottom = Spacing.xxl,
            ),
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        uiState.scanState?.let { scanState ->
            item(span = { GridItemSpan(maxLineSpan) }) { ScanBanner(scanState) }
        }

        val recentSeries = selectRecentlyAddedSeries(uiState.recentlyAdded, uiState.series).take(15)
        if (uiState.recentlyAdded.isNotEmpty() && heroContent?.kind != HeroKind.RecentlyAdded) {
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
                                CoverCard(
                                    coverPath = series.coverThumbPath,
                                    title = series.name,
                                    titleStyle = CoverTitleStyle.Overlay,
                                    badgeLabel = badgeLabel,
                                    onClick = { onSeriesTap(series.id) },
                                    onLongClick = { onSeriesLongPress(series) },
                                    modifier = Modifier.width(CoverCardMinWidth),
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
                    icon = Icons.Default.Book,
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
                CoverCard(
                    coverPath = series.coverThumbPath,
                    title = series.name,
                    sharedElementKey = "series-cover-${series.id}",
                    badgeLabel = badgeLabel,
                    primaryAction = CoverPrimaryAction.Read(onClick = { onSeriesRead(series.id) }),
                    onClick = { onSeriesTap(series.id) },
                    onLongClick = { onSeriesLongPress(series) },
                )
            }
        }
    }
}

/** The cover-actions sheet's Info row detail for a library series card. */
@Composable
private fun SeriesInfoDetail(series: Series) {
    val statusText =
        when (series.readingStatus) {
            ReadingStatus.Read -> stringResource(R.string.cover_actions_status_read)
            ReadingStatus.InProgress -> stringResource(R.string.cover_actions_status_in_progress)
            ReadingStatus.Unread -> stringResource(R.string.cover_actions_status_unread)
        }
    val countText =
        LocalResources.current.getQuantityString(
            R.plurals.library_volume_count_badge,
            series.comicCount,
            series.comicCount,
        )
    Text(
        text = "$countText · $statusText",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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

@Preview
@Composable
private fun LibraryScreenContentLoadedPreview() {
    YattaTheme {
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
