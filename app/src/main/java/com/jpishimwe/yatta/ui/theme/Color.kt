package com.jpishimwe.yatta.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// ---------- brand ramp ----------
private val YattaBlue = Color(0xFF0057D8)
private val YattaBlueDark = Color(0xFF6AABFF)
private val BlueDim = Color(0xFF003EA0)
private val BlueContainer = Color(0xFFD7E3FF)
private val OnBlueContainer = Color(0xFF001944)
private val YattaAccent = Color(0xFFFF6B35)
private val AccentDark = Color(0xFFFFB59B)
private val AccentContainer = Color(0xFFFFDBCD)
private val OnAccentContainer = Color(0xFF3A0A00)
private val WarmSurface = Color(0xFFFAF8F5)
private val NearBlack = Color(0xFF111318)

// OLED reader background — never changes
val ReaderBlack = Color(0xFF000000)

// ---------- light scheme ----------
val LightColorScheme =
    lightColorScheme(
        primary = YattaBlue,
        onPrimary = Color.White,
        primaryContainer = BlueContainer,
        onPrimaryContainer = OnBlueContainer,
        secondary = YattaAccent,
        onSecondary = Color.White,
        secondaryContainer = AccentContainer,
        onSecondaryContainer = OnAccentContainer,
        background = WarmSurface,
        onBackground = Color(0xFF191C22),
        surface = WarmSurface,
        onSurface = Color(0xFF191C22),
        surfaceVariant = Color(0xFFE1E2EC),
        onSurfaceVariant = Color(0xFF44474F),
        outline = Color(0xFF74777F),
        outlineVariant = Color(0xFFC4C6D0),
    )

// ---------- dark scheme ----------
val DarkColorScheme =
    darkColorScheme(
        primary = YattaBlueDark,
        onPrimary = Color(0xFF002E8A),
        primaryContainer = BlueDim,
        onPrimaryContainer = BlueContainer,
        secondary = AccentDark,
        onSecondary = Color(0xFF5E1700),
        secondaryContainer = Color(0xFF8D2E08),
        onSecondaryContainer = AccentContainer,
        background = NearBlack,
        onBackground = Color(0xFFE2E2E9),
        surface = NearBlack,
        onSurface = Color(0xFFE2E2E9),
        surfaceVariant = Color(0xFF44474F),
        onSurfaceVariant = Color(0xFFC4C6D0),
        outline = Color(0xFF8E9099),
        outlineVariant = Color(0xFF44474F),
    )

// ---------- high-contrast variants (system contrast >= 0.5) ----------
val LightHighContrastColorScheme =
    lightColorScheme(
        primary = Color(0xFF001599),
        onPrimary = Color.White,
        primaryContainer = Color(0xFF001599),
        onPrimaryContainer = Color.White,
        secondary = Color(0xFF5B1200),
        onSecondary = Color.White,
        background = Color.White,
        onBackground = Color.Black,
        surface = Color.White,
        onSurface = Color.Black,
        surfaceVariant = Color(0xFFF0F0F8),
        onSurfaceVariant = Color.Black,
        outline = Color.Black,
        outlineVariant = Color(0xFF333333),
    )

val DarkHighContrastColorScheme =
    darkColorScheme(
        primary = BlueContainer,
        onPrimary = Color.Black,
        primaryContainer = BlueContainer,
        onPrimaryContainer = Color.Black,
        secondary = AccentContainer,
        onSecondary = Color.Black,
        background = Color.Black,
        onBackground = Color.White,
        surface = Color.Black,
        onSurface = Color.White,
        surfaceVariant = Color(0xFF1A1A22),
        onSurfaceVariant = Color.White,
        outline = Color.White,
        outlineVariant = Color(0xFFCCCCCC),
    )
