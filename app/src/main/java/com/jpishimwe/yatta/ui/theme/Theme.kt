package com.jpishimwe.yatta.ui.theme

import android.app.UiModeManager
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.effectiveReducedMotion
import com.jpishimwe.yatta.ui.designsystem.rememberIsReducedMotion

/**
 * App theme. Applies:
 * - Brand color scheme (light/dark) or dynamic Material You on Android 12+
 * - System-driven high-contrast override when the system contrast level is ≥ 0.5 (API 34+, always true here)
 * - Bricolage Grotesque display face + tuned body scale
 * - LocalReducedMotion driven by the system animator duration scale, OR'd with an app-level override
 * - A root [Surface], so the canvas and `LocalContentColor` are never inherited from nothing
 * Note: MotionScheme.expressive() is internal in material3 1.4.0; using plain spring fallbacks from Motion.kt.
 */
@Composable
fun YattaTheme(
    // Dark-only browsing identity (design-language §2); dynamic Material You is off by default so the
    // brand dark scheme actually applies instead of wallpaper colors. A light variant is deferred.
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    /** The settings-sheet "Reduce motion" toggle (polish-19). Null (the default) leaves the system
     * read untouched — see [effectiveReducedMotion] for the OR semantics. */
    reduceMotionOverride: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isHighContrast = rememberIsHighContrast(context)

    // High contrast is checked before dynamic color: dynamic color is hardcoded false today, but if
    // Material You is ever enabled, wallpaper-derived colors must not silently defeat a system
    // accessibility setting the user turned on (#101).
    // @Deprecated below is the light schemes being parked (#107) — `darkTheme` never goes `false` in
    // production, so these branches are unreachable but kept live for the deferred light-theme flag.
    @Suppress("DEPRECATION")
    val colorScheme =
        when {
            isHighContrast && darkTheme -> DarkHighContrastColorScheme
            isHighContrast -> LightHighContrastColorScheme
            dynamicColor -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            darkTheme -> DarkColorScheme
            else -> LightColorScheme
        }

    val reducedMotion =
        effectiveReducedMotion(
            system = rememberIsReducedMotion() || LocalReducedMotion.current,
            override = reduceMotionOverride,
        )

    CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = YattaTypography,
        ) {
            // A `MaterialTheme` alone provides no container, so `LocalContentColor` keeps Compose's
            // default — `Color.Black`. Any screen without its own `Surface`/`Scaffold` root therefore
            // paints every un-colored `Text` black on the near-black canvas: that is how this was
            // found — the metadata match screen's titles were invisible while its
            // hardcoded-`onSurfaceVariant` subtitles rendered. (That screen is now a sheet, but the
            // trap it exposed is general.) Sheets escaped it because `ModalBottomSheet` derives
            // `contentColor` from its container, so the symptom only ever showed on nav destinations.
            //
            // This belongs in the theme rather than in each screen: a per-screen fix leaves the next
            // screen to rediscover the bug. `Surface` also supplies `contentColorFor(background)` =
            // `onBackground`, which is the actual repair.
            //
            // Safe for the reader: `ReaderScreenContent` draws its own `background(Color.Black)`, so
            // OLED true-black still wins over this `#0B0C0F` root.
            Surface(color = MaterialTheme.colorScheme.background, content = content)
        }
    }
}

private fun isHighContrastApi34(context: Context): Boolean {
    val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
    return uiModeManager.contrast >= 0.5f
}

@Composable
private fun rememberIsHighContrast(context: Context): Boolean {
    // UiModeManager.contrast is API 34+; min SDK 34 so always available
    return androidx.compose.runtime.remember(context) {
        isHighContrastApi34(context)
    }
}
