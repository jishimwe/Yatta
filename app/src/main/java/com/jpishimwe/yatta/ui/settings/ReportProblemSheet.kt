package com.jpishimwe.yatta.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.model.ReportContext
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.rememberScopedViewModelStoreOwner

/**
 * The user-initiated bug-report sheet (crash-visibility-plan Layer 7, #41) — two fields over an
 * auto-captured, read-only context block, with two exits (Share / Open on GitHub). Opened from
 * either the reader's `PageActionsSheet` ([context] populated, a live snapshot) or the Diagnostics
 * screen ([context] `null`) — both routes share this one sheet/ViewModel rather than growing a
 * second (Approach: "why two entry points, not one").
 *
 * The ViewModel is assisted-injected on [context] the same way `ComicSheetViewModel` is on
 * `comicId` ([[unified-modals-design]]), but scoped to a fresh `remember { Any() }` token rather
 * than [context] itself — [rememberScopedViewModelStoreOwner]'s `key` is non-null `Any`, so it
 * can't be keyed on the nullable [ReportContext] directly (that breaks the Diagnostics entry
 * point, where `context = null`). The context is captured once at open time and never changes
 * while the sheet is up (task 15/Approach), so it needs no richer key than "this composition".
 */
@Composable
fun ReportProblemSheet(
    context: ReportContext?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
) {
    val owner = rememberScopedViewModelStoreOwner(remember { Any() })
    val viewModel =
        hiltViewModel<ReportProblemViewModel, ReportProblemViewModel.Factory>(
            viewModelStoreOwner = owner,
            creationCallback = { factory -> factory.create(context) },
        )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val androidContext = LocalContext.current

    // shareDiagnosticFile (ui/settings/CrashLogScreen.kt, task 8) reused verbatim — the one
    // ACTION_SEND/FileProvider helper this feature introduced, built specifically for this sheet.
    LaunchedEffect(viewModel, androidContext) {
        viewModel.shareFile.collect { file -> shareDiagnosticFile(androidContext, file) }
    }
    LaunchedEffect(viewModel, androidContext) {
        viewModel.openGithub.collect { url -> openGithubIssue(androidContext, url) }
    }

    ReportProblemSheetContent(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onDismiss = onDismiss,
        modifier = modifier,
        anchor = anchor,
    )
}

/** `ACTION_VIEW` to a browser, per #41's second exit — [url] is already fully built and length-
 * guarded by [ReportProblemViewModel] (Approach); this just hands it to the platform. */
private fun openGithubIssue(
    context: Context,
    url: String,
) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}
