package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

private val ChipShape = RoundedCornerShape(999.dp)

/**
 * An independent on/off control that **wears its state as a fill** — lit means on.
 *
 * The alternative inside a sheet is a labelled row with a trailing `Switch`, which is what the page
 * filters used to be: three Material `ListItem`s, each 56 dp tall with `bodyLarge` text, stacked.
 * Three of those are a settings screen; three chips are one row. Where the options are short words
 * and genuinely independent (grayscale · sepia · sharpen), the chip says the same thing in a third
 * of the height and in the same language as [GlassSegmentedControl] above it.
 *
 * Off is a **recess** ([RecessFill] / [RecessBorder]) rather than an outline, so it sits in the same
 * material as everything else inside a glass sheet.
 *
 * [selectedColor] must be a **fill**-role seed (`clampSeedFill`) with [onSelectedColor] from
 * `onSeedColor` — the lit chip bears a label, and §2's two-tier rule exists because a pinned white
 * label on a pastel cover seed lands near 1.4:1.
 */
@Composable
fun GlassToggleChip(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    selectedColor: Color,
    onSelectedColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .heightIn(min = 36.dp)
                .clip(ChipShape)
                .background(if (checked) selectedColor else RecessFill)
                .border(1.dp, if (checked) Color.Transparent else RecessBorder, ChipShape)
                .toggleable(
                    value = checked,
                    role = Role.Checkbox,
                    onValueChange = onCheckedChange,
                ).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (checked) onSelectedColor else GlassContentColor.copy(alpha = 0.82f),
            maxLines = 1,
        )
    }
}

@Preview
@Composable
private fun GlassToggleChipPreview() {
    val seed = clampSeedFill(Color(0xFFC49BE0))
    YattaTheme {
        Box(modifier = Modifier.background(Color(0xFF17181C)).padding(24.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassToggleChip(
                    label = "Grayscale",
                    checked = false,
                    onCheckedChange = {},
                    selectedColor = seed,
                    onSelectedColor = onSeedColor(seed),
                )
                GlassToggleChip(
                    label = "Sepia",
                    checked = true,
                    onCheckedChange = {},
                    selectedColor = seed,
                    onSelectedColor = onSeedColor(seed),
                )
            }
        }
    }
}
