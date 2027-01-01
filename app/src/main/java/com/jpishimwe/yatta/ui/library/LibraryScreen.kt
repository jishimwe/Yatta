package com.jpishimwe.yatta.ui.library

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.BuildConfig
import com.jpishimwe.yatta.data.scan.SafPermissions
import com.jpishimwe.yatta.model.Library

/**
 * Library screen entry point. Holds the SAF tree-picker launcher (Context-bound, stays in the
 * composable, never in the ViewModel) and delegates all state + rendering to [LibraryScreenContent].
 */
@Composable
fun LibraryScreen(
    onSeriesTap: (seriesId: Long) -> Unit,
    onComicTap: (com.jpishimwe.yatta.model.ComicWithProgress) -> Unit,
    onSeeAllRecentlyAdded: () -> Unit,
    /** A real nav destination (settings-about-plan) — no default, unlike [onFindMetadata] below,
     * since a real nav destination should never silently no-op. */
    onOpenLicenses: () -> Unit,
    /** A real nav destination (crash-visibility-plan) — no default, same reasoning as
     * [onOpenLicenses] above. */
    onOpenCrashLogs: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
    /** Navigation is the caller's concern (task 16, polish-18) — a series long-pressed from the
     * library grid opens series detail already in the "Find metadata" flow. */
    onFindMetadata: (seriesId: Long) -> Unit = onSeriesTap,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val relinkError by viewModel.relinkError.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val currentOnComicTap by rememberUpdatedState(onComicTap)
    LaunchedEffect(viewModel.openComic) {
        viewModel.openComic.collect { comic ->
            currentOnComicTap(comic)
        }
    }

    // Which root the re-link picker is currently resolving. Held here rather than passed through
    // the launcher because ActivityResultContracts carry no caller-supplied payload.
    var relinkTarget by remember { mutableStateOf<Library?>(null) }

    val relinkPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            val target = relinkTarget
            relinkTarget = null
            if (uri != null && target != null) {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                val displayName =
                    uri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')
                        ?: target.displayName
                viewModel.onRelinkLibrary(target.id, uri.toString(), displayName)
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
        onRemoveLibrary = viewModel::onRemoveLibrary,
        onAddLibraryRoot = { treePicker.launch(null) },
        onRescan = viewModel::onStartScan,
        onSearchQueryChanged = viewModel::onSearchQueryChanged,
        onSeeAllRecentlyAdded = onSeeAllRecentlyAdded,
        onOpenLicenses = onOpenLicenses,
        onOpenCrashLogs = onOpenCrashLogs,
        onFindMetadata = onFindMetadata,
        onRescanLibrary = viewModel::rescanLibrary,
        onRelinkLibrary = { library ->
            relinkTarget = library
            // Open the picker at the old location so re-picking the same folder — the case where
            // everything reattaches byte-for-byte — is the shortest path.
            relinkPicker.launch(library.rootUri.toUri())
        },
        relinkError = relinkError,
        onDebugDropGrant =
            if (BuildConfig.DEBUG) {
                { library ->
                    SafPermissions.releasePersistedGrants(
                        context.contentResolver,
                        library.rootUri.toUri(),
                    )
                    viewModel.onLibraryGrantChanged()
                }
            } else {
                null
            },
        modifier = modifier,
    )
}
