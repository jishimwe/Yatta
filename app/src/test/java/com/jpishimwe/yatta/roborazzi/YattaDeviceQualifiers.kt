package com.jpishimwe.yatta.roborazzi

import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers

/**
 * The three size classes hand-written screen goldens are pinned at (test-layer-plan.md Task 1) —
 * tablet landscape is the primary target (Yatta ships tablet-first, and the reference device is a
 * Galaxy Tab S11 Ultra), tablet portrait is the secondary tablet orientation, and phone is the
 * adaptive lower bound ([[window-adaptivity-plan]]'s compact width class).
 *
 * Built on Roborazzi's own [RobolectricDeviceQualifiers] rather than hand-typed qualifier strings,
 * per the plan's "use RobolectricDeviceQualifiers for sizing." `@Config(qualifiers = ...)` is an
 * annotation argument, so every value here has to be a compile-time constant — that rules out
 * deriving [TABLET_PORTRAIT] from [TABLET_LANDSCAPE] at runtime by swapping its `w`/`h` tokens, so
 * it's spelled out by hand below instead, with the derivation left in a comment so it stays
 * traceable to the same source device rather than reading as an arbitrary second literal.
 */
object YattaDeviceQualifiers {
    /** `w1280dp-h800dp` at xhdpi — matches this project's own `pixelTabletApi34` GMD profile
     * (`app/build.gradle.kts`), which is also sized "Pixel Tablet". */
    const val TABLET_LANDSCAPE = RobolectricDeviceQualifiers.PixelTablet

    /** [RobolectricDeviceQualifiers] ships no portrait tablet constant — this is
     * [TABLET_LANDSCAPE]'s own qualifier string, `"w1280dp-h800dp-large-notlong-notround-any-xhdpi-
     * keyshidden-nonav"`, with the `w`/`h` values swapped, i.e. the same physical device rotated. */
    const val TABLET_PORTRAIT = "w800dp-h1280dp-large-notlong-notround-any-xhdpi-keyshidden-nonav"

    /** `w411dp-h914dp` at 420dpi — a compact phone, well below the 600dp width-class boundary. */
    const val PHONE = RobolectricDeviceQualifiers.Pixel6
}
