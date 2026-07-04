package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Book
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.CoverCard
import com.jpishimwe.yatta.ui.designsystem.CoverCardMinWidth
import com.jpishimwe.yatta.ui.designsystem.EmptyState
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.YattaTheme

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentlyAddedScreenContent(
    uiState: RecentlyAddedUiState,
    onBack: () -> Unit,
    onSeriesTap: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.library_section_recently_added),
                        style =
                            MaterialTheme.typography.titleMedium.copy(
                                fontFamily = BricolageGrotesque,
                                fontWeight = FontWeight.SemiBold,
                            ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.reader_back),
                        )
                    }
                },
            )
        },
        modifier = modifier,
    ) { paddingValues ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
            contentAlignment = Alignment.Center,
        ) {
            when (uiState) {
                RecentlyAddedUiState.Loading -> {
                    CircularProgressIndicator()
                }

                RecentlyAddedUiState.Empty -> {
                    EmptyState(
                        icon = Icons.Default.Book,
                        title = stringResource(R.string.library_empty_title),
                        subtitle = "",
                    )
                }

                is RecentlyAddedUiState.Loaded -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = CoverCardMinWidth),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding =
                            PaddingValues(
                                start = Spacing.lg,
                                end = Spacing.lg,
                                top = Spacing.xxl,
                                bottom = Spacing.xxl,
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
        }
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
