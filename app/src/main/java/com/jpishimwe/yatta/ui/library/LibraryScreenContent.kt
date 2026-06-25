package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DockedSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.window.core.layout.WindowWidthSizeClass
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.ScanState
import com.jpishimwe.yatta.ui.designsystem.CoverCard
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.CoverRail
import com.jpishimwe.yatta.ui.designsystem.EmptyState
import com.jpishimwe.yatta.ui.designsystem.HeroSpotlight
import com.jpishimwe.yatta.ui.designsystem.SectionHeader
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.rememberCoverSeedColor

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
    modifier: Modifier = Modifier,
) {
    var searchActive by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(onClick = onAddLibraryRoot) {
                Icon(Icons.Default.Add, contentDescription = "Add library folder")
            }
        },
    ) { innerPadding ->
        when (uiState) {
            LibraryUiState.Loading ->
                Box(
                    Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }

            LibraryUiState.Empty ->
                Box(
                    Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        icon = Icons.Default.Book,
                        title = "No library yet",
                        subtitle = "Tap + to add your comics folder",
                    )
                }

            is LibraryUiState.Loaded ->
                Column(Modifier.fillMaxSize().padding(innerPadding)) {
                    Masthead(
                        onToggleSearch = { searchActive = !searchActive },
                        onRescan = onRescan,
                    )

                    if (searchActive || uiState.searchQuery.isNotBlank()) {
                        DockedSearchBar(
                            query = uiState.searchQuery,
                            onQueryChange = onSearchQueryChanged,
                            onSearch = { searchActive = false },
                            active = searchActive,
                            onActiveChange = { searchActive = it },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                            placeholder = { Text("Search series…") },
                        ) {}
                    }

                    uiState.scanState?.let { ScanBanner(it) }

                    LibraryGrid(
                        uiState = uiState,
                        paletteCache = paletteCache,
                        onSeriesTap = onSeriesTap,
                        onComicTap = onComicTap,
                        modifier = Modifier.weight(1f),
                    )
                }
        }
    }
}

@Composable
private fun Masthead(
    onToggleSearch: () -> Unit,
    onRescan: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Library",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Row {
            IconButton(onClick = onToggleSearch) {
                Icon(Icons.Default.Search, contentDescription = "Search")
            }
            IconButton(onClick = onRescan) {
                Icon(Icons.Default.Refresh, contentDescription = "Re-scan")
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
                text = "Scan failed: ${scanState.error}",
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
                        "Scanning ${scanState.done}/${scanState.total} comics…"
                    } else {
                        "Scanning…"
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
    paletteCache: CoverPaletteCache,
    onSeriesTap: (Long) -> Unit,
    onComicTap: (ComicWithProgress) -> Unit,
    modifier: Modifier = Modifier,
) {
    val windowInfo = currentWindowAdaptiveInfo()
    val columns =
        when (windowInfo.windowSizeClass.windowWidthSizeClass) {
            WindowWidthSizeClass.EXPANDED -> 6
            WindowWidthSizeClass.MEDIUM -> 4
            else -> 3
        }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier.fillMaxWidth(),
        contentPadding =
            PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = Spacing.sm,
                bottom = Spacing.xxl,
            ),
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        // Hero spotlight — the most-recent in-progress comic
        val hero = uiState.continueReading.firstOrNull()
        if (hero != null) {
            item(span = { GridItemSpan(columns) }) {
                val seed = rememberCoverSeedColor(hero.comic.coverThumbPath, paletteCache)
                HeroSpotlight(item = hero, seedColor = seed, onResume = onComicTap)
            }
            val moreContinue = uiState.continueReading.drop(1)
            if (moreContinue.isNotEmpty()) {
                item(span = { GridItemSpan(columns) }) {
                    CoverRail(
                        title = "Continue reading",
                        items = moreContinue,
                        onItemClick = onComicTap,
                    )
                }
            }
        }

        // Recently added rail
        if (uiState.recentlyAdded.isNotEmpty()) {
            item(span = { GridItemSpan(columns) }) {
                CoverRail(
                    title = "Recently added",
                    items = uiState.recentlyAdded,
                    onItemClick = onComicTap,
                )
            }
        }

        // Series section
        item(span = { GridItemSpan(columns) }) {
            SectionHeader(title = "Series")
        }

        if (uiState.series.isEmpty()) {
            item(span = { GridItemSpan(columns) }) {
                EmptyState(
                    icon = Icons.Default.Book,
                    title = "No series found",
                    subtitle =
                        if (uiState.searchQuery.isNotBlank()) {
                            "Try a different search"
                        } else {
                            "Scan your library to find comics"
                        },
                )
            }
        } else {
            items(
                items = uiState.series,
                key = { it.id },
                contentType = { "series_card" },
            ) { series ->
                CoverCard(
                    coverPath = series.coverThumbPath,
                    title = series.name,
                    sharedElementKey = "series-cover-${series.id}",
                    onClick = { onSeriesTap(series.id) },
                )
            }
        }
    }
}
