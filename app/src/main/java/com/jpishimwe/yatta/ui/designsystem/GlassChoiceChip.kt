package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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

/**
 * A selectable chip — the reader display panel's reading-mode picker (2×2 grid,
 * reader-display-panel plan task 1). Distinct from [GlassChip], which is a *fact* chip with no tap
 * semantics: adding `selected`/`onClick` to that component would make a fact look tappable, the
 * "data wearing an action's clothes" trap `YattaActionSheet`'s own KDoc calls out (and the trap the
 * old overflow dropdown's disabled header rows fell into). This sibling keeps the two meanings
 * apart.
 *
 * `Modifier.selectable(role = Role.RadioButton)` gives TalkBack the announcement the old menu's
 * literal `Text("✓")` never did — that mark was visual-only, nothing semantic. Min height 48dp per
 * the touch-target rule ([YattaShapes.action]'s "if you can press it" contract applied to a
 * rectangular control).
 */
@Composable
fun GlassChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else GlassBorderColor
    val fillColor =
        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent
    Row(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .clip(YattaShapes.chip)
                .background(fillColor)
                .border(1.dp, borderColor, YattaShapes.chip)
                .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Icon(
                imageVector = YattaIcons.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = GlassContentColor)
    }
}

@Preview
@Composable
private fun GlassChoiceChipPreview() {
    YattaTheme {
        Surface(color = Color(0xFF1A1B1F)) {
            Row(
                modifier = Modifier.padding(Spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                GlassChoiceChip(label = "Single page", selected = true, onClick = {})
                GlassChoiceChip(label = "Two-page spread", selected = false, onClick = {})
            }
        }
    }
}
