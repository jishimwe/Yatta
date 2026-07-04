package com.jpishimwe.yatta.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.model.ComicWithProgress

@Composable
fun SeriesDetailScreen(
    onComicTap: (ComicWithProgress) -> Unit,
    onComicGridTap: (ComicWithProgress) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SeriesDetailViewModel = hiltViewModel(),
    onFindMetadata: (() -> Unit)? = null,
    onEditMetadata: ((ComicWithProgress) -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SeriesDetailScreenContent(
        uiState = uiState,
        onComicTap = onComicTap,
        onComicGridTap = onComicGridTap,
        onBack = onBack,
        paletteCache = viewModel.paletteCache,
        onConvertToCbz = viewModel::startConvert,
        onFindMetadata = onFindMetadata,
        onEditMetadata = onEditMetadata,
        onMarkComicRead = viewModel::markComicRead,
        onMarkComicUnread = viewModel::markComicUnread,
        onSetAsSeriesCover = viewModel::setAsSeriesCover,
        modifier = modifier,
    )
}
