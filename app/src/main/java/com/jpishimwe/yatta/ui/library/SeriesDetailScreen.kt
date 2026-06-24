package com.jpishimwe.yatta.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.reader.ComicInput

@Composable
fun SeriesDetailScreen(
    onComicTap: (ComicInput) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SeriesDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SeriesDetailScreenContent(
        uiState = uiState,
        onComicTap = onComicTap,
        onBack = onBack,
        modifier = modifier,
    )
}
