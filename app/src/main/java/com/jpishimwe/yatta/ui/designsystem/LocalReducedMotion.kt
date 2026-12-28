package com.jpishimwe.yatta.ui.designsystem

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * True when the system "Remove animations" developer option is active (animator duration scale = 0).
 * Provided once near the root of the composition; all motion code consults this to degrade
 * transitions to instant or a short fade rather than scattering per-branch `if` checks.
 */
val LocalReducedMotion = compositionLocalOf { false }

private fun readSystemReducedMotion(context: Context): Boolean =
    try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    } catch (_: Settings.SettingNotFoundException) {
        false
    }

@Composable
fun rememberIsReducedMotion(): Boolean {
    val context = LocalContext.current
    var reduced by remember(context) { mutableStateOf(readSystemReducedMotion(context)) }
    DisposableEffect(context) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    reduced = readSystemReducedMotion(context)
                }
            }
        runCatching {
            val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
            if (uri != null) {
                context.contentResolver.registerContentObserver(uri, false, observer)
            }
        }
        onDispose {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }
    return reduced
}

/**
 * Combines the system "remove animations" read with the app's own Settings toggle. Additive only
 * (`system || override`): the app can add reduction on top of the system but never force motion
 * back on when the system has suppressed it. A null [override] (no app preference loaded yet, or
 * the user never touched the toggle) passes [system] through unchanged. Pure so the OR semantics
 * are unit-testable without a Compose runtime.
 */
fun effectiveReducedMotion(
    system: Boolean,
    override: Boolean?,
): Boolean = system || (override ?: false)
