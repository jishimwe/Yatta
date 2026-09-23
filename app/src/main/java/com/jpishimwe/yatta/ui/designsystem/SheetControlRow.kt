package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * One setting: **its name on the left, its control on the right, on the same line.**
 *
 * The alternative — a [SheetGroupLabel] stacked over a full-width control — is the captioned-row
 * anatomy design-language §6 was written to retire, and a caption promoted to section weight is
 * still a caption. `ui/reader/PageFilterSection.kt` is the precedent this copies: "the label sits
 * *beside* the control rather than stacked above it", which is what lets a control that cannot state
 * its own **subject** ([GlassSegmentedControl] reads `LTR`, not "reading direction") still say what
 * it is, without spending a whole line of prose above it to do so.
 *
 * That leaves [SheetGroupLabel] for what it is actually for — the two or three real *sections* of a
 * panel — rather than for naming individual controls.
 *
 * The label and the control are weighted rather than sized, so every row on a surface lines up on
 * the same internal column and the control's width stays constant across selections (what
 * [GlassSegmentedControl]'s KDoc requires: sizing to content would reflow the panel every time the
 * selection changed). The control gets the larger share — it is the part with a minimum below which
 * it becomes unreadable, where the label can wrap.
 */
@Composable
fun SheetControlRow(
    label: String,
    modifier: Modifier = Modifier,
    control: @Composable () -> Unit,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            // bodyLarge/GlassContentColor is `ListItem`'s headline treatment, so a control row and
            // a SheetToggleRow / storage row on the same surface read at one weight.
            style = MaterialTheme.typography.bodyLarge,
            color = GlassContentColor,
            modifier = Modifier.weight(LabelWeight),
        )
        Box(modifier = Modifier.weight(ControlWeight)) { control() }
    }
}

private val LabelWeight = 1f
private val ControlWeight = 1.5f

@Preview
@Composable
private fun SheetControlRowPreview() {
    YattaTheme {
        Box(modifier = Modifier.background(Color(0xFF1A1B1F))) {
            SheetControlRow(label = "Reading direction") {
                Text(
                    text = "LTR",
                    style = MaterialTheme.typography.bodyLarge,
                    color = GlassContentColor,
                )
            }
        }
    }
}
