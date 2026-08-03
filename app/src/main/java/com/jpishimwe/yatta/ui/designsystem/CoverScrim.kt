package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Height of the transparent → [CoverScrimTopAlpha] ramp painted directly above an overlay cover
 * title. Fixed in **dp, not as a gradient fraction**: the title strip's own height varies with
 * line count, the optional inline progress bar, and font scale, so a fractional ramp would slide
 * down into the text exactly when the text needs the scrim most.
 */
internal val CoverScrimRampHeight = 32.dp

/**
 * Scrim alpha at the point an overlay title begins — the floor for every pixel a glyph can land on.
 *
 * White text over `Black.copy(alpha = a)` composited over **pure white** artwork (the worst case;
 * manga covers hit it routinely) clears WCAG AA iff `a >= 0.535`: AA needs relative luminance
 * `L <= 1.05/4.5 - 0.05 = 0.1833`, which inverts through sRGB gamma to a composite grey of
 * `0.4653`, i.e. `a = 1 - 0.4653`. 0.62 buys ~38% headroom over that floor (6.21:1) to absorb
 * antialiased glyph edges. Locked by `CoverScrimTest`.
 */
internal val CoverScrimTopAlpha = 0.62f

/** Scrim alpha at the card's bottom edge. Deepens downward so the card reads as grounded and the
 * seeded inline progress bar has something dark to sit on; also clears AA on its own. */
internal val CoverScrimBottomAlpha = 0.88f

/** The transparent → [CoverScrimTopAlpha] ramp. Fades the scrim in above the title so no glyph is
 * ever painted on a partly-transparent scrim — see [CoverScrimRampHeight]. */
@Composable
internal fun CoverScrimRamp(modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(CoverScrimRampHeight)
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    1f to Color.Black.copy(alpha = CoverScrimTopAlpha),
                ),
            ),
    )
}

/** Background for the title block itself: [CoverScrimTopAlpha] → [CoverScrimBottomAlpha]. Both
 * endpoints clear AA, so the strip's variable height cannot affect the guarantee. */
internal fun coverTitleScrimBrush(): Brush =
    Brush.verticalGradient(
        0f to Color.Black.copy(alpha = CoverScrimTopAlpha),
        1f to Color.Black.copy(alpha = CoverScrimBottomAlpha),
    )
