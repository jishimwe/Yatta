package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape

/**
 * When non-null, names the `comic-cover-*` key currently flying into the reader overlay so the
 * launching card inside `NavHost` yields visibility to the reader's `CoverOverlay` and restores
 * once the hand-off finishes.
 */
internal val LocalReaderOpeningKey = compositionLocalOf<String?> { null }

/**
 * The single shared-element endpoint for cover art (motion-grounding §1). Every flight — library
 * grid, series header, hero cover thumb, reader cover overlay — converges here instead of each
 * site hand-rolling its own `with(sharedTransitionScope) { sharedElement(...) }` block, which is
 * how the corner-pop bug happened: a resting `.clip()` on a parent Box doesn't travel with the
 * overlay-rendered flight, only `clipInOverlayDuringTransition` does.
 *
 * Applies [Motion.spatialRect] as the bounds transform and clips the in-flight overlay to [shape]
 * (§0.4), then applies the same [shape] as the resting clip *after* the shared element — so rest
 * and flight are provably the same shape, by construction, rather than by two call sites agreeing.
 *
 * `comic-cover-*` keys bridge the `NavHost` ↔ reader-overlay boundary, where both sides live in
 * separate `AnimatedContent` trees, so they use `sharedElementWithCallerManagedVisibility` driven
 * by [LocalReaderOpeningKey]. `series-cover-*` keys live inside `NavHost` and keep using
 * `animatedVisibilityScope`.
 *
 * No-ops to a plain [Modifier.clip] when [key] is null, either transition scope is missing (no
 * `SharedTransitionLayout`/`AnimatedVisibilityScope` in the current composition), or reduced
 * motion is on (§0.6) — the two flying screens still need clipped art, they just don't fly.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.coverSharedElement(
    key: Any?,
    shape: Shape = YattaShapes.cover,
): Modifier {
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current
    val reducedMotion = LocalReducedMotion.current
    val isComicCover = key is String && key.startsWith("comic-cover-")

    if (key == null ||
        sharedTransitionScope == null ||
        reducedMotion ||
        (!isComicCover && animatedVisibilityScope == null)
    ) {
        return this.clip(shape)
    }

    return with(sharedTransitionScope) {
        if (isComicCover) {
            val hiddenKey = LocalReaderOpeningKey.current
            this@coverSharedElement
                .sharedElementWithCallerManagedVisibility(
                    sharedContentState = rememberSharedContentState(key = key),
                    visible = key != hiddenKey,
                    boundsTransform = { _, _ -> Motion.spatialRect },
                    clipInOverlayDuringTransition = OverlayClip(shape),
                ).clip(shape)
        } else {
            this@coverSharedElement
                .sharedElement(
                    sharedContentState = rememberSharedContentState(key = key),
                    animatedVisibilityScope = animatedVisibilityScope!!,
                    boundsTransform = { _, _ -> Motion.spatialRect },
                    clipInOverlayDuringTransition = OverlayClip(shape),
                ).clip(shape)
        }
    }
}
