package com.jpishimwe.yatta.ui.library

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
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
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val treePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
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
        onAddLibraryRoot = { treePicker.launch(null) },
        onRescan = viewModel::onStartScan,
        onSearchQueryChanged = viewModel::onSearchQueryChanged,
        modifier = modifier,
    )
}
