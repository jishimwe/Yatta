package com.jpishimwe.yatta.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.model.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * The app root's minimal window onto [AppSettings] — lives above [com.jpishimwe.yatta.ui.theme.YattaTheme]
 * in [com.jpishimwe.yatta.ui.YattaApp], scoped to the Activity rather than any nav destination, so
 * theme-level settings (reduce motion) are available before the first screen composes. Kept separate
 * from `SettingsViewModel`, which also owns the heavier cache-size read the settings sheet needs and
 * has no reason to live for the app's whole lifetime.
 */
@HiltViewModel
class AppSettingsViewModel
    @Inject
    constructor(
        appSettingsStore: AppSettingsStore,
    ) : ViewModel() {
        val settings: StateFlow<AppSettings> =
            appSettingsStore.settings.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = AppSettings(),
            )
    }
