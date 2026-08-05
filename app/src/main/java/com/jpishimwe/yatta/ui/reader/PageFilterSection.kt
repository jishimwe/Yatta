package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.ui.designsystem.GlassToggleChip
import com.jpishimwe.yatta.ui.designsystem.SheetIconButton
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton
import com.jpishimwe.yatta.ui.designsystem.clampSeedFill
import com.jpishimwe.yatta.ui.designsystem.onSeedColor
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The page filters — brightness/contrast/saturation/denoise, three treatment toggles, and the
 * reset / use-for-all pair. Auto-crop is **not** here: it is a framing decision, not a colour one,
 * and lives beside Fit in `ReaderDisplayPanelContent`.
 *
 * Built as a **control strip, not a settings list**. Each adjustment is one row of
 * `label · track · value`: the label sits *beside* the control rather than stacked above it, and
 * the readout means the row states what it is doing without a caption having to. Stacked captions
 * over full-width controls are what made this panel's parent read as a settings form through three
 * rebuilds (see [[reader-display-panel-design]]); the same anatomy was still sitting here one level
 * down.
 *
 * The three treatments are [GlassToggleChip]s in a single row rather than three Material
 * `ListItem`s with switches — 36 dp instead of 168 dp, and a lit chip says "on" in the same language
 * as the seeded lozenge in the panel above.
 *
 * Reads/writes directly through [ReaderEvent.SetFilter]/[ReaderEvent.ResetFilter]/
 * [ReaderEvent.SaveFilterAsDefault] — no dedicated ViewModel: [spec] and [onEvent] are already
 * hoisted from `ReaderViewModel` by `LoadedReader`.
 */
@Composable
fun PageFilterSection(
    spec: PageFilterSpec,
    onEvent: (ReaderEvent) -> Unit,
    seedFill: Color,
    onSeedFill: Color,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .padding(top = Spacing.md, bottom = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        FilterSliderRow(
            label = stringResource(R.string.filter_brightness),
            value = spec.brightness,
            bipolar = true,
            onValueChange = { onEvent(ReaderEvent.SetFilter(spec.copy(brightness = it))) },
            seedFill = seedFill,
        )
        FilterSliderRow(
            label = stringResource(R.string.filter_contrast),
            value = spec.contrast,
            bipolar = true,
            onValueChange = { onEvent(ReaderEvent.SetFilter(spec.copy(contrast = it))) },
            seedFill = seedFill,
        )
        FilterSliderRow(
            label = stringResource(R.string.filter_saturation),
            value = spec.saturation,
            bipolar = true,
            onValueChange = { onEvent(ReaderEvent.SetFilter(spec.copy(saturation = it))) },
            seedFill = seedFill,
        )
        FilterSliderRow(
            label = stringResource(R.string.filter_denoise),
            value = spec.denoise,
            bipolar = false,
            onValueChange = { onEvent(ReaderEvent.SetFilter(spec.copy(denoise = it))) },
            seedFill = seedFill,
        )

        // Treatments left, close right — the same row shape the Display panel uses, so the ✕ costs
        // no height of its own. It rides with the chips rather than with the two buttons below
        // because those need every dp they can get: sharing a row with a 40 dp close made
        // "Use for all comics" wrap to two lines and left the pair visibly uneven.
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                GlassToggleChip(
                    label = stringResource(R.string.filter_grayscale),
                    checked = spec.grayscale,
                    onCheckedChange = { onEvent(ReaderEvent.SetFilter(spec.copy(grayscale = it))) },
                    selectedColor = seedFill,
                    onSelectedColor = onSeedFill,
                )
                GlassToggleChip(
                    label = stringResource(R.string.filter_sepia),
                    checked = spec.sepia,
                    onCheckedChange = { onEvent(ReaderEvent.SetFilter(spec.copy(sepia = it))) },
                    selectedColor = seedFill,
                    onSelectedColor = onSeedFill,
                )
                GlassToggleChip(
                    label = stringResource(R.string.filter_sharpen),
                    checked = spec.sharpen,
                    onCheckedChange = { onEvent(ReaderEvent.SetFilter(spec.copy(sharpen = it))) },
                    selectedColor = seedFill,
                    onSelectedColor = onSeedFill,
                )
            }
            SheetIconButton(
                icon = YattaIcons.Close,
                contentDescription = stringResource(R.string.metadata_edit_close_desc),
                onClick = onDismiss,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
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

@Preview(widthDp = 420)
@Composable
private fun PageFilterSectionPreview() {
    YattaTheme {
        // A real cover seed rather than the theme accent — this section only ever renders inside
        // the reader's filter panel, which is seeded (§2). Same lilac PageTracker's preview uses.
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
                        saturation = 0f,
                        denoise = 0.3f,
                        sharpen = true,
                    ),
                onEvent = {},
                onDismiss = {},
            )
        }
    }
}
