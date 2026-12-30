package com.jpishimwe.yatta.ui.series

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
 * The series sheet (modal-grammar plan Stage 5, Option B) — the series' long-press promoted to a
 * real sheet, retiring `CoverActionsSheet`'s series case and `SeriesInfoDetail`. Opened inline from
 * the library grid's long-press, never pushed as a nav destination — matching `ComicSheet`. The
 * ViewModel is assisted-injected on [seriesId] and lives in a
 * [rememberScopedViewModelStoreOwner]-scoped store so every open gets a fresh instance.
 *
 * View mode only — see [SeriesSheetUiState]'s doc for why edit is out of scope here.
 *
 * [anchor] is the pressed card's bounds, captured by the caller at open time — see
 * [com.jpishimwe.yatta.ui.designsystem.modalAnchor].
 */
@Composable
fun SeriesSheet(
    seriesId: Long,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
    /** Resolves and opens this series' next read target — caller navigation, like `ComicSheet`'s
     * `onRead` (the sheet has no ViewModel-level notion of "which volume is next"; the library
     * grid's own `LibraryViewModel.onSeriesRead`/`selectReadTarget` already does). */
    onReadNext: (() -> Unit)? = null,
    /** Opens this series' "Find metadata" flow — caller navigation, like `onReadNext`. */
    onMatchMetadata: (() -> Unit)? = null,
) {
    val owner = rememberScopedViewModelStoreOwner(seriesId)
    val viewModel =
        hiltViewModel<SeriesSheetViewModel, SeriesSheetViewModel.Factory>(
            viewModelStoreOwner = owner,
            creationCallback = { factory -> factory.create(seriesId) },
        )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val seedColor =
        when (val state = uiState) {
            is SeriesSheetUiState.Loaded ->
                rememberCoverSeedColor(state.series.coverThumbPath, viewModel.paletteCache)
            else -> Color.Transparent
        }

    YattaBottomSheet(
        onDismiss = onDismiss,
        modifier = modifier,
        seedColor = if (seedColor != Color.Transparent) seedColor else null,
        anchor = anchor,
    ) {
        SeriesSheetContent(
            uiState = uiState,
            onEvent = viewModel::onEvent,
            onDismiss = onDismiss,
            paletteCache = viewModel.paletteCache,
            onReadNext = onReadNext,
            onMatchMetadata = onMatchMetadata,
        )
    }
}
