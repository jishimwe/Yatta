package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Named spring specs for all motion. Uses plain springs — no experimental annotation required.
 * Values are tuned to match MotionScheme.expressive() defaults (stiffness ~300 for spatial,
 * ~400 for effects), so adopting the stable motionScheme later is a no-op for callers.
 *
 * All motion code also reads LocalReducedMotion: when the system animator scale is 0, the caller
 * must collapse to instant or a short fade — this token object does not enforce that itself.
 *
 * Rule of thumb (motion-grounding §0): anything that moves or resizes is [spatial] (or one of its
 * typed variants below); fades and color are [effects]; micro-feedback is [fast]. Every call site
 * that needs a typed spec belongs here, not hand-rolled locally — that is the whole point of
 * having one file to tune.
 */
object Motion {
    private const val SPATIAL_STIFFNESS = 300f
    private const val EFFECTS_STIFFNESS = 400f

    /** Cover shared-element, pager pop-in, route enter/exit. */
    val spatial: SpringSpec<Float> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = SPATIAL_STIFFNESS,
        )

    /** Chrome fade-in/out, overlay cross-fades, drawer open/close. */
    val effects: SpringSpec<Float> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = EFFECTS_STIFFNESS,
        )

    /** Mode switches, button presses, quick UI responses. */
    val fast: SpringSpec<Float> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        )

    /** [fast]'s Dp variant — page-tracker scrub rail thickness. */
    val fastDp: SpringSpec<Dp> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        )

    /** [SharedTransitionScope.BoundsTransform] target for cover flights — see [CoverSharedElement]. */
    val spatialRect: SpringSpec<Rect> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = SPATIAL_STIFFNESS,
        )

    /** Slides — chrome in/out, anything else that translates rather than fades. */
    val spatialIntOffset: SpringSpec<IntOffset> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = SPATIAL_STIFFNESS,
        )

    /** Size interpolation paired with effects-speed fades. */
    val effectsIntSize: SpringSpec<IntSize> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = EFFECTS_STIFFNESS,
        )

    /** Color settles — cover-seed arrival (glow/dots/CTA moving through color space together). */
    val effectsColor: SpringSpec<Color> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = EFFECTS_STIFFNESS,
        )
}
