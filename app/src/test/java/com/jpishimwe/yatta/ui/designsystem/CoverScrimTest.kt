package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** WCAG's normal-text contrast floor — named so the assertions below read as "clears the
 * documented standard," not "clears 4.5 for no stated reason." */
private const val WCAG_AA_NORMAL_TEXT = 4.5f

/**
 * Locks the pure math behind [CoverScrimTopAlpha] / [CoverScrimBottomAlpha] — a token test, not a
 * geometry test. [CoverCardOverlayContrastTest] is what proves the *geometry* actually delivers the
 * guarantee at real render time (the ramp landing above the text rather than through it); this
 * class only pins the two alpha values themselves, composited over the worst-case (pure white)
 * background, so a future edit that quietly walks either token back toward the old, broken defaults
 * fails here immediately, without needing a Robolectric render to notice.
 */
class CoverScrimTest {
    @Test
    fun `top alpha clears AA for white text over white artwork`() {
        val composited = Color.Black.copy(alpha = CoverScrimTopAlpha).compositeOver(Color.White)
        val ratio = contrastRatio(Color.White, composited)

        assertTrue(ratio >= WCAG_AA_NORMAL_TEXT, "expected >= $WCAG_AA_NORMAL_TEXT, got $ratio")
    }

    @Test
    fun `bottom alpha clears AA and never goes lighter than the top`() {
        val composited = Color.Black.copy(alpha = CoverScrimBottomAlpha).compositeOver(Color.White)
        val ratio = contrastRatio(Color.White, composited)

        assertTrue(ratio >= WCAG_AA_NORMAL_TEXT, "expected >= $WCAG_AA_NORMAL_TEXT, got $ratio")
        // The ramp only ever deepens — the bottom endpoint must never be lighter than the top one.
        assertTrue(
            CoverScrimBottomAlpha >= CoverScrimTopAlpha,
            "bottom alpha ($CoverScrimBottomAlpha) must be >= top alpha ($CoverScrimTopAlpha)",
        )
    }
}
