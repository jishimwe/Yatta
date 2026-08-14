package com.jpishimwe.yatta.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.data.crash.AppExitReader
import com.jpishimwe.yatta.data.crash.CrashLogStore
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.CrashLogEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

sealed interface CrashLogUiState {
    data object Loading : CrashLogUiState

    data object Empty : CrashLogUiState

    data class Loaded(
        val entries: List<CrashLogEntry>,
    ) : CrashLogUiState
}

sealed interface CrashLogEvent {
    data class Delete(
        val id: String,
    ) : CrashLogEvent

    data object ClearAll : CrashLogEvent

    /** Share emits into [CrashLogViewModel.shareFile] rather than building the platform `Intent`
     * itself — that stays in the composable, per the architecture rule. */
    data class Share(
        val id: String,
    ) : CrashLogEvent

    /** Loads a file-backed entry's full trace lazily via `CrashLogStore.read(id)` — the row's own
     * [CrashLogEntry.fullText] is `null` until this fires once. A no-op for an ExitInfo-sourced
     * entry, which already carries its trace. */
    data class Expand(
        val id: String,
    ) : CrashLogEvent
}

/**
 * Backs the Diagnostics viewer — merges [CrashLogStore]'s file-backed crash records with
 * [AppExitReader]'s OS-retained ANR/native-crash/low-memory history, time-sorted desc (task 5's
 * merge helper: implemented here rather than a standalone domain function, since this ViewModel is
 * its only caller). `since` is threaded from [CrashLogStore.clearWatermarkMillis] on every merge so
 * a "Clear all" hides OS-retained history the store itself has no API to delete (the plan's
 * clear-watermark rationale) — a stub that ignored `since` would pass a naive test while still
 * regressing on-device.
 */
@HiltViewModel
class CrashLogViewModel
    @Inject
    constructor(
        private val crashLogStore: CrashLogStore,
        private val appExitReader: AppExitReader,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val refreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        /** Full-trace reads resolved on [CrashLogEvent.Expand], keyed by entry id — patched into
         * the merged list below rather than re-running the whole merge for a single lazy read. */
        private val loadedFullText = MutableStateFlow<Map<String, String>>(emptyMap())

        private val _shareFile = MutableSharedFlow<File>(extraBufferCapacity = 1)
        val shareFile: SharedFlow<File> = _shareFile.asSharedFlow()

        val uiState: StateFlow<CrashLogUiState> =
            combine(
                refreshSignal.onStart { emit(Unit) }.map { loadMerged() },
                loadedFullText,
            ) { entries, textById ->
                val patched =
                    entries.map { entry ->
                        val cached = textById[entry.id]
                        if (entry.fullText == null &&
                            cached != null
                        ) {
                            entry.copy(fullText = cached)
                        } else {
                            entry
                        }
                    }
                if (patched.isEmpty()) CrashLogUiState.Empty else CrashLogUiState.Loaded(patched)
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = CrashLogUiState.Loading,
            )

        fun onEvent(event: CrashLogEvent) {
            when (event) {
                is CrashLogEvent.Delete -> deleteEntry(event.id)
                CrashLogEvent.ClearAll -> clearAll()
                is CrashLogEvent.Share -> shareEntry(event.id)
                is CrashLogEvent.Expand -> expandEntry(event.id)
            }
        }

        private suspend fun loadMerged(): List<CrashLogEntry> =
            withContext(ioDispatcher) {
                val since = crashLogStore.clearWatermarkMillis()
                val fileEntries = crashLogStore.list()
                val exitEntries = appExitReader.recentEvents(since = since)
                (fileEntries + exitEntries).sortedByDescending { it.timestampMillis }
            }

        private fun deleteEntry(id: String) {
            viewModelScope.launch(ioDispatcher) {
                crashLogStore.delete(id)
                refreshSignal.emit(Unit)
            }
        }

        private fun clearAll() {
            viewModelScope.launch(ioDispatcher) {
                crashLogStore.deleteAll()
                refreshSignal.emit(Unit)
            }
        }

        private fun shareEntry(id: String) {
            // File-backed only (same filePath != null gate the UI uses to show the Share action at
            // all) — an ExitInfo-sourced entry has no file to hand to a FileProvider intent.
            val filePath =
                (uiState.value as? CrashLogUiState.Loaded)
                    ?.entries
                    ?.firstOrNull { it.id == id }
                    ?.filePath
                    ?: return
            viewModelScope.launch { _shareFile.emit(File(filePath)) }
        }

        private fun expandEntry(id: String) {
            viewModelScope.launch(ioDispatcher) {
                val text = runCatching { crashLogStore.read(id) }.getOrNull() ?: return@launch
                loadedFullText.update { it + (id to text) }
            }
        }
    }
