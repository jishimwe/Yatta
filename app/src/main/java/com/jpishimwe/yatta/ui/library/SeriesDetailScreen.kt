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
import com.jpishimwe.yatta.ui.metadata.MetadataMatchSheetContent
import com.jpishimwe.yatta.ui.metadata.rememberMatchMode

/**
 * Takes [seriesId] directly rather than only through its ViewModel's `SavedStateHandle`: both of its
 * sheets host an assisted-injected ViewModel keyed on it, and "find metadata" is no longer a
 * destination this screen navigates to.
 */
@Composable
fun SeriesDetailScreen(
    seriesId: Long,
    onComicTap: (ComicWithProgress) -> Unit,
    onComicGridTap: (ComicWithProgress) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SeriesDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var editMetadataComicId by remember { mutableStateOf<Long?>(null) }
    var findMetadata by remember { mutableStateOf(false) }

    // Hoisted here because the flow is two surfaces over one ViewModel: the search sheet below, and
    // match mode on the grid inside the content. Neither can own it.
    val match =
        rememberMatchMode(
            seriesId = seriesId,
            active = findMetadata,
            onExit = { findMetadata = false },
        )

    SeriesDetailScreenContent(
        uiState = uiState,
        onComicTap = onComicTap,
        onComicGridTap = onComicGridTap,
        onBack = onBack,
        paletteCache = viewModel.paletteCache,
        match = match,
        onConvertToCbz = viewModel::startConvert,
        onFindMetadata = { findMetadata = true },
        onEditMetadata = { cwp -> editMetadataComicId = cwp.comic.id },
        onMarkComicRead = viewModel::markComicRead,
        onMarkComicUnread = viewModel::markComicUnread,
        onSetAsSeriesCover = viewModel::setAsSeriesCover,
        modifier = modifier,
    )

    editMetadataComicId?.let { id ->
        MetadataEditSheet(comicId = id, onDismiss = { editMetadataComicId = null })
    }

    match?.search?.let { search ->
        MetadataMatchSheetContent(
            uiState = search,
            onEvent = match.onEvent,
            onDismiss = match.onExit,
        )
    }
}
