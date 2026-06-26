package com.jpishimwe.yatta.ui.reader

import android.app.Activity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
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

    DisposableEffect(Unit) {
        val savedCutoutMode = window.attributes.layoutInDisplayCutoutMode
        val attrs = window.attributes
        attrs.layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        window.attributes = attrs
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            val restoreAttrs = window.attributes
            restoreAttrs.layoutInDisplayCutoutMode = savedCutoutMode
            window.attributes = restoreAttrs
        }
    }

    LaunchedEffect(chromeVisible) {
        if (chromeVisible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
