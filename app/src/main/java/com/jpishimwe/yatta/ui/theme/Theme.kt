package com.jpishimwe.yatta.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val LightColors =
    lightColorScheme(
        primary = InkBlue,
        secondary = Coral,
        background = Paper,
    )

private val DarkColors =
    darkColorScheme(
        primary = InkBlueDark,
        secondary = Coral,
        background = Charcoal,
    )

/**
 * App theme. Supports dynamic color (Material You) on Android 12+ with a strong
 * brand default as fallback, plus dark/light following the system (plan §4, §6 Phase 0).
 */
@Composable
fun YattaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme =
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val context = LocalContext.current
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            darkTheme -> DarkColors
            else -> LightColors
        }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = YattaTypography,
        content = content,
    )
}
