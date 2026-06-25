package com.jpishimwe.yatta.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.rememberIsReducedMotion

/**
 * App theme. Applies:
 * - Brand color scheme (light/dark) or dynamic Material You on Android 12+
 * - System-driven high-contrast override when the system contrast level is ≥ 0.5 (API 34+, always true here)
 * - Bricolage Grotesque display face + tuned body scale
 * - LocalReducedMotion driven by the system animator duration scale
 * Note: MotionScheme.expressive() is internal in material3 1.4.0; using plain spring fallbacks from Motion.kt.
 */
@Composable
fun YattaTheme(
    // Dark-only browsing identity (design-language §2); dynamic Material You is off by default so the
    // brand dark scheme actually applies instead of wallpaper colors. A light variant is deferred.
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isHighContrast = rememberIsHighContrast(context)

    val colorScheme =
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            isHighContrast && darkTheme -> DarkHighContrastColorScheme
            isHighContrast -> LightHighContrastColorScheme
            darkTheme -> DarkColorScheme
            else -> LightColorScheme
        }

    val reducedMotion = rememberIsReducedMotion()

    CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = YattaTypography,
            content = content,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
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
