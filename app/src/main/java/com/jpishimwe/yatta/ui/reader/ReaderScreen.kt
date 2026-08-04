package com.jpishimwe.yatta.ui.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.ui.designsystem.clampSeed
import com.jpishimwe.yatta.ui.designsystem.rememberCoverSeedColor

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
    startPage: Int? = null,
    viewModel: ReaderViewModel = hiltViewModel(),
    /** See [ReaderScreenContent]'s parameters of the same name (modal-grammar plan Stage 4). */
    onOpenSeries: ((seriesId: Long) -> Unit)? = null,
    onMatchMetadata: ((seriesId: Long) -> Unit)? = null,
) {
    LaunchedEffect(input, startPage) {
        viewModel.onEvent(ReaderEvent.Open(input, startPage))
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val spreadLayout by viewModel.spreadLayout.collectAsStateWithLifecycle()
    val seedColor = rememberCoverSeedColor(coverThumbPath, viewModel.paletteCache)
    val clampedColor = remember(seedColor) { clampSeed(seedColor) }

    ReaderScreenContent(
        state = state,
        onEvent = viewModel::onEvent,
        loadPage = viewModel::loadPage,
        loadCropBounds = viewModel::cropBounds,
        loadSpread = viewModel::loadSpread,
        thumbnailFile = viewModel::thumbnailFile,
        onBack = onBack,
        modifier = modifier,
        spreadLayout = spreadLayout,
        coverThumbPath = coverThumbPath,
        sharedElementKey = if (comicHash != null) "comic-cover-$comicHash" else null,
        getPageFile = viewModel::pageFileForShare,
        seedColor = clampedColor,
        onOpenSeries = onOpenSeries,
        onMatchMetadata = onMatchMetadata,
        sharpenShader = viewModel.sharpenShader.runtimeShader,
    )
}
