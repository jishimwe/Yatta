package com.jpishimwe.yatta.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.ui.metadata.MetadataEditSheet

@Composable
fun SeriesDetailScreen(
    onComicTap: (ComicWithProgress) -> Unit,
    onComicGridTap: (ComicWithProgress) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SeriesDetailViewModel = hiltViewModel(),
    onFindMetadata: (() -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var editMetadataComicId by remember { mutableStateOf<Long?>(null) }

    SeriesDetailScreenContent(
        uiState = uiState,
        onComicTap = onComicTap,
        onComicGridTap = onComicGridTap,
        onBack = onBack,
        paletteCache = viewModel.paletteCache,
        onConvertToCbz = viewModel::startConvert,
        onFindMetadata = onFindMetadata,
        onEditMetadata = { cwp -> editMetadataComicId = cwp.comic.id },
        onMarkComicRead = viewModel::markComicRead,
        onMarkComicUnread = viewModel::markComicUnread,
        onSetAsSeriesCover = viewModel::setAsSeriesCover,
        modifier = modifier,
    )

    editMetadataComicId?.let { id ->
        MetadataEditSheet(comicId = id, onDismiss = { editMetadataComicId = null })
    }
}
