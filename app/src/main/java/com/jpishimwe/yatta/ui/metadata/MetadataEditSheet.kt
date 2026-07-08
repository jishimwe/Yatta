package com.jpishimwe.yatta.ui.metadata

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.ui.designsystem.rememberScopedViewModelStoreOwner

/**
 * A [com.jpishimwe.yatta.ui.metadata.MetadataEditSheetContent] with its own [MetadataEditViewModel]
 * — opened inline from `SeriesDetailScreen` (cover long-press → Edit metadata) rather than pushed
 * as a nav destination, matching `CoverActionsSheet` / `ManageLibrariesSheet`. The ViewModel is
 * assisted-injected on [comicId] and lives in a [rememberScopedViewModelStoreOwner]-scoped store
 * so every open of this sheet — even for the same comic later in the same screen visit — gets a
 * fresh instance instead of a stale, already-`saved` one.
 */
@Composable
fun MetadataEditSheet(
    comicId: Long,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val owner = rememberScopedViewModelStoreOwner(comicId)
    val viewModel =
        hiltViewModel<MetadataEditViewModel, MetadataEditViewModel.Factory>(
            viewModelStoreOwner = owner,
            creationCallback = { factory -> factory.create(comicId) },
        )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState) {
        val state = uiState
        if (state is MetadataEditUiState.Loaded && state.saved) {
            onDismiss()
        }
    }

    MetadataEditSheetContent(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onDismiss = onDismiss,
        modifier = modifier,
    )
}
