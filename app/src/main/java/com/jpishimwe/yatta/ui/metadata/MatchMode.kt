package com.jpishimwe.yatta.ui.metadata

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.ui.designsystem.rememberScopedViewModelStoreOwner

/**
 * The match flow's state and event sink, hoisted out of any one surface.
 *
 * The flow is two surfaces over the *same* ViewModel — a search sheet, then a mode on the series
 * grid behind it — so neither can own it. This holder is what `SeriesDetailScreen` passes to both.
 */
@Stable
class MatchMode(
    val state: MetadataMatchUiState,
    val onEvent: (MetadataMatchEvent) -> Unit,
    val onExit: () -> Unit,
) {
    /** Non-null exactly while the grid should be in match mode. */
    val review: MetadataMatchUiState.Review? get() = state as? MetadataMatchUiState.Review

    /** Non-null exactly while the search sheet should be open. */
    val search: MetadataMatchUiState.Search? get() = state as? MetadataMatchUiState.Search
}

/**
 * Creates the match flow's ViewModel while [active], and nothing at all when not.
 *
 * The conditional is the point: `MetadataMatchViewModel.init` fires a network search, so a VM
 * created eagerly would hit MangaDex on every visit to series detail. Returning early leaves no
 * ViewModel, no store owner, and no search until the user asks for one.
 *
 * The [rememberScopedViewModelStoreOwner] scope also means each open starts clean rather than
 * resurrecting the previous match's results — the same reason [MetadataEditSheet] uses it.
 */
@Composable
fun rememberMatchMode(
    seriesId: Long,
    active: Boolean,
    onExit: () -> Unit,
): MatchMode? {
    if (!active) return null

    val owner = rememberScopedViewModelStoreOwner(seriesId)
    val viewModel =
        hiltViewModel<MetadataMatchViewModel, MetadataMatchViewModel.Factory>(
            viewModelStoreOwner = owner,
            creationCallback = { factory -> factory.create(seriesId) },
        )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val currentOnExit by rememberUpdatedState(onExit)
    // Write-back runs in MetadataWriteWorker; leave match mode and let series detail's existing
    // progress banner take over — it is already on screen underneath.
    LaunchedEffect(viewModel) {
        viewModel.matchCommitted.collect { currentOnExit() }
    }

    return MatchMode(state = state, onEvent = viewModel::onEvent, onExit = onExit)
}
