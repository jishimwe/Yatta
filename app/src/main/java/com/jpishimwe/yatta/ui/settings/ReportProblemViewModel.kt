package com.jpishimwe.yatta.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.data.crash.CrashLogStore
import com.jpishimwe.yatta.data.crash.LogTailReader
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.ReportContext
import com.jpishimwe.yatta.model.toReportSection
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class ReportProblemUiState(
    val title: String = "",
    val description: String = "",
    /** Captured once at open time (assisted-injected) and never re-read afterward — the sheet
     * describes "what I was looking at when I noticed the bug" (crash-visibility-plan Approach),
     * not a live view of the reader underneath it. */
    val context: ReportContext? = null,
)

sealed interface ReportProblemEvent {
    data class TitleChanged(
        val value: String,
    ) : ReportProblemEvent

    data class DescriptionChanged(
        val value: String,
    ) : ReportProblemEvent

    /** Emits into [ReportProblemViewModel.shareFile] — the platform `Intent` stays in the
     * composable, per the architecture rule (same shape as `CrashLogEvent.Share`). */
    data object Share : ReportProblemEvent

    /** Emits into [ReportProblemViewModel.openGithub] unless the built URL is over the length
     * guard, in which case this falls back to [ReportProblemViewModel.shareFile] instead
     * (Approach — GitHub would otherwise bounce an oversized `issues/new` URL with a 414 and no
     * in-app signal). */
    data object OpenGithub : ReportProblemEvent
}

/** A safety margin under GitHub's own ~8192-character `issues/new` query-string cap (Approach) —
 * not the literal limit, so `URLEncoder`'s per-value `%`-escaping still has headroom. */
private const val GITHUB_URL_LENGTH_LIMIT = 8_000
private const val GITHUB_ISSUES_URL = "https://github.com/jishimwe/Yatta/issues/new"
private const val GITHUB_LABEL = "bug"

/**
 * Backs the report sheet (crash-visibility-plan Layer 7, #41). Assisted-injected on [ReportContext]?
 * the *exact* shape `ComicSheetViewModel` uses ([[unified-modals-design]]): a nested
 * `@AssistedFactory`, consumed via `hiltViewModel<VM, VM.Factory>` from a
 * `rememberScopedViewModelStoreOwner`-scoped owner (`ReportProblemSheet`).
 *
 * Both [ReportProblemEvent.Share] and [ReportProblemEvent.OpenGithub] call
 * [CrashLogStore.writeReport] — [writtenFile] memoizes the *path*, not the content (task 18): the
 * first action tapped writes the report and remembers that [File]; a second tap of the *other*
 * action re-runs the write and overwrites that same file with the then-current title/description,
 * rather than silently keeping the first tap's stale text (a Share → notice a typo → fix it →
 * Open-on-GitHub sequence must hand GitHub the corrected text while the already-shared file stays
 * in sync with it).
 */
@HiltViewModel(assistedFactory = ReportProblemViewModel.Factory::class)
class ReportProblemViewModel
    @AssistedInject
    constructor(
        @Assisted context: ReportContext?,
        private val crashLogStore: CrashLogStore,
        private val logTailReader: LogTailReader,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(context: ReportContext?): ReportProblemViewModel
        }

        private val _uiState = MutableStateFlow(ReportProblemUiState(context = context))
        val uiState: StateFlow<ReportProblemUiState> = _uiState.asStateFlow()

        /** See the class doc's memoize-by-path note. */
        private var writtenFile: File? = null

        private val _shareFile = MutableSharedFlow<File>(extraBufferCapacity = 1)
        val shareFile: SharedFlow<File> = _shareFile.asSharedFlow()

        private val _openGithub = MutableSharedFlow<String>(extraBufferCapacity = 1)
        val openGithub: SharedFlow<String> = _openGithub.asSharedFlow()

        fun onEvent(event: ReportProblemEvent) {
            when (event) {
                is ReportProblemEvent.TitleChanged ->
                    _uiState.update { it.copy(title = event.value) }
                is ReportProblemEvent.DescriptionChanged ->
                    _uiState.update { it.copy(description = event.value) }
                ReportProblemEvent.Share -> share()
                ReportProblemEvent.OpenGithub -> openGithub()
            }
        }

        private fun share() {
            viewModelScope.launch {
                _shareFile.emit(persistReport())
            }
        }

        private fun openGithub() {
            viewModelScope.launch {
                val state = _uiState.value
                val url = buildGithubIssueUrl(state.title, state.description, state.context)
                val file = persistReport()
                if (url.length > GITHUB_URL_LENGTH_LIMIT) {
                    // Over budget — GitHub would bounce this with a 414 and no in-app signal.
                    // Share already carries the full report (including the log tail), so fall
                    // back to that exit instead (Approach).
                    _shareFile.emit(file)
                } else {
                    _openGithub.emit(url)
                }
            }
        }

        /** Writes (or overwrites [writtenFile]) off [ioDispatcher] — ordinary suspend I/O, not
         * [CrashLogStore.writeCrash]'s dying-process discipline (Approach). Reads the log tail
         * first; [CrashLogStore.writeReport] omits that section entirely when it's `null`. */
        private suspend fun persistReport(): File =
            withContext(ioDispatcher) {
                val state = _uiState.value
                val logTail = logTailReader.tail()
                val file =
                    crashLogStore.writeReport(
                        title = state.title,
                        description = state.description,
                        context = state.context,
                        logTail = logTail,
                        file = writtenFile,
                    )
                writtenFile = file
                file
            }
    }

/**
 * Never includes the log tail — GitHub's `issues/new` URL is capped ~8 KB and a couple hundred log
 * lines can exceed that alone (Approach); the tail is Share-only.
 *
 * [URLEncoder], not `Uri.Builder`: this repo runs `unitTests.isReturnDefaultValues = true`, so the
 * mockable `android.jar` plain JUnit5 tests run against returns `null` from every `android.net.Uri`
 * method — `Uri.Builder().appendQueryParameter(...)` NPEs inside `ReportProblemViewModelTest`,
 * which is a plain JVM test, not Robolectric (Approach). Applied per query-string value, not to the
 * whole assembled URL — encoding the template itself would percent-escape its own `?`/`&`/`=`
 * delimiters and produce a dead intent.
 */
internal fun buildGithubIssueUrl(
    title: String,
    description: String,
    context: ReportContext?,
): String {
    val body =
        buildString {
            append(description)
            if (context != null) {
                append("\n\n## Context\n")
                append(context.toReportSection())
            }
        }
    val encodedTitle = URLEncoder.encode(title, StandardCharsets.UTF_8)
    val encodedBody = URLEncoder.encode(body, StandardCharsets.UTF_8)
    return "$GITHUB_ISSUES_URL?title=$encodedTitle&body=$encodedBody&labels=$GITHUB_LABEL"
}
