package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.runtime.staticCompositionLocalOf
import dev.chrisbanes.haze.HazeState

/**
 * The ambient glass backdrop for whatever screen is currently in composition (design-system audit
 * F7, #104). Each screen root that owns a `rememberHazeState()` provides its own instance here —
 * `RecentlyAddedScreenContent`, `SeriesPageGridScreenContent`, `AboutLicensesScreenContent`,
 * `CrashLogScreenContent`, `SeriesDetailScreenContent` and `ReaderScreenContent` — six independent
 * backdrops, deliberately *not* collapsed into one shared instance: a reader page and a settings
 * list are different content behind the glass, and Haze needs each `hazeSource` tagged with the
 * `HazeState` its own `hazeEffect` consumers actually blur.
 *
 * Glass consumers ([FloatingGlassCircle], [FloatingGlassPill], [FloatingGlassPanel],
 * [FloatingGlassSearchField], [GlassBackBar]) default their `hazeState` parameter to
 * [LocalHazeState].`current`, so most call sites no longer need to thread it by hand through every
 * intermediate composable — only a caller that wants a *different* backdrop than the ambient one
 * passes an explicit override.
 *
 * [GlassModalHost]'s own `rememberHazeState()` is deliberately not provided here: sheets and
 * dialogs already reach it through [GlassModalController] (`requireGlassModalController().hazeState`),
 * a stack-aware mechanism that predates this local and already solves the same problem for modals —
 * duplicating that plumbing through this local as well would give two competing defaults.
 */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }
