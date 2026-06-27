package com.jpishimwe.yatta.ui.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.reader.ComicInput

/**
 * Stateful reader entry. [coverThumbPath] and [comicHash] are optional: when present they provide
 * the static cover overlay used as the shared-element landing surface during the enter transition.
 */
@Composable
fun ReaderScreen(
    input: ComicInput,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    coverThumbPath: String? = null,
    comicHash: String? = null,
    viewModel: ReaderViewModel = hiltViewModel(),
) {
    LaunchedEffect(input) {
        viewModel.onEvent(ReaderEvent.Open(input))
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val spreadLayout by viewModel.spreadLayout.collectAsStateWithLifecycle()

    ReaderScreenContent(
        state = state,
        onEvent = viewModel::onEvent,
        loadPage = viewModel::loadPage,
        loadSpread = viewModel::loadSpread,
        thumbnailFile = viewModel::thumbnailFile,
        onBack = onBack,
        modifier = modifier,
        spreadLayout = spreadLayout,
        coverThumbPath = coverThumbPath,
        sharedElementKey = if (comicHash != null) "comic-cover-$comicHash" else null,
        getPageFile = viewModel::pageFileForShare,
    )
}
