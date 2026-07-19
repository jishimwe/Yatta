package com.jpishimwe.yatta.ui.library

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Library screen entry point. Holds the SAF tree-picker launcher (Context-bound, stays in the
 * composable, never in the ViewModel) and delegates all state + rendering to [LibraryScreenContent].
 */
@Composable
fun LibraryScreen(
    onSeriesTap: (seriesId: Long) -> Unit,
    onComicTap: (com.jpishimwe.yatta.model.ComicWithProgress) -> Unit,
    onSeeAllRecentlyAdded: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
    /** Navigation is the caller's concern (task 16, polish-18) — a series long-pressed from the
     * library grid opens series detail already in the "Find metadata" flow. */
    onFindMetadata: (seriesId: Long) -> Unit = onSeriesTap,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(viewModel.openComic) {
        viewModel.openComic.collect { comic ->
            onComicTap(comic)
        }
    }

    val treePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                // ACTION_OPEN_DOCUMENT_TREE grants read+write; persist both so a later metadata
                // write-back (CbzMetadataWriter) can open the document for writing without a re-pick.
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                val displayName =
                    uri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')
                        ?: uri.toString()
                viewModel.onAddLibraryRoot(uri.toString(), displayName)
            }
        }

    LibraryScreenContent(
        uiState = uiState,
        paletteCache = viewModel.paletteCache,
        onSeriesTap = onSeriesTap,
        onComicTap = onComicTap,
        onSeriesRead = viewModel::onSeriesRead,
        onMarkSeriesRead = viewModel::markSeriesRead,
        onMarkSeriesUnread = viewModel::markSeriesUnread,
        onRemoveLibrary = viewModel::onRemoveLibrary,
        onAddLibraryRoot = { treePicker.launch(null) },
        onRescan = viewModel::onStartScan,
        onSearchQueryChanged = viewModel::onSearchQueryChanged,
        onSeeAllRecentlyAdded = onSeeAllRecentlyAdded,
        onFindMetadata = onFindMetadata,
        onRescanSeries = viewModel::rescanSeries,
        onRescanLibrary = viewModel::rescanLibrary,
        modifier = modifier,
    )
}
