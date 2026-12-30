package com.jpishimwe.yatta.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.ui.navigation.YattaNavHost
import com.jpishimwe.yatta.ui.settings.AppSettingsViewModel
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The app's composition root. Collects [AppSettings][com.jpishimwe.yatta.model.AppSettings] above
 * [YattaTheme] so the settings sheet's "Reduce motion" toggle can feed the theme's
 * `reduceMotionOverride` — the collection must sit outside the theme, never inside its own
 * [Surface][androidx.compose.material3.Surface], so a settings read never depends on the theme it
 * configures.
 */
@Composable
fun YattaApp() {
    val settingsViewModel = hiltViewModel<AppSettingsViewModel>()
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()

    YattaTheme(reduceMotionOverride = settings.reduceMotion) {
        // Exposes Modifier.testTag values as accessibility resource-ids so the
        // :baselineprofile module's UiAutomator-driven journey can find them.
        Box(modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
            YattaNavHost()
        }
    }
}
