package com.jpishimwe.yatta.ui.comic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.ui.designsystem.YattaBottomSheet
import com.jpishimwe.yatta.ui.designsystem.rememberScopedViewModelStoreOwner

/**
 * The combined comic sheet (D2) — evolved from `MetadataEditSheet`, which it replaces. Opened
 * inline from a comic's long-press (`SeriesDetailScreen`) or the reader's "Comic info…" (stage 6),
 * never pushed as a nav destination — matching `CoverActionsSheet`/`ManageLibrariesSheet`. The
 * ViewModel is assisted-injected on [comicId] and lives in a
 * [rememberScopedViewModelStoreOwner]-scoped store so every open gets a fresh instance.
 */
@Composable
fun ComicSheet(
    comicId: Long,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val owner = rememberScopedViewModelStoreOwner(comicId)
    val viewModel =
        hiltViewModel<ComicSheetViewModel, ComicSheetViewModel.Factory>(
            viewModelStoreOwner = owner,
            creationCallback = { factory -> factory.create(comicId) },
        )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    YattaBottomSheet(onDismiss = onDismiss, modifier = modifier) {
        ComicSheetContent(
            uiState = uiState,
            onEvent = viewModel::onEvent,
            onDismiss = onDismiss,
            paletteCache = viewModel.paletteCache,
        )
    }
}
