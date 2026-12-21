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
internal val YattaAccent = Color(0xFFFF6B35)
private val AccentDark = Color(0xFFFFB59B)
private val AccentContainer = Color(0xFFFFDBCD)
private val OnAccentContainer = Color(0xFF3A0A00)
private val WarmSurface = Color(0xFFFAF8F5)

// ---------- dark editorial canvas (design-language §2) ----------
private val Canvas = Color(0xFF0B0C0F)
internal val OnCanvas = Color(0xFFF2F3F5)
private val OnCanvasSecondary = Color(0xFFA8ADB7)

// ---------- light scheme ----------

/**
 * Parked, not dead: [YattaTheme][com.jpishimwe.yatta.ui.theme.YattaTheme] defaults `darkTheme = true`
 * and its sole production call site (`YattaApp.kt`) never overrides it, so this scheme cannot render
 * today (#107). It stays tuned and in the tree for the deferred light-theme flag rather than deleted.
 */
@Deprecated(
    "Unreachable until the light theme ships — YattaTheme always requests darkTheme = true.",
)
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

// ---------- dark scheme (editorial, dark-default identity) ----------
// Accent orange is the fixed brand color → mapped to `primary` so FAB / buttons / actions carry it.
// Cover-seeded color is applied per-surface in composables (hero, series detail), never here.
val DarkColorScheme =
    darkColorScheme(
        primary = YattaAccent,
        onPrimary = Color(0xFF2A1206),
        primaryContainer = Color(0xFF42210F),
        onPrimaryContainer = Color(0xFFFFD9C7),
        secondary = AccentDark,
        onSecondary = Color(0xFF5E1700),
        secondaryContainer = Color(0xFF5A2A14),
        onSecondaryContainer = AccentContainer,
        tertiary = Color(0xFFC7CAD1),
        onTertiary = Color(0xFF1E2127),
        tertiaryContainer = Color(0xFF2A2E36),
        onTertiaryContainer = Color(0xFFE2E4E9),
        background = Canvas,
        onBackground = OnCanvas,
        surface = Canvas,
        onSurface = OnCanvas,
        surfaceVariant = Color(0xFF1E2127),
        onSurfaceVariant = OnCanvasSecondary,
        surfaceContainerLowest = Color(0xFF060709),
        surfaceContainerLow = Color(0xFF111318),
        surfaceContainer = Color(0xFF15171C),
        surfaceContainerHigh = Color(0xFF1E2127),
        surfaceContainerHighest = Color(0xFF24272F),
        inverseSurface = Color(0xFFE2E4E9),
        inverseOnSurface = Color(0xFF15171C),
        outline = Color(0xFF3A3F49),
        outlineVariant = Color(0xFF2A2E36),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        scrim = Color(0xFF000000),
    )

// ---------- high-contrast variants (system contrast >= 0.5) ----------

/**
 * Parked alongside [LightColorScheme] for the same reason: `darkTheme` never goes `false` in
 * production, so `isHighContrast -> LightHighContrastColorScheme` in [YattaTheme][com.jpishimwe.yatta.ui.theme.YattaTheme]
 * is unreachable today. Kept tuned, not deleted, for the deferred light-theme flag (#107).
 */
@Deprecated(
    "Unreachable until the light theme ships — YattaTheme always requests darkTheme = true.",
)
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

// Re-derived from YattaAccent (#FF6B35) rather than the leftover blue ramp (#22 F4): system high
// contrast must not flip the app's brand identity from orange to blue. `primary`/`primaryContainer`
// are the same lightened-peach value — mirroring how `LightHighContrastColorScheme` above collapses
// its own container onto its base color — with `onPrimary`/`onPrimaryContainer` pinned to pure black
// for the starkest available pairing. Contrast ratios (WCAG relative luminance, computed against this
// scheme's `background` = `Color.Black`, and against each other where one sits on the other's fill):
//   primary/primaryContainer (#FFD9C7) vs background (#000000): 16.00:1
//   onPrimary/onPrimaryContainer (#000000) vs primary/primaryContainer (#FFD9C7): 16.00:1
// Both comfortably clear AAA's 7:1 minimum.
private val AccentHighContrast = Color(0xFFFFD9C7)

val DarkHighContrastColorScheme =
    darkColorScheme(
        primary = AccentHighContrast,
        onPrimary = Color.Black,
        primaryContainer = AccentHighContrast,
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
