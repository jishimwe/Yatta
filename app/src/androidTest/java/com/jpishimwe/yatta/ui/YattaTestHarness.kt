package com.jpishimwe.yatta.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.test.platform.app.InstrumentationRegistry
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The composition root shared by every instrumented UI test — mirrors the app's real root
 * (`YattaApp` → `YattaNavHost`): [YattaTheme] then [GlassModalHost].
 *
 * The host is not optional scaffolding. `SeriesDetailScreenContent` and friends call
 * `requireGlassModalController()` during composition (`ui/designsystem/GlassModalController.kt:136`),
 * which throws outside the host — the same trap that left nine `@Preview`s broken until the golden
 * sweep exercised them.
 *
 * [reduceMotion] defaults to true so assertions aren't racing animations. Tests that are *about*
 * motion should pass false and drive `mainClock` themselves.
 *
 * Deliberately parallel to `src/test`'s `YattaGoldenContent`: separate source sets can't share a
 * file, and this one has no Roborazzi or Coil-determinism concerns — the instrumented suite asserts
 * semantics, not pixels.
 */
fun ComposeContentTestRule.setYattaContent(
    reduceMotion: Boolean = true,
    content: @Composable () -> Unit,
) {
    setContent {
        YattaTheme(reduceMotionOverride = reduceMotion) {
            GlassModalHost {
                content()
            }
        }
    }
}

/** Resolves a string resource the way the UI under test does, so assertions never hardcode copy. */
fun string(
    id: Int,
    vararg args: Any,
): String {
    val context = InstrumentationRegistry.getInstrumentation().targetContext as Context
    return if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
}

/**
 * Resolves a plural string resource the way the UI under test does, so assertions never hardcode
 * copy.
 */
fun pluralString(
    id: Int,
    quantity: Int,
    vararg args: Any,
): String {
    val context = InstrumentationRegistry.getInstrumentation().targetContext as Context
    return if (args.isEmpty()) {
        context.resources.getQuantityString(
            id,
            quantity,
        )
    } else {
        context.resources.getQuantityString(id, quantity, *args)
    }
}
