package com.jpishimwe.yatta.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.metadata.MetadataMatchSheetContent
import com.jpishimwe.yatta.ui.metadata.rememberMatchMode

/**
 * Takes [seriesId] directly rather than only through its ViewModel's `SavedStateHandle`: its search
 * sheet hosts an assisted-injected ViewModel keyed on it, and "find metadata" is no longer a
 * destination this screen navigates to. The comic long-press's combined sheet (`ComicSheet`) is
 * opened by `SeriesDetailGrid` itself now, not threaded through here (D2).
 */
@Composable
fun SeriesDetailScreen(
    seriesId: Long,
    onComicTap: (ComicWithProgress) -> Unit,
    onComicGridTap: (ComicWithProgress) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SeriesDetailViewModel = hiltViewModel(),
    /** See [SeriesDetailGrid]'s parameter of the same name (task 2, completed-latch fix). */
    onReadAgain: (ComicWithProgress) -> Unit = {},
    /** Opens already in the "Find metadata" flow — the library grid's "Match metadata…" row hoists
     * its trigger through nav rather than this screen's own FAB (task 16, polish-18). */
    startWithMatch: Boolean = false,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var findMetadata by remember { mutableStateOf(startWithMatch) }
    var findMetadataAnchor by remember { mutableStateOf<ModalAnchor?>(null) }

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
        onReadAgain = onReadAgain,
        onBack = onBack,
        paletteCache = viewModel.paletteCache,
        match = match,
        onFindMetadata = { anchor ->
            findMetadataAnchor = anchor
            findMetadata = true
        },
        onRescanLibrary = viewModel::rescanLibrary,
        modifier = modifier,
    )

    match?.search?.let { search ->
        MetadataMatchSheetContent(
            uiState = search,
            localSeries = (uiState as? SeriesDetailUiState.Loaded)?.series,
            onEvent = match.onEvent,
            onDismiss = match.onExit,
            anchor = findMetadataAnchor,
        )
    }
}
