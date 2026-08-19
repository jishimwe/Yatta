package com.jpishimwe.yatta.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.BuildConfig
import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.data.FilterSettingsStore
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.scan.CoverThumbnailStore
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.model.TitleLanguage
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.PageThumbnailStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class SettingsUiState(
    val defaultReadingDirection: ReadingDirection = ReadingDirection.Ltr,
    val defaultReadingMode: ReadingMode = ReadingMode.Single,
    val reduceMotion: Boolean = false,
    val titleLanguage: TitleLanguage = TitleLanguage.English,
    /** Consent gate for `MetadataWriter` (#35) — see `AppSettings.writeMetadataToFiles`. */
    val writeMetadataToFiles: Boolean = true,
    val pageCacheState: StorageState = StorageState.Calculating,
    val coverThumbnailState: StorageState = StorageState.Calculating,
    val globalFilterDefault: PageFilterSpec = PageFilterSpec.None,
    /** False only for the synthetic `initialValue` `stateIn` emits before [uiState]'s `combine` has
     * produced anything (A4) — every real emission from that `combine` sets this true, since it
     * cannot run before `appSettingsStore.settings` has a real, persisted value. The sheet uses this
     * to skip the cold-start animation from the synthetic default to the settled one. */
    val settingsLoaded: Boolean = false,
    // Build identity (settings-about-plan) — compile-time constants, not combine() inputs: they
    // cannot change while the process is alive, unlike the DataStore-backed fields above. Kotlin
    // re-evaluates a default parameter value on every constructor call (not memoized), so every
    // SettingsUiState(...) construction — both the real combine() output and the synthetic
    // pre-stateIn initial value — carries the correct real build identity with no extra plumbing.
    val versionName: String = BuildConfig.VERSION_NAME,
    val versionCode: Int = BuildConfig.VERSION_CODE,
    val buildType: String = BuildConfig.BUILD_TYPE,
    val gitSha: String = BuildConfig.GIT_SHA,
)

sealed interface SettingsEvent {
    data class SetDefaultReadingDirection(
        val direction: ReadingDirection,
    ) : SettingsEvent

    /** #36: the app-wide fallback `ReaderViewModel.open()` seeds a never-before-opened comic's
     * reading mode with — see `AppSettings.defaultReadingMode`'s KDoc. */
    data class SetDefaultReadingMode(
        val mode: ReadingMode,
    ) : SettingsEvent

    data class SetReduceMotion(
        val enabled: Boolean,
    ) : SettingsEvent

    data class SetTitleLanguage(
        val language: TitleLanguage,
    ) : SettingsEvent

    /** The write-consent toggle (#35) — see `AppSettings.writeMetadataToFiles`. */
    data class SetWriteMetadataToFiles(
        val enabled: Boolean,
    ) : SettingsEvent

    /** Clears `PageExtractionCache` + `PageThumbnailStore` — cheap to clear, both regenerate on the
     * next read (A2/D2). */
    data object ClearPageCache : SettingsEvent

    /** Clears `CoverThumbnailStore` and nulls `comics.cover_thumb_path` (D4) — expensive to clear,
     * a full re-extract across the library on the next scan; the sheet gates this behind a confirm
     * strip (D2). */
    data object ClearCoverThumbnails : SettingsEvent

    /** Clears the reader's global page-filter default back to [PageFilterSpec.None] (D3, #33) — the
     * same write `ReaderEvent.SaveFilterAsDefault` makes when the on-screen spec is already identity.
     * Per-comic filter overrides are untouched. */
    data object ResetGlobalFilterDefault : SettingsEvent

    /** Intercepted by [SettingsSheet] before reaching [SettingsViewModel.onEvent] — see that
     * file's KDoc. Dismisses the sheet, then navigates to the licenses screen. */
    data object OpenLicenses : SettingsEvent

    /** Intercepted by [SettingsSheet] the same way as [OpenLicenses] (crash-visibility-plan task 9)
     * — dismisses the sheet, then navigates to the Diagnostics viewer. */
    data object OpenCrashLogs : SettingsEvent

    /** Intercepted by [SettingsSheet] before reaching [SettingsViewModel.onEvent] (Pass 3, #34) —
     * library state/actions stay owned by `LibraryViewModel`, forwarded through as plain callbacks
     * the same way [OpenLicenses] forwards to a caller-supplied nav action. */
    data class RescanLibrary(
        val library: Library,
    ) : SettingsEvent

    /** Intercepted by [SettingsSheet] the same way as [RescanLibrary] — rescans every root, not
     * just one. */
    data object RescanAllLibraries : SettingsEvent

    /** Intercepted by [SettingsSheet] the same way as [RescanLibrary]. */
    data class RelinkLibrary(
        val library: Library,
    ) : SettingsEvent

    /** Intercepted by [SettingsSheet] the same way as [RescanLibrary]. */
    data class RemoveLibrary(
        val libraryId: Long,
    ) : SettingsEvent

    /** Intercepted by [SettingsSheet] the same way as [OpenLicenses] — dismisses the sheet, then
     * launches the SAF tree picker. */
    data object AddLibraryRoot : SettingsEvent
}

/** Distinguishes a fresh read from a re-read forced by a clear that itself failed, so a half-failed
 * clear (D4/Risks: files deleted, column not nulled, or the reverse) surfaces as [StorageState.Failed]
 * instead of silently re-reading whatever partial state was left behind. */
private enum class StorageRefreshSignal { Reload, Failed }

/**
 * Backs the settings sheet. The two storage sizes are read from cold `flow {}`s combined into
 * [uiState] (settings-truth-plan D5) rather than once in `init`: `WhileSubscribed` re-collects them
 * — and therefore re-runs the disk walk — every time the sheet is reopened after the 5s grace period,
 * which is what makes the previous "read once per process" staleness (A3) structurally impossible
 * rather than a matter of remembering to fire a refresh event. A clear re-triggers the same walk
 * mid-subscription via [StorageRefreshSignal] so "clear, then see the new number" doesn't require
 * closing the sheet.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val appSettingsStore: AppSettingsStore,
        private val libraryRepository: LibraryRepository,
        private val pageExtractionCache: PageExtractionCache,
        private val pageThumbnailStore: PageThumbnailStore,
        private val coverThumbnailStore: CoverThumbnailStore,
        private val filterSettingsStore: FilterSettingsStore,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val pageCacheRefresh =
            MutableSharedFlow<StorageRefreshSignal>(extraBufferCapacity = 1)
        private val coverThumbnailRefresh =
            MutableSharedFlow<StorageRefreshSignal>(extraBufferCapacity = 1)

        // Four flows, not five — stays inside kotlinx.coroutines' typed combine overloads rather
        // than the vararg one, which loses type safety across differently-typed flows (a real
        // constraint elsewhere in this codebase, see saf-grant-recovery-plan).
        val uiState: StateFlow<SettingsUiState> =
            combine(
                appSettingsStore.settings,
                pageCacheSizeFlow(),
                coverThumbnailSizeFlow(),
                filterSettingsStore.globalDefault,
            ) { settings, pageCacheState, coverThumbnailState, globalFilterDefault ->
                SettingsUiState(
                    defaultReadingDirection = settings.defaultReadingDirection,
                    defaultReadingMode = settings.defaultReadingMode,
                    reduceMotion = settings.reduceMotion,
                    titleLanguage = settings.titleLanguage,
                    writeMetadataToFiles = settings.writeMetadataToFiles,
                    pageCacheState = pageCacheState,
                    coverThumbnailState = coverThumbnailState,
                    globalFilterDefault = globalFilterDefault,
                    // A4: this combine cannot run before appSettingsStore.settings has a real
                    // value, so every emission it produces carries real settings — only the
                    // stateIn initialValue below is the synthetic, unloaded default.
                    settingsLoaded = true,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = SettingsUiState(),
            )

        fun onEvent(event: SettingsEvent) {
            when (event) {
                is SettingsEvent.SetDefaultReadingDirection ->
                    viewModelScope.launch {
                        appSettingsStore.setDefaultReadingDirection(event.direction)
                    }
                is SettingsEvent.SetDefaultReadingMode ->
                    viewModelScope.launch { appSettingsStore.setDefaultReadingMode(event.mode) }
                is SettingsEvent.SetReduceMotion ->
                    viewModelScope.launch { appSettingsStore.setReduceMotion(event.enabled) }
                is SettingsEvent.SetTitleLanguage ->
                    viewModelScope.launch { appSettingsStore.setTitleLanguage(event.language) }
                is SettingsEvent.SetWriteMetadataToFiles ->
                    viewModelScope.launch {
                        appSettingsStore.setWriteMetadataToFiles(event.enabled)
                    }
                SettingsEvent.ClearPageCache -> clearPageCache()
                SettingsEvent.ClearCoverThumbnails -> clearCoverThumbnails()
                SettingsEvent.ResetGlobalFilterDefault ->
                    viewModelScope.launch { filterSettingsStore.save(null, PageFilterSpec.None) }
                // Intercepted by SettingsSheet before reaching here.
                SettingsEvent.OpenLicenses -> Unit
                // Intercepted by SettingsSheet before reaching here.
                SettingsEvent.OpenCrashLogs -> Unit
                // Intercepted by SettingsSheet before reaching here.
                is SettingsEvent.RescanLibrary -> Unit
                // Intercepted by SettingsSheet before reaching here.
                SettingsEvent.RescanAllLibraries -> Unit
                // Intercepted by SettingsSheet before reaching here.
                is SettingsEvent.RelinkLibrary -> Unit
                // Intercepted by SettingsSheet before reaching here.
                is SettingsEvent.RemoveLibrary -> Unit
                // Intercepted by SettingsSheet before reaching here.
                SettingsEvent.AddLibraryRoot -> Unit
            }
        }

        private fun clearPageCache() {
            viewModelScope.launch(ioDispatcher) {
                val cleared =
                    runCatching {
                        pageExtractionCache.clear()
                        pageThumbnailStore.clear()
                    }.isSuccess
                pageCacheRefresh.emit(cleared.toSignal())
            }
        }

        private fun clearCoverThumbnails() {
            viewModelScope.launch(ioDispatcher) {
                val cleared = runCatching { libraryRepository.clearCoverThumbnails() }.isSuccess
                coverThumbnailRefresh.emit(cleared.toSignal())
            }
        }

        private fun pageCacheSizeFlow(): Flow<StorageState> =
            storageStateFlow(pageCacheRefresh) {
                pageExtractionCache.sizeBytes() + pageThumbnailStore.sizeBytes()
            }

        private fun coverThumbnailSizeFlow(): Flow<StorageState> =
            storageStateFlow(coverThumbnailRefresh) { coverThumbnailStore.sizeBytes() }

        /** [refresh] emits once on every fresh subscription (D5's per-open restart) via [onStart],
         * plus again whenever a clear finishes ([clearPageCache]/[clearCoverThumbnails]) so the row
         * updates without the sheet closing. [read] runs on [ioDispatcher]; a throw lands as
         * [StorageState.Failed], never a stuck [StorageState.Calculating]. */
        private fun storageStateFlow(
            refresh: MutableSharedFlow<StorageRefreshSignal>,
            read: suspend () -> Long,
        ): Flow<StorageState> =
            refresh
                .onStart { emit(StorageRefreshSignal.Reload) }
                .flatMapLatest { signal ->
                    // Explicit <StorageState> on both branches: left to infer, the compiler narrows
                    // the `when`'s type from the first branch alone (`Flow<StorageState.Failed>`),
                    // which the second branch's Ready/Calculating emissions then fail to match.
                    when (signal) {
                        StorageRefreshSignal.Failed -> flowOf<StorageState>(StorageState.Failed)
                        StorageRefreshSignal.Reload ->
                            flow<StorageState> {
                                emit(StorageState.Calculating)
                                val result = runCatching { withContext(ioDispatcher) { read() } }
                                emit(
                                    result.fold(
                                        onSuccess = { StorageState.Ready(it) },
                                        onFailure = { StorageState.Failed },
                                    ),
                                )
                            }
                    }
                }

        private fun Boolean.toSignal(): StorageRefreshSignal =
            if (this) StorageRefreshSignal.Reload else StorageRefreshSignal.Failed
    }
