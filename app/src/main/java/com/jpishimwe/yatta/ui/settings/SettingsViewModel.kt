package com.jpishimwe.yatta.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.TitleLanguage
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.PageThumbnailStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val defaultReadingDirection: ReadingDirection = ReadingDirection.Ltr,
    val reduceMotion: Boolean = false,
    val titleLanguage: TitleLanguage = TitleLanguage.English,
    /** Null while the initial disk scan is still running. */
    val storageBytes: Long? = null,
)

sealed interface SettingsEvent {
    data class SetDefaultReadingDirection(
        val direction: ReadingDirection,
    ) : SettingsEvent

    data class SetReduceMotion(
        val enabled: Boolean,
    ) : SettingsEvent

    data class SetTitleLanguage(
        val language: TitleLanguage,
    ) : SettingsEvent

    data object ClearCaches : SettingsEvent
}

/**
 * Backs the settings sheet.
 */
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val appSettingsStore: AppSettingsStore,
        private val pageExtractionCache: PageExtractionCache,
        private val pageThumbnailStore: PageThumbnailStore,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val storageBytes = MutableStateFlow<Long?>(null)

        val uiState: StateFlow<SettingsUiState> =
            combine(appSettingsStore.settings, storageBytes) { settings, bytes ->
                SettingsUiState(
                    defaultReadingDirection = settings.defaultReadingDirection,
                    reduceMotion = settings.reduceMotion,
                    titleLanguage = settings.titleLanguage,
                    storageBytes = bytes,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = SettingsUiState(),
            )

        init {
            refreshStorageBytes()
        }

        fun onEvent(event: SettingsEvent) {
            when (event) {
                is SettingsEvent.SetDefaultReadingDirection ->
                    viewModelScope.launch {
                        appSettingsStore.setDefaultReadingDirection(event.direction)
                    }
                is SettingsEvent.SetReduceMotion ->
                    viewModelScope.launch { appSettingsStore.setReduceMotion(event.enabled) }
                is SettingsEvent.SetTitleLanguage ->
                    viewModelScope.launch { appSettingsStore.setTitleLanguage(event.language) }
                SettingsEvent.ClearCaches -> clearCaches()
            }
        }

        private fun refreshStorageBytes() {
            viewModelScope.launch(ioDispatcher) {
                storageBytes.value =
                    pageExtractionCache.sizeBytes() + pageThumbnailStore.sizeBytes()
            }
        }

        private fun clearCaches() {
            viewModelScope.launch(ioDispatcher) {
                pageExtractionCache.clear()
                pageThumbnailStore.clear()
                refreshStorageBytes()
            }
        }
    }
