package com.jpishimwe.yatta.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File

/**
 * Diagnostics viewer entry point (crash-visibility-plan Layer 4) — a full-screen nav destination
 * (`Routes.CRASH_LOGS`), the same shape as [AboutLicensesScreen] /
 * [com.jpishimwe.yatta.ui.library.RecentlyAddedScreen]: a thin `hiltViewModel()`-backed wrapper
 * delegating all state + rendering to [CrashLogScreenContent]. Collects
 * [CrashLogViewModel.shareFile] here — platform `Intent`s stay in the composable, never the
 * ViewModel (style-guide's Context-free-ViewModels rule).
 *
 * Also owns the **Report a problem** entry point (crash-visibility-plan Layer 7, #41) — the
 * Diagnostics-screen route into [ReportProblemSheet], opened with `context = null` since there is
 * no comic open here (the reader's own entry point is `PageActionsSheet`'s row instead).
 */
@Composable
fun CrashLogScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CrashLogViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showReportProblem by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel, context) {
        viewModel.shareFile.collect { file -> shareDiagnosticFile(context, file) }
    }

    CrashLogScreenContent(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onBack = onBack,
        onReportProblem = { showReportProblem = true },
        modifier = modifier,
    )

    if (showReportProblem) {
        ReportProblemSheet(
            context = null,
            onDismiss = { showReportProblem = false },
        )
    }
}

/**
 * `ACTION_SEND` + `FileProvider`, `type = "text/plain"` — mirroring `ui/comic/ComicSheetActions.kt`'s
 * existing `ACTION_SEND` block. Written once here (task 8) so a future report sheet's own Share
 * action (crash-visibility-plan Layer 7, #41 — not built yet) can reuse it verbatim, rather than
 * growing a third near-duplicate `ACTION_SEND` block the way `ui/reader/PageActionHandoff.kt`'s
 * `sharePageFile` (hardcodes an image MIME type, wrong for a text report) already is one of two.
 */
internal fun shareDiagnosticFile(
    context: Context,
    file: File,
) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent =
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    context.startActivity(Intent.createChooser(intent, null))
}
