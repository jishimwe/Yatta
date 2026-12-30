package com.jpishimwe.yatta.ui.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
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
    onCoverOverlayFinished: () -> Unit = {},
    /** See [ReaderScreenContent]'s parameters of the same name (modal-grammar plan Stage 4). */
    onOpenSeries: ((seriesId: Long) -> Unit)? = null,
    onMatchMetadata: ((seriesId: Long) -> Unit)? = null,
) {
    // The reader overlay is a sibling of the NavHost, not a destination inside it, so there is no
    // NavBackStackEntry to own its ViewModel — `hiltViewModel()` resolves to the Activity, and one
    // ReaderViewModel therefore outlives every open/close for the whole process. Its `uiState`
    // still holds the *previous* comic's Loaded when this composable first runs for a new one, and
    // composition happens before effects: without this latch the reader paints the last comic read
    // for a frame, handing that comic's page count and current page to the pagers below.
    //
    // The latch is per-input and only covers the window before Open is dispatched — after that the
    // ViewModel is authoritative, which is what keeps in-place volume switches (boundary over-pull
    // changes the open comic without `input` ever changing) working.
    var opened by remember(input, startPage) { mutableStateOf(false) }
    LaunchedEffect(input, startPage) {
        viewModel.onEvent(ReaderEvent.Open(input, startPage))
        opened = true
    }

    val publishedState by viewModel.uiState.collectAsStateWithLifecycle()
    val state = if (opened) publishedState else ReaderUiState.Loading()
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
        onCoverOverlayFinished = onCoverOverlayFinished,
        getPageFile = viewModel::pageFileForShare,
        seedColor = clampedColor,
        onOpenSeries = onOpenSeries,
        onMatchMetadata = onMatchMetadata,
        sharpenShader = viewModel.sharpenShader.runtimeShader,
    )
}
