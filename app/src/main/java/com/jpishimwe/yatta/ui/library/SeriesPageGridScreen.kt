package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassCircle
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassPill
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.reader.PageThumbnailGrid
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.io.File

@Composable
fun SeriesPageGridScreen(
    onBack: () -> Unit,
    onNavigateToReader: (Comic, Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SeriesPageGridViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SeriesPageGridScreenContent(
        uiState = uiState,
        thumbnailFile = viewModel::thumbnailFile,
        onBack = onBack,
        onPageTap = onNavigateToReader,
        modifier = modifier,
    )
}

@Composable
fun SeriesPageGridScreenContent(
    uiState: SeriesPageGridUiState,
    thumbnailFile: suspend (Int) -> File?,
    onBack: () -> Unit,
    onPageTap: (Comic, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hazeState = rememberHazeState()
    val title =
        when (uiState) {
            is SeriesPageGridUiState.Loaded -> {
                val comic = uiState.comic
                if (comic.title != null) {
                    comic.title
                } else if (comic.seriesName != null && comic.issueNumber != null) {
                    "${comic.seriesName} #${comic.issueNumber}"
                } else {
                    stringResource(R.string.reader_page_grid_title)
                }
            }
            else -> stringResource(R.string.reader_page_grid_title)
        }

    Box(
        modifier = modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        when (uiState) {
            is SeriesPageGridUiState.Loading -> {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            is SeriesPageGridUiState.Error -> {
                Text(
                    text = stringResource(R.string.reader_error_open_failed),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            is SeriesPageGridUiState.Loaded -> {
                PageThumbnailGrid(
                    pageCount = uiState.comic.pageCount,
                    currentPage = uiState.currentPage,
                    thumbnailFile = thumbnailFile,
                    comicKey = uiState.comic.comicHash,
                    seedColor = uiState.seedColor,
                    onSeekTo = { page ->
                        onPageTap(uiState.comic, page)
                    },
                    modifier = Modifier.fillMaxSize().hazeSource(state = hazeState),
                )
            }
        }

        Row(
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingGlassCircle(onClick = onBack, hazeState = hazeState) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.reader_back),
                )
            }
            FloatingGlassPill(hazeState = hazeState) {
                Text(
                    text = title,
                    style =
                        MaterialTheme.typography.labelLarge.copy(
                            fontFamily = BricolageGrotesque,
                            fontWeight = FontWeight.SemiBold,
                        ),
                )
            }
        }
    }
}
