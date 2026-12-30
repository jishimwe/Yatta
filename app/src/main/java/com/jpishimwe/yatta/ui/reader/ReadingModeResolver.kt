package com.jpishimwe.yatta.ui.reader

import androidx.window.core.layout.WindowSizeClass
import com.jpishimwe.yatta.model.ReadingMode

/**
 * Resolves the responsive spread⇄single default from the current window geometry (Pillar A of window
 * adaptivity).
 *
 * Two portrait comic pages side by side only read well in a window that is both wide *and*
 * landscape-shaped, so the spread default needs two signals — never device orientation, which stays
 * "landscape" even in a narrow split-screen window on a landscape-held tablet or a free-form DeX
 * window:
 *  - [windowSizeClass] is the *window* width size class.
 *    [WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND] (≈≥840dp) is the "wide enough for two pages"
 *    gate; a narrow split-screen window never reaches it.
 *  - [isLandscape] is the window aspect (wider than tall). A very large tablet is EXPANDED-width even
 *    in portrait (e.g. a ~1056dp-wide Tab S11 Ultra held upright); without this gate it would show a
 *    cramped two-up in portrait, so a portrait-shaped window stays [ReadingMode.Single].
 *
 * The function is deliberately pure so the whole decision is unit-testable away from Compose:
 *  - A [userPinned] mode — an explicit reader-chrome selection, or a mode persisted for this comic —
 *    is always respected; the window default never overrides it.
 *  - Continuous modes ([ReadingMode.WebtoonVertical] / [ReadingMode.ContinuousHorizontal]) are left
 *    alone; only the paged Single⇄Spread pair tracks the window.
 *  - Otherwise an EXPANDED *and* landscape window ⇒ [ReadingMode.Spread]; anything else ⇒
 *    [ReadingMode.Single].
 */
fun resolveReadingMode(
    windowSizeClass: WindowSizeClass,
    isLandscape: Boolean,
    current: ReadingMode,
    userPinned: Boolean,
): ReadingMode {
    if (userPinned) return current
    if (current == ReadingMode.WebtoonVertical || current == ReadingMode.ContinuousHorizontal) {
        return current
    }
    val fitsTwoPages =
        isLandscape &&
            windowSizeClass.isWidthAtLeastBreakpoint(
                WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND,
            )
    return if (fitsTwoPages) ReadingMode.Spread else ReadingMode.Single
}
