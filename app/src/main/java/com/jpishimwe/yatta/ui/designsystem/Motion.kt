package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring

/**
 * Named spring specs for all motion. Uses plain springs — no experimental annotation required.
 * Values are tuned to match MotionScheme.expressive() defaults (stiffness ~300 for spatial,
 * ~400 for effects), so adopting the stable motionScheme later is a no-op for callers.
 *
 * All motion code also reads LocalReducedMotion: when the system animator scale is 0, the caller
 * must collapse to instant or a short fade — this token object does not enforce that itself.
 */
object Motion {
    /** Cover shared-element, pager pop-in, route enter/exit. */
    val spatial: SpringSpec<Float> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 300f,
        )

    /** Chrome fade-in/out, overlay cross-fades, drawer open/close. */
    val effects: SpringSpec<Float> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 400f,
        )

    /** Mode switches, button presses, quick UI responses. */
    val fast: SpringSpec<Float> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        )
}
