package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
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
 * **Pill-shaped, and selection is a fill** — deliberately the same two signals
 * [YattaSlidingPillToggle] uses, because in the display panel a 2×2 grid of these sits directly
 * above two of those toggles. On [YattaShapes.chip] (4 dp) with a tinted outline and a check glyph
 * it read as a different control language stacked 8 dp from the pills; one vocabulary for "pick one
 * of these" is what makes the panel read as one surface. The check is dropped for the same reason —
 * the fill already says it, and `selectable`'s state, not a glyph, is what TalkBack announces.
 *
 * [selectedColor] is a **fill bearing a label**, so callers pass `clampSeedFill(seed)` and
 * [onSelectedColor] `onSeedColor(fill)` — never a raw palette color (design-language §2's two-tier
 * rule; the reader is a single-comic surface, so its chrome is cover-seeded rather than brand
 * orange). Defaults keep the theme accent for any caller without a seed.
 *
 * `Modifier.selectable(role = Role.RadioButton)` gives TalkBack the announcement the old menu's
 * literal `Text("✓")` never did — that mark was visual-only, nothing semantic. Min height 48dp per
 * the touch-target rule.
 */
@Composable
fun GlassChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedColor: Color = MaterialTheme.colorScheme.primary,
    onSelectedColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    Row(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .clip(YattaShapes.button)
                .background(if (selected) selectedColor else Color.Transparent)
                .border(
                    width = 1.dp,
                    color = if (selected) Color.Transparent else GlassBorderColor,
                    shape = YattaShapes.button,
                ).selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            color = if (selected) onSelectedColor else GlassContentColor.copy(alpha = 0.7f),
        )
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
