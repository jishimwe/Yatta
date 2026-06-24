package com.jpishimwe.yatta.ui.designsystem

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * True when the system "Remove animations" developer option is active (animator duration scale = 0).
 * Provided once near the root of the composition; all motion code consults this to degrade
 * transitions to instant or a short fade rather than scattering per-branch `if` checks.
 */
val LocalReducedMotion = compositionLocalOf { false }

@Composable
fun rememberIsReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        } catch (_: Settings.SettingNotFoundException) {
            false
        }
    }
}
