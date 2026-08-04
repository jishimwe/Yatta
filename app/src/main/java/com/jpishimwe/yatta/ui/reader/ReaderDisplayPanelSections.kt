package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.GlassChoiceChip
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.Spacing

// ReaderDisplayPanelContent's section building blocks, split out (reader-display-panel plan
// task 18) once that file passed the 300-line cap — the same split precedent as
// SeriesDetailScreenContent's.

/** Reading mode as a 2×2 selectable-chip group — full labels (they can breathe, unlike the fit
 * pill's four evenly-divided slots; see the plan's "why chips for mode and a pill for fit"). */
@Composable
internal fun ReadingModeChips(
    selected: ReadingMode,
    onSelect: (ReadingMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        maxItemsInEachRow = 2,
    ) {
        ReadingMode.entries.forEach { mode ->
            GlassChoiceChip(
                label = readerModeName(mode),
                selected = selected == mode,
                onClick = { onSelect(mode) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Trims the page's white/black scanner margins — a framing decision, not a colour one, so it sits
 * next to Fit rather than inside [PageFilterSection] below. Same [ListItem] recipe that section's
 * own toggle rows use. */
@Composable
internal fun AutoCropRow(
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        colors =
            ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = GlassContentColor,
            ),
        headlineContent = { Text(stringResource(R.string.filter_auto_crop)) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onToggle,
                colors =
                    SwitchDefaults.colors(
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                    ),
            )
        },
        modifier = modifier.clickable { onToggle(!checked) },
    )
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
