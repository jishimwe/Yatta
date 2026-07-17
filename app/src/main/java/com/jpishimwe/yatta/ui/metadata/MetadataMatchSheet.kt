package com.jpishimwe.yatta.ui.metadata

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.ui.designsystem.rememberScopedViewModelStoreOwner

/**
 * A [MetadataMatchSheetContent] with its own [MetadataMatchViewModel] — opened inline from
 * `SeriesDetailScreen` ("Find metadata") rather than pushed as a nav destination, matching
 * [MetadataEditSheet].
 *
 * The ViewModel is assisted-injected on [seriesId] and lives in a [rememberScopedViewModelStoreOwner]
 * -scoped store, so every open starts a fresh search instead of resurrecting the last one's results —
 * and, more to the point, so `init`'s auto-search fires when the user asks for it rather than on
 * every visit to series detail.
 */
@Composable
fun MetadataMatchSheet(
    seriesId: Long,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val owner = rememberScopedViewModelStoreOwner(seriesId)
    val viewModel =
        hiltViewModel<MetadataMatchViewModel, MetadataMatchViewModel.Factory>(
            viewModelStoreOwner = owner,
            creationCallback = { factory -> factory.create(seriesId) },
        )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Write-back runs in MetadataWriteWorker; close the sheet and let series detail's existing
    // progress banner take over — it is already on screen behind the scrim.
    LaunchedEffect(viewModel) {
        viewModel.matchCommitted.collect { onDismiss() }
    }

    MetadataMatchSheetContent(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onDismiss = onDismiss,
        modifier = modifier,
    )
}
