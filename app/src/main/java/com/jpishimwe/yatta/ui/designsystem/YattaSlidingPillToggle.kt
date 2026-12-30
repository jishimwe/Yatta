package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * A glassmorphic sliding pill toggle component matching Yatta's visual identity.
 * An active indicator pill slides smoothly behind the selected option.
 */
@Composable
fun <T> YattaSlidingPillToggle(
    options: List<T>,
    selectedOption: T,
    onOptionSelected: (T) -> Unit,
    /** The accessible name of the control as a whole ("Reading"), so TalkBack announces
     * "Reading, LTR" rather than a bare "LTR" that names an option without naming what it sets
     * (B1). Required rather than defaulted so no call site silently keeps the old, unannounced
     * behaviour. */
    groupName: String,
    labelProvider: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.White.copy(alpha = 0.04f),
    indicatorColor: Color = MaterialTheme.colorScheme.primary,
    /** The selected label's color. Must be derived from [indicatorColor] whenever that is a seeded
     * fill (`onSeedColor(fill)`) — the theme's `onPrimary` is a dark brown tuned for brand orange
     * and can drop under 2:1 on a cover-seeded pill. */
    onIndicatorColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    val selectedIndex = options.indexOf(selectedOption).coerceAtLeast(0)

    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxWidth()
                .height(Sizing.chrome)
                .clip(YattaShapes.button)
                .background(containerColor)
                .border(Sizing.hairline, GlassBorderColor, YattaShapes.button)
                .padding(Spacing.xs),
    ) {
        val totalWidth = maxWidth
        val tabWidth = totalWidth / options.size

        val offsetFraction by animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec =
                spring(
                    dampingRatio = 0.82f,
                    stiffness = 320f,
                ),
            label = "sliding_pill_offset",
        )

        // Sliding indicator
        Box(
            modifier =
                Modifier
                    .width(tabWidth)
                    .fillMaxHeight()
                    .offset { IntOffset((tabWidth * offsetFraction).roundToPx(), 0) }
                    .clip(YattaShapes.button)
                    .background(indicatorColor),
        )

        // Options text buttons
        Row(modifier = Modifier.fillMaxSize().selectableGroup()) {
            options.forEachIndexed { index, option ->
                val isSelected = index == selectedIndex
                val label = labelProvider(option)
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(YattaShapes.button)
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = { onOptionSelected(option) },
                            )
                            // One announcement per option ("Reading, LTR") rather than the label
                            // alone — merged rather than clearAndSetSemantics (unlike
                            // GlassSegmentedControl) because this component's only child is its
                            // label, so merging keeps the text node alive for text-based test
                            // finders on the comic sheet's surviving call site.
                            .semantics(mergeDescendants = true) {
                                contentDescription = "$groupName, $label"
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style =
                            MaterialTheme.typography.bodyMedium.copy(
                                fontWeight =
                                    if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                        color =
                            if (isSelected) {
                                onIndicatorColor
                            } else {
                                GlassContentColor.copy(alpha = 0.7f)
                            },
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun YattaSlidingPillTogglePreview() {
    YattaTheme {
        Box(
            modifier =
                Modifier
                    .background(MaterialTheme.colorScheme.background)
                    .padding(Spacing.xl)
                    .width(240.dp),
        ) {
            YattaSlidingPillToggle(
                options = listOf("LTR", "RTL"),
                selectedOption = "LTR",
                onOptionSelected = {},
                groupName = "Reading direction",
                labelProvider = { it },
            )
        }
    }
}
