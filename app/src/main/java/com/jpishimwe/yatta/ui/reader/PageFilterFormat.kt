package com.jpishimwe.yatta.ui.reader

import kotlin.math.roundToInt

/**
 * The readout beside a filter slider — the thing that lets the slider stop needing a caption above
 * it and start reading as an instrument.
 *
 * Pure, and deliberately not `@Composable`: it is the one piece of real logic in the filter panel,
 * and the codebase's own split (`comicSheetReadState` beside `comicSheetReadLabel`) exists so that
 * logic like this is reachable from a plain JUnit test.
 *
 * [bipolar] is true for the −1..1 adjustments (brightness, contrast, saturation), where the sign
 * carries meaning and neutral is the middle. Denoise is 0..1, where a sign would be noise.
 *
 * Neutral prints as a bare `0`, not `0%`: at rest all four readouts should be the quietest thing in
 * the row, and a column of `0%` reads as data when it should read as "untouched".
 *
 * The negative sign is U+2212 MINUS, not a hyphen — it is drawn to the same width as `+`, so a
 * tabular-nums column does not twitch as a value crosses zero.
 */
fun filterValueLabel(
    value: Float,
    bipolar: Boolean,
): String {
    val percent = (value * 100).roundToInt()
    return when {
        percent == 0 -> "0"
        !bipolar -> "$percent%"
        percent > 0 -> "+$percent%"
        else -> "−${-percent}%"
    }
}
