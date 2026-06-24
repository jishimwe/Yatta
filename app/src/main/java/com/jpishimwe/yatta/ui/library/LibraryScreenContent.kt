package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.DockedSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.designsystem.CoverCard
import com.jpishimwe.yatta.ui.designsystem.CoverRail
import com.jpishimwe.yatta.ui.designsystem.EmptyState
import com.jpishimwe.yatta.ui.designsystem.SectionHeader
import com.jpishimwe.yatta.ui.designsystem.Spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreenContent(
    uiState: LibraryUiState,
    onSeriesTap: (seriesId: Long) -> Unit,
    onComicTap: (ComicWithProgress) -> Unit,
    onAddLibraryRoot: () -> Unit,
    onRescan: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchActive by rememberSaveable { mutableStateOf(false) }
    val searchQuery = (uiState as? LibraryUiState.Loaded)?.searchQuery ?: ""

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Library", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    if (uiState is LibraryUiState.Loaded) {
                        IconButton(onClick = onRescan) {
                            Icon(Icons.Default.Refresh, contentDescription = "Re-scan")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddLibraryRoot) {
                Icon(Icons.Default.Add, contentDescription = "Add library folder")
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            // Scan progress / error banner
            val scanState = (uiState as? LibraryUiState.Loaded)?.scanState
            if (scanState != null) {
                if (scanState.error != null) {
                    Text(
                        text = "Scan failed: ${scanState.error}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                    )
                } else if (scanState.running) {
                    val progress =
                        if (scanState.total >
                            0
                        ) {
                            scanState.done.toFloat() / scanState.total
                        } else {
                            -1f
                        }
                    if (progress < 0) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        text =
                            if (scanState.total >
                                0
                            ) {
                                "Scanning ${scanState.done}/${scanState.total} comics…"
                            } else {
                                "Scanning…"
                            },
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                    )
                }
            }

            when (uiState) {
                LibraryUiState.Loading ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }

                LibraryUiState.Empty ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = Icons.Default.Book,
                            title = "No library yet",
                            subtitle = "Tap + to add your comics folder",
                        )
                    }

                is LibraryUiState.Loaded -> {
                    // Search bar
                    DockedSearchBar(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChanged,
                        onSearch = { searchActive = false },
                        active = searchActive,
                        onActiveChange = { searchActive = it },
                        modifier =
                            Modifier.fillMaxWidth().padding(
                                horizontal = Spacing.lg,
                                vertical = Spacing.sm,
                            ),
                        placeholder = { Text("Search series…") },
                    ) {}

                    LibraryGrid(
                        uiState = uiState,
                        onSeriesTap = onSeriesTap,
                        onComicTap = onComicTap,
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryGrid(
    uiState: LibraryUiState.Loaded,
    onSeriesTap: (Long) -> Unit,
    onComicTap: (ComicWithProgress) -> Unit,
) {
    val windowInfo = currentWindowAdaptiveInfo()
    val columns =
        when (windowInfo.windowSizeClass.windowWidthSizeClass) {
            WindowWidthSizeClass.EXPANDED -> 4
            WindowWidthSizeClass.MEDIUM -> 3
            else -> 2
        }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(bottom = Spacing.xl),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Continue Reading rail — full-width header slot
        if (uiState.continueReading.isNotEmpty()) {
            item(span = { GridItemSpan(columns) }) {
                CoverRail(
                    title = "Continue Reading",
                    items = uiState.continueReading,
                    onItemClick = onComicTap,
                )
            }
        }

        // Recently Added rail — full-width header slot
        if (uiState.recentlyAdded.isNotEmpty()) {
            item(span = { GridItemSpan(columns) }) {
                CoverRail(
                    title = "Recently Added",
                    items = uiState.recentlyAdded,
                    onItemClick = onComicTap,
                )
            }
        }

        // Series section header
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
                SeriesCoverCardItem(series = series, onClick = { onSeriesTap(series.id) })
            }
        }
    }
}

@Composable
private fun SeriesCoverCardItem(
    series: Series,
    onClick: () -> Unit,
) {
    CoverCard(
        coverPath = series.coverThumbPath,
        title = series.name,
        sharedElementKey = "series-cover-${series.id}",
        onClick = onClick,
        modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
    )
}
