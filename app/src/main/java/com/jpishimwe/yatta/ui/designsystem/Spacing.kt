package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.ui.unit.dp

object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp
}

/**
 * Caps the library hero's width on very wide / external-monitor windows (window-adaptivity Pillar D,
 * Task 9a) so a short title doesn't climb `HeroPosterTitle`'s ladder to a marooned top rung. 1800 is
 * the smallest round dp value strictly above the Tab S11 Ultra's own full-screen landscape width —
 * 1848 × 2960 px at density 1.75 is ~1056 × 1691 dp ([[hero-marquee-plan]]; the same figure
 * `rememberHeroHeight`'s KDoc quotes) — so the cap is a provable no-op in every configuration of the
 * device the hero was actually tuned on (portrait, landscape, both split-screen fractions) and only
 * engages on an external DeX display wider than the tablet itself.
 */
val MaxContentWidth = 1800.dp
