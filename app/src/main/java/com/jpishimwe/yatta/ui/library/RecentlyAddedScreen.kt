package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.CoverCard
import com.jpishimwe.yatta.ui.designsystem.CoverCardMinWidth
import com.jpishimwe.yatta.ui.designsystem.EmptyState
import com.jpishimwe.yatta.ui.designsystem.GlassBackBar
import com.jpishimwe.yatta.ui.designsystem.Sizing
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@Composable
fun RecentlyAddedScreen(
    onBack: () -> Unit,
    onSeriesTap: (seriesId: Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RecentlyAddedViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    RecentlyAddedScreenContent(
        uiState = uiState,
        onBack = onBack,
        onSeriesTap = onSeriesTap,
        modifier = modifier,
    )
}

@Composable
fun RecentlyAddedScreenContent(
    uiState: RecentlyAddedUiState,
    onBack: () -> Unit,
    onSeriesTap: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hazeState = rememberHazeState()

    Box(modifier = modifier.fillMaxSize()) {
        when (uiState) {
            RecentlyAddedUiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            RecentlyAddedUiState.Empty -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = YattaIcons.Book,
                        title = stringResource(R.string.library_empty_title),
                        subtitle = "",
                    )
                }
            }

            is RecentlyAddedUiState.Loaded -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = CoverCardMinWidth),
                    modifier = Modifier.fillMaxSize().hazeSource(state = hazeState),
                    contentPadding =
                        PaddingValues(
                            start = Spacing.lg,
                            end = Spacing.lg,
                            top =
                                WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
                                    Sizing.chrome + Spacing.lg * 2,
                            bottom =
                                WindowInsets.navigationBars
                                    .asPaddingValues()
                                    .calculateBottomPadding() + Spacing.xxl,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xl),
                ) {
                    this.items(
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
                            badgeLabel = badgeLabel,
                            onClick = { onSeriesTap(series.id) },
                        )
                    }
                }
            }
        }

        GlassBackBar(
            title = stringResource(R.string.library_section_recently_added),
            onBack = onBack,
            hazeState = hazeState,
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(Spacing.lg),
        )
    }
}

@Preview
@Composable
private fun RecentlyAddedScreenContentLoadedPreview() {
    YattaTheme {
        RecentlyAddedScreenContent(
            uiState = RecentlyAddedUiState.Loaded(series = List(6) { fakeSeries(it) }),
            onBack = {},
            onSeriesTap = {},
        )
    }
}
