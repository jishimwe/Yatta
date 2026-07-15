package com.jpishimwe.yatta.ui.reader

import androidx.window.core.layout.WindowWidthSizeClass
import com.jpishimwe.yatta.model.ReadingMode

/**
 * Resolves the responsive spread⇄single default from the current window width (Pillar A of window
 * adaptivity).
 *
 * A two-page [ReadingMode.Spread] is only readable in a genuinely wide window, so the spread default
 * is driven by the *window* width size class — never device orientation, which stays "landscape"
 * even in a narrow split-screen window on a landscape-held tablet or a free-form DeX window.
 *
 * The function is deliberately pure so the whole decision is unit-testable away from Compose:
 *  - A [userPinned] mode — an explicit reader-chrome selection, or a mode persisted for this comic —
 *    is always respected; the window default never overrides it.
 *  - Continuous modes ([ReadingMode.WebtoonVertical] / [ReadingMode.ContinuousHorizontal]) are left
 *    alone; only the paged Single⇄Spread pair tracks the window width.
 *  - Otherwise [WindowWidthSizeClass.EXPANDED] (≈≥840dp, where two pages actually fit) ⇒
 *    [ReadingMode.Spread]; MEDIUM/COMPACT ⇒ [ReadingMode.Single].
 */
fun resolveReadingMode(
    width: WindowWidthSizeClass,
    current: ReadingMode,
    userPinned: Boolean,
): ReadingMode {
    if (userPinned) return current
    if (current == ReadingMode.WebtoonVertical || current == ReadingMode.ContinuousHorizontal) {
        return current
    }
    return if (width == WindowWidthSizeClass.EXPANDED) ReadingMode.Spread else ReadingMode.Single
}
