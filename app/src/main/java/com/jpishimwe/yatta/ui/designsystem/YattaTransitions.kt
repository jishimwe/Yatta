package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable

/**
 * Canned transition combinations built from [Motion] tokens (motion-grounding §0) — the app's
 * route/overlay/chrome motion lives here once instead of being hand-rolled at each call site.
 */
object YattaTransitions {
    /**
     * Route enter/exit (library ↔ series detail, etc.) — a fast, quiet fade-through (§0.3). The
     * shared element is the only spatial actor in a route change, so this never scales or slides.
     * It is already a short [Motion.effects] fade, so it needs no separate reduced-motion branch:
     * that fade *is* rule 6's degraded form. `NavHost`'s enter/exit lambdas aren't `@Composable`,
     * so [LocalReducedMotion] isn't reachable here anyway.
     */
    val routeEnter: EnterTransition = fadeIn(Motion.effects)
    val routeExit: ExitTransition = fadeOut(Motion.effects)
    val routePopEnter: EnterTransition = routeEnter
    val routePopExit: ExitTransition = routeExit

    /**
     * Reader overlay open/close — the black backdrop fades independently of the shared-element
     * flight (§2), so the two spatial systems never move the same pixels at once. Same fast fade
     * as [routeEnter]/[routeExit] for the same reason.
     */
    val overlayEnter: EnterTransition = fadeIn(Motion.effects)
    val overlayExit: ExitTransition = fadeOut(Motion.effects)

    /**
     * Chrome (reader top bar, page dock) fade + slide. Spatial motion, so — unlike the route/
     * overlay transitions above — it degrades under [LocalReducedMotion] to a plain fade with no
     * slide, matching the sanctioned §0.6 fallback already used by `ReaderTopBar`.
     */
    @Composable
    fun chromeIn(initialOffsetY: (fullHeight: Int) -> Int = { -it }): EnterTransition {
        val reducedMotion = LocalReducedMotion.current
        return if (reducedMotion) {
            fadeIn(tween(150))
        } else {
            fadeIn(Motion.effects) + slideInVertically(Motion.spatialIntOffset, initialOffsetY)
        }
    }

    @Composable
    fun chromeOut(targetOffsetY: (fullHeight: Int) -> Int = { -it }): ExitTransition {
        val reducedMotion = LocalReducedMotion.current
        return if (reducedMotion) {
            fadeOut(tween(150))
        } else {
            fadeOut(Motion.effects) + slideOutVertically(Motion.spatialIntOffset, targetOffsetY)
        }
    }
}
