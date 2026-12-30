package com.jpishimwe.yatta.ui.comic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.YattaBottomSheet
import com.jpishimwe.yatta.ui.designsystem.rememberCoverSeedColor
import com.jpishimwe.yatta.ui.designsystem.rememberScopedViewModelStoreOwner

/**
 * The combined comic sheet (D2) — evolved from `MetadataEditSheet`, which it replaces. Opened
 * inline from a comic's long-press (`SeriesDetailScreen`) or the reader's "Comic info…" (stage 6),
 * never pushed as a nav destination — matching `CoverActionsSheet`/`SettingsSheet`. The
 * ViewModel is assisted-injected on [comicId] and lives in a
 * [rememberScopedViewModelStoreOwner]-scoped store so every open gets a fresh instance.
 *
 * [anchor] is the pressed cover's (or reader row's) bounds, captured by the caller at open time —
 * see [com.jpishimwe.yatta.ui.designsystem.modalAnchor] (anchored-modals plan, Stage 4).
 */
@Composable
fun ComicSheet(
    comicId: Long,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
    /** Null from the reader's own "Comic info…" entry point (task 4, polish-18) — see
     * [ComicSheetContent]'s parameter of the same name. */
    onRead: (() -> Unit)? = null,
    /** See [ComicSheetContent]'s parameter of the same name (modal-grammar plan Stage 4). */
    onMatchMetadata: ((seriesId: Long) -> Unit)? = null,
    /** See [ComicSheetContent]'s parameter of the same name. */
    onOpenSeries: ((seriesId: Long) -> Unit)? = null,
) {
    val owner = rememberScopedViewModelStoreOwner(comicId)
    val viewModel =
        hiltViewModel<ComicSheetViewModel, ComicSheetViewModel.Factory>(
            viewModelStoreOwner = owner,
            creationCallback = { factory -> factory.create(comicId) },
        )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val seedColor =
        when (val state = uiState) {
            is ComicSheetUiState.Loaded ->
                rememberCoverSeedColor(
                    state.cwp.comic.coverThumbPath,
                    viewModel.paletteCache,
                )
            else -> Color.Transparent
        }

    YattaBottomSheet(
        onDismiss = onDismiss,
        modifier = modifier,
        seedColor = if (seedColor != Color.Transparent) seedColor else null,
        anchor = anchor,
    ) {
        ComicSheetContent(
            uiState = uiState,
            onEvent = viewModel::onEvent,
            onDismiss = onDismiss,
            paletteCache = viewModel.paletteCache,
            onRead = onRead,
            onMatchMetadata = onMatchMetadata,
            onOpenSeries = onOpenSeries,
        )
    }
}
