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
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton
import com.jpishimwe.yatta.ui.designsystem.clampSeedFill
import com.jpishimwe.yatta.ui.designsystem.onSeedColor
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The reader Display panel's Filters section (reader-display-panel plan Stage 2) — colour/denoise/
 * sharpen sliders and toggles, plus the Reset / "Use these filters for all comics" actions. Folded
 * in from the old standalone `FilterSheet`, which this file replaces.
 *
 * Auto-crop is **not** here — it moved next to Fit in `ReaderDisplayPanelContent` (Stage 1, task 4):
 * it's a framing decision, not a colour one.
 *
 * Reads/writes directly through [ReaderEvent.SetFilter]/[ReaderEvent.ResetFilter]/
 * [ReaderEvent.SaveFilterAsDefault] — no dedicated ViewModel, same as the rest of the panel: [spec]
 * and [onEvent] are already hoisted from `ReaderViewModel` by `LoadedReader`.
 *
 * Both bottom actions are task-panel controls ([YattaTonalButton]), never a seeded primary — that's
 * object-sheet vocabulary (`ComicSheet`/`SeriesSheet`), not this family's.
 */
@Composable
fun PageFilterSection(
    spec: PageFilterSpec,
    onEvent: (ReaderEvent) -> Unit,
    seedFill: Color,
    onSeedFill: Color,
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
            seedFill = seedFill,
        )
        FilterSliderRow(
            label = stringResource(R.string.filter_contrast),
            value = spec.contrast,
            range = -1f..1f,
            onValueChange = { onEvent(ReaderEvent.SetFilter(spec.copy(contrast = it))) },
            seedFill = seedFill,
        )
        FilterSliderRow(
            label = stringResource(R.string.filter_saturation),
            value = spec.saturation,
            range = -1f..1f,
            onValueChange = { onEvent(ReaderEvent.SetFilter(spec.copy(saturation = it))) },
            seedFill = seedFill,
        )
        FilterSliderRow(
            label = stringResource(R.string.filter_denoise),
            value = spec.denoise,
            range = 0f..1f,
            onValueChange = { onEvent(ReaderEvent.SetFilter(spec.copy(denoise = it))) },
            seedFill = seedFill,
        )
        FilterToggleRow(
            label = stringResource(R.string.filter_grayscale),
            checked = spec.grayscale,
            onToggle = { onEvent(ReaderEvent.SetFilter(spec.copy(grayscale = it))) },
            seedFill = seedFill,
            onSeedFill = onSeedFill,
        )
        FilterToggleRow(
            label = stringResource(R.string.filter_sepia),
            checked = spec.sepia,
            onToggle = { onEvent(ReaderEvent.SetFilter(spec.copy(sepia = it))) },
            seedFill = seedFill,
            onSeedFill = onSeedFill,
        )
        FilterToggleRow(
            label = stringResource(R.string.filter_sharpen),
            checked = spec.sharpen,
            onToggle = { onEvent(ReaderEvent.SetFilter(spec.copy(sharpen = it))) },
            seedFill = seedFill,
            onSeedFill = onSeedFill,
        )
        // Both buttons take weight(1f) rather than sizing to content: "Use these filters for all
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
    seedFill: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = GlassMutedColor,
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors =
                SliderDefaults.colors(
                    thumbColor = seedFill,
                    activeTrackColor = seedFill,
                    // Material's default inactive track is the *active* color at low alpha, which
                    // over a dark glass panel resolves to mud (a brown bar under an orange one).
                    // §6's CoverProgress rule — 20% white track, colored fill — is the app's own
                    // answer and reads identically over any artwork.
                    inactiveTrackColor = Color.White.copy(alpha = 0.20f),
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                ),
        )
    }
}

/**
 * One switch recipe for the panel's three toggles, which would otherwise take Material's default —
 * a solid grey unchecked track that reads as a *filled* control on glass.
 *
 * Unchecked is drawn as an outline, not a fill: on a translucent panel over artwork, tinting *with
 * darkness* survives a bright page where a white-alpha fill washes out — the reader dock's own
 * 1.05:1 lesson (polish-15).
 */
@Composable
private fun seededSwitchColors(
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
private fun FilterToggleRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    seedFill: Color,
    onSeedFill: Color,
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
                colors = seededSwitchColors(seedFill, onSeedFill),
            )
        },
        modifier = modifier.clickable { onToggle(!checked) },
    )
}

@Preview
@Composable
private fun PageFilterSectionPreview() {
    YattaTheme {
        // A real cover seed rather than the theme accent — this section only ever renders inside
        // the reader's Display panel, which is seeded (§2). Same lilac PageTracker's preview uses.
        val seedFill = clampSeedFill(Color(0xFFC49BE0))
        Surface(color = Color(0xFF1A1B1F)) {
            PageFilterSection(
                seedFill = seedFill,
                onSeedFill = onSeedColor(seedFill),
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
