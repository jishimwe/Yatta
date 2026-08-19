package com.jpishimwe.yatta.ui.reader

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.YattaIcons

// The names behind the Display cluster's two segmented controls. Each option has two faces: a
// **short** one the selected segment shows, and a **full** one TalkBack hears — an icon-only
// segment must never be a silent control, and "Continuous" on a 44 dp lozenge must never be the
// only thing that exists.

/** `internal`, not `private` — reused by `SettingsSheetContent`'s reading-mode default control
 * (#36), the same `GlassSegmentedControl` call shape `ReaderDisplayPanelContent` uses here. */
@Composable
internal fun readerModeIcon(mode: ReadingMode) =
    when (mode) {
        ReadingMode.Single -> YattaIcons.ModeSingle
        ReadingMode.Spread -> YattaIcons.ModeSpread
        ReadingMode.WebtoonVertical -> YattaIcons.ModeWebtoon
        ReadingMode.ContinuousHorizontal -> YattaIcons.ModeContinuous
    }

@Composable
internal fun readerModeName(mode: ReadingMode): String =
    stringResource(
        when (mode) {
            ReadingMode.Single -> R.string.reader_mode_single
            ReadingMode.Spread -> R.string.reader_mode_spread
            ReadingMode.WebtoonVertical -> R.string.reader_mode_webtoon
            ReadingMode.ContinuousHorizontal -> R.string.reader_mode_horizontal
        },
    )

@Composable
internal fun readerModeShortName(mode: ReadingMode): String =
    stringResource(
        when (mode) {
            ReadingMode.Single -> R.string.reader_mode_single_short
            ReadingMode.Spread -> R.string.reader_mode_spread_short
            ReadingMode.WebtoonVertical -> R.string.reader_mode_webtoon_short
            ReadingMode.ContinuousHorizontal -> R.string.reader_mode_horizontal_short
        },
    )

@Composable
internal fun readerFitModeName(fit: FitMode): String =
    stringResource(
        when (fit) {
            FitMode.Width -> R.string.reader_fit_width
            FitMode.Height -> R.string.reader_fit_height
            FitMode.Screen -> R.string.reader_fit_screen
            FitMode.Smart -> R.string.reader_fit_smart
        },
    )

@Composable
internal fun readerFitModeShortName(fit: FitMode): String =
    stringResource(
        when (fit) {
            FitMode.Width -> R.string.reader_fit_width_short
            FitMode.Height -> R.string.reader_fit_height_short
            FitMode.Screen -> R.string.reader_fit_screen_short
            FitMode.Smart -> R.string.reader_fit_smart_short
        },
    )
