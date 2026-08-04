package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The page filter task panel (`YattaActionSheet` — see the design-language task-panel family, not
 * an object sheet: this is a job you complete, not a thing you act on). Entry point is the
 * "Filters…" row in [ReaderTopBar]'s overflow menu.
 *
 * Reads/writes directly through [ReaderEvent.SetFilter]/[ReaderEvent.ResetFilter]/
 * [ReaderEvent.SaveFilterAsDefault] — no dedicated ViewModel, same as [PageActionsSheet]: [spec]
 * and [onEvent] are already hoisted from [ReaderViewModel] by [LoadedReader].
 *
 * Both bottom actions are task-panel controls ([YattaTonalButton]), never a seeded primary — that's
 * object-sheet vocabulary (`ComicSheet`/`SeriesSheet`), not this family's.
 */
@Composable
fun FilterSheet(
    spec: PageFilterSpec,
    onEvent: (ReaderEvent) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
) {
    YattaActionSheet(
        title = stringResource(R.string.reader_filters_title),
        onDismiss = onDismiss,
        modifier = modifier,
        anchor = anchor,
    ) {
        FilterSheetContent(spec = spec, onEvent = onEvent)
    }
}

@Composable
fun FilterSheetContent(
    spec: PageFilterSpec,
    onEvent: (ReaderEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        FilterSliderRow(
            label = stringResource(R.string.filter_brightness),
            value = spec.brightness,
            range = -1f..1f,
            onValueChange = { onEvent(ReaderEvent.SetFilter(spec.copy(brightness = it))) },
        )
        FilterSliderRow(
            label = stringResource(R.string.filter_contrast),
            value = spec.contrast,
            range = -1f..1f,
            onValueChange = { onEvent(ReaderEvent.SetFilter(spec.copy(contrast = it))) },
        )
        FilterSliderRow(
            label = stringResource(R.string.filter_saturation),
            value = spec.saturation,
            range = -1f..1f,
            onValueChange = { onEvent(ReaderEvent.SetFilter(spec.copy(saturation = it))) },
        )
        FilterSliderRow(
            label = stringResource(R.string.filter_denoise),
            value = spec.denoise,
            range = 0f..1f,
            onValueChange = { onEvent(ReaderEvent.SetFilter(spec.copy(denoise = it))) },
        )
        FilterToggleRow(
            label = stringResource(R.string.filter_grayscale),
            checked = spec.grayscale,
            onToggle = { onEvent(ReaderEvent.SetFilter(spec.copy(grayscale = it))) },
        )
        FilterToggleRow(
            label = stringResource(R.string.filter_sepia),
            checked = spec.sepia,
            onToggle = { onEvent(ReaderEvent.SetFilter(spec.copy(sepia = it))) },
        )
        FilterToggleRow(
            label = stringResource(R.string.filter_sharpen),
            checked = spec.sharpen,
            onToggle = { onEvent(ReaderEvent.SetFilter(spec.copy(sharpen = it))) },
        )
        FilterToggleRow(
            label = stringResource(R.string.filter_auto_crop),
            checked = spec.autoCrop,
            onToggle = { onEvent(ReaderEvent.SetFilter(spec.copy(autoCrop = it))) },
        )
        // Both buttons take weight(1f) rather than sizing to content: "Set as default for all
        // comics" is a long label, and two content-sized buttons side by side overflow a narrow
        // sheet (split-screen, or a phone-width window). Equal halves cannot overflow — the label
        // wraps inside its own half instead. This is the polish-18 lesson (a Row sibling starved by
        // its neighbour's width) applied before it bites rather than after.
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.sm, bottom = Spacing.sm),
        ) {
            YattaTonalButton(
                text = stringResource(R.string.filter_reset),
                onClick = { onEvent(ReaderEvent.ResetFilter) },
                modifier = Modifier.weight(1f),
            )
            YattaTonalButton(
                text = stringResource(R.string.filter_save_as_default),
                onClick = { onEvent(ReaderEvent.SaveFilterAsDefault) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FilterSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = GlassContentColor,
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors =
                SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                ),
        )
    }
}

@Composable
private fun FilterToggleRow(
    label: String,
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
        headlineContent = { Text(label) },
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

@Preview
@Composable
private fun FilterSheetContentPreview() {
    YattaTheme {
        Surface(color = Color(0xFF1A1B1F)) {
            FilterSheetContent(
                spec =
                    PageFilterSpec(
                        grayscale = false,
                        brightness = 0.15f,
                        contrast = -0.1f,
                        saturation = 0.2f,
                        denoise = 0.3f,
                        sharpen = true,
                    ),
                onEvent = {},
            )
        }
    }
}
