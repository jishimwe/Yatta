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

    /**
     * [SharedTransitionScope.BoundsTransform] target for cover flights — see [CoverSharedElement] —
     * and [AnchoredGlassSheet]'s grow-from-anchor settle.
     *
     * Needs an explicit [visibilityThreshold][spring]: a bare `spring<Rect>()` falls back to
     * [Spring.DefaultDisplacementThreshold] (0.01) applied to *every* vector component regardless of
     * the type's natural units. For a screen-space [Rect] whose coordinates run into the hundreds or
     * thousands of pixels, 0.01px is imperceptible but still technically "not arrived" — the spring
     * keeps sampling for a long, invisible tail after it already looks settled, which also delays
     * whatever awaits the `animate()` call (e.g. a dismiss's `onDismiss()`) well past the point the
     * motion is done. 0.5px per side is below any real display's precision, so it can only ever
     * trim dead tail, never visible motion.
     */
    val spatialRect: SpringSpec<Rect> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = SPATIAL_STIFFNESS,
            visibilityThreshold = Rect(0.5f, 0.5f, 0.5f, 0.5f),
        )

    /**
     * [spatialRect]'s dismissal counterpart — an anchored modal collapsing back to the object it
     * grew from. Stiffer on purpose: an exit travels the same distance as the entry but nobody is
     * waiting to *read* the result, so entry-speed on the way out reads as the sheet overstaying.
     * Same visibility threshold, for the reason [spatialRect] documents — doubly so here, since the
     * caller's `onDismiss` waits on this animation returning.
     */
    val exitRect: SpringSpec<Rect> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 500f,
            visibilityThreshold = Rect(0.5f, 0.5f, 0.5f, 0.5f),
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
