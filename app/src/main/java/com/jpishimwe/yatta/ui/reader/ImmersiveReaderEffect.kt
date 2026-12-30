package com.jpishimwe.yatta.ui.reader

import android.app.Activity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Drives true immersive fullscreen tied to [chromeVisible]. On enter:
 * - Sets `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` so pages bleed under the display notch.
 * - Configures transient-bars-by-swipe behaviour.
 * - Hides system bars when [chromeVisible] is false; shows them when true.
 *
 * On dispose (leaving the reader), system bars are always restored.
 * Window access uses [LocalView] + nearest Activity — no window handles leak into the ViewModel.
 *
 * [MainActivity] declares `android:configChanges` (window-adaptivity Task 0), so the Activity/View/
 * Window never recreate across a rotation, split-screen enter/exit, or DeX drag-resize — meaning
 * this composable never leaves and re-enters composition on a resize, and the one-shot
 * [DisposableEffect] below never re-runs. [currentWindowSize] is therefore the only in-process
 * signal that a resize transition happened at all, so the bar-behaviour + visibility re-assert is
 * re-keyed on it (Task 9 / D16) rather than on view/window identity, which can no longer change.
 */
@Composable
fun ImmersiveReaderEffect(chromeVisible: Boolean) {
    val view = LocalView.current
    val context = LocalContext.current
    val window = remember(context) { (context as? Activity)?.window } ?: return
    val controller =
        remember(window, view) {
            WindowCompat.getInsetsController(window, view)
        }

    // Cutout-mode window attribute only — LayoutParams survive a non-recreating resize intact, so
    // there's nothing to re-assert here on every drag-resize frame.
    DisposableEffect(Unit) {
        val savedCutoutMode = window.attributes.layoutInDisplayCutoutMode
        val attrs = window.attributes
        attrs.layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        window.attributes = attrs

        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            val restoreAttrs = window.attributes
            restoreAttrs.layoutInDisplayCutoutMode = savedCutoutMode
            window.attributes = restoreAttrs
        }
    }

    // Bar behaviour + visibility re-assert. Keyed on the window's own size, not identity, so a
    // multi-window enter/exit or DeX drag-resize re-applies both instead of leaking a visible bar.
    val windowSize = LocalWindowInfo.current.containerSize
    LaunchedEffect(controller, chromeVisible, windowSize) {
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (chromeVisible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
