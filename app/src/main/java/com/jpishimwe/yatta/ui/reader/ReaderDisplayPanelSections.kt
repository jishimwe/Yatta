package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassChoiceChip
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaShapes

// ReaderDisplayPanelContent's section building blocks, split out (reader-display-panel plan
// task 18) once that file passed the 300-line cap — the same split precedent as
// SeriesDetailScreenContent's.

/** Reading mode as a 2×2 selectable-chip group — full labels (they can breathe, unlike the fit
 * pill's four evenly-divided slots; see the plan's "why chips for mode and a pill for fit").
 *
 * [seedFill]/[onSeedFill] are the cover-seeded selection fill and its derived label color, threaded
 * from [ReaderDisplayPanelContent] — design-language §2 puts reader chrome on the cover seed, not
 * the fixed brand accent, and the page dock directly below this panel is already seeded. */
@Composable
internal fun ReadingModeChips(
    selected: ReadingMode,
    onSelect: (ReadingMode) -> Unit,
    seedFill: Color,
    onSeedFill: Color,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        maxItemsInEachRow = 2,
    ) {
        ReadingMode.entries.forEach { mode ->
            val fullName = readerModeName(mode)
            GlassChoiceChip(
                label = readerModeShortName(mode),
                selected = selected == mode,
                onClick = { onSelect(mode) },
                // The chip shows "Continuous"; TalkBack still says "Continuous horizontal".
                modifier = Modifier.weight(1f).semantics { contentDescription = fullName },
                selectedColor = seedFill,
                onSelectedColor = onSeedFill,
            )
        }
    }
}

/**
 * Trims the page's white/black scanner margins — a framing decision, not a colour one, so it sits
 * next to Fit rather than in the filter panel one level down.
 *
 * A plain [Row], not the [ListItem] the filter panel's own toggles use: `ListItem` enforces a 56 dp
 * minimum and `bodyLarge`, which inside a 340 dp cluster makes this single switch the tallest and
 * loudest thing on the surface — taller than the four-up fit pill it sits under. Here it matches
 * the chips' own `labelLarge`.
 */
@Composable
internal fun AutoCropRow(
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    seedFill: Color,
    onSeedFill: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(YattaShapes.button)
                .clickable { onToggle(!checked) }
                .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.filter_auto_crop),
            style = MaterialTheme.typography.labelLarge,
            color = GlassContentColor,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = seededSwitchColors(seedFill, onSeedFill),
        )
    }
}

/**
 * One switch recipe for every toggle in the panel — auto-crop up top and the three filter toggles
 * below, which would otherwise disagree (Material's default unchecked track is a solid grey slab
 * that reads as a filled control on glass).
 *
 * Unchecked is drawn as an outline, not a fill: on a translucent panel over artwork, tinting *with
 * darkness* survives a bright page where a white-alpha fill washes out — the reader dock's own
 * 1.05:1 lesson (polish-15).
 */
@Composable
internal fun seededSwitchColors(
    seedFill: Color,
    onSeedFill: Color,
): SwitchColors =
    SwitchDefaults.colors(
        checkedTrackColor = seedFill,
        checkedThumbColor = onSeedFill,
        checkedBorderColor = Color.Transparent,
        uncheckedTrackColor = Color.Black.copy(alpha = 0.30f),
        uncheckedThumbColor = GlassContentColor.copy(alpha = 0.7f),
        uncheckedBorderColor = GlassBorderColor,
    )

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

/** The 2×2 grid's short faces — the full [readerModeName] strings don't fit two-per-row at the
 * cluster's 340 dp, and the full name is what the chip's `contentDescription` carries anyway. */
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

/** The fit pill's short face — "Width"/"Height"/"Screen"/"Smart". [YattaSlidingPillToggle] divides
 * its width evenly across four options, so the full [readerFitModeName] strings would overflow a
 * ~320dp panel; the toggle's `contentDescription` (built from `reader_toggle_semantics`) pairs this
 * with the group label so TalkBack still hears the full name. */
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
