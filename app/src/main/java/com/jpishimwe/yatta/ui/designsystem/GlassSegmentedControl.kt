package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.HazeState

private val SegmentSize = 36.dp
private val ControlHeight = 44.dp

/**
 * A floating-glass **segmented control** — one chrome instrument that shows the option in force on
 * its own face and offers the alternatives beside it.
 *
 * This exists because the reader has no vocabulary for "a labelled group of choices". Its chrome is
 * small floating glass shapes that state their own value — the direction pill reads `LTR`, the dock
 * reads `217/223` and `6 left` — and a menu of *names of settings* was the one thing in the reader
 * that looked imported from another app. So the group label goes away and the control absorbs it:
 * the selected segment carries a word, the rest carry only their glyph, and the whole thing is the
 * same 44 dp glass pill as [FloatingGlassPill] beside it.
 *
 * **The selected segment grows to fit its word.** That is the whole trick — it is what lets four
 * options live in ~200 dp without becoming four cryptic icons, and what removes the need for a
 * caption above the control. The growth is animated via [Modifier.animateContentSize], a *layout*
 * modifier: Haze only re-samples its blur on placement passes, so a control on live glass must
 * change size in the layout phase and never through `graphicsLayer` scale.
 *
 * [selectedColor] must be a **fill**-role seed (`clampSeedFill`) with [onSelectedColor] from
 * `onSeedColor` — the selected lozenge bears a glyph *and* a label, and §2's two-tier rule exists
 * because a pinned white label on a pastel cover seed lands near 1.4:1.
 *
 * [groupName] never renders. It is the accessible name of the control as a whole ("Reading mode"),
 * so TalkBack announces "Reading mode, Two-page spread" rather than a bare "Two-page spread" that
 * names an option without naming what it sets.
 */
@Composable
fun <T> GlassSegmentedControl(
    options: List<T>,
    selectedOption: T,
    onOptionSelected: (T) -> Unit,
    groupName: String,
    iconProvider: @Composable (T) -> ImageVector,
    labelProvider: @Composable (T) -> String,
    nameProvider: @Composable (T) -> String,
    selectedColor: Color,
    onSelectedColor: Color,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
) {
    Row(
        modifier =
            modifier
                .height(ControlHeight)
                .floatingGlassSurface(hazeState, RoundedCornerShape(999.dp))
                .padding(4.dp)
                .animateContentSize(Motion.effectsIntSize),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.fastForEach { option ->
            val selected = option == selectedOption
            Segment(
                icon = iconProvider(option),
                label = labelProvider(option),
                // The visible label is the short face ("Spread"); TalkBack hears the full name
                // ("Two-page spread") prefixed by the group, so an icon-only segment is never a
                // silent control.
                accessibleName = "$groupName, ${nameProvider(option)}",
                selected = selected,
                onClick = { onOptionSelected(option) },
                selectedColor = selectedColor,
                onSelectedColor = onSelectedColor,
            )
        }
    }
}

@Composable
private fun Segment(
    icon: ImageVector,
    label: String,
    accessibleName: String,
    selected: Boolean,
    onClick: () -> Unit,
    selectedColor: Color,
    onSelectedColor: Color,
) {
    // Unselected glyphs sit near full strength rather than at GlassMutedColor. That token is tuned
    // for *text* beside brighter text on the same glass; a 19 dp line glyph has far less ink to
    // spend, and over a white comic page the 62 % white composited to roughly 3.4:1 — the "Single"
    // and "Spread" glyphs went ghostly on exactly the bright pages this control is used to fix.
    // Selection is carried by the seeded lozenge, so the alternatives do not also need to be dim.
    val ink = if (selected) onSelectedColor else GlassContentColor.copy(alpha = 0.82f)
    Row(
        modifier =
            Modifier
                .height(SegmentSize)
                .clip(CircleShape)
                .then(
                    if (selected) Modifier.background(selectedColor, CircleShape) else Modifier,
                ).selectable(selected = selected, onClick = onClick)
                .padding(horizontal = if (selected) 10.dp else 0.dp)
                // One announcement per segment, not "icon, label, selected" fragments — and the
                // `selected` state still rides along because `selectable` sets it outside this
                // block's replacement.
                .clearAndSetSemantics { contentDescription = accessibleName },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = if (selected) Modifier else Modifier.width(SegmentSize),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(19.dp),
            )
        }
        // Only the selected segment speaks. Enter/exit are horizontal so the lozenge appears to
        // widen into its word rather than the word popping in at final width.
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn(Motion.effects) + expandHorizontally(Motion.effectsIntSize),
            exit = fadeOut(Motion.effects) + shrinkHorizontally(Motion.effectsIntSize),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                softWrap = false,
                modifier = Modifier.padding(start = 7.dp),
            )
        }
    }
}

@Preview
@Composable
private fun GlassSegmentedControlPreview() {
    val seed = clampSeedFill(Color(0xFFC49BE0))
    YattaTheme {
        Box(modifier = Modifier.background(Color(0xFF17181C)).padding(24.dp)) {
            GlassSegmentedControl(
                options = listOf("Single", "Spread", "Webtoon", "Continuous"),
                selectedOption = "Spread",
                onOptionSelected = {},
                groupName = "Reading mode",
                iconProvider = {
                    when (it) {
                        "Single" -> YattaIcons.ModeSingle
                        "Spread" -> YattaIcons.ModeSpread
                        "Webtoon" -> YattaIcons.ModeWebtoon
                        else -> YattaIcons.ModeContinuous
                    }
                },
                labelProvider = { it },
                nameProvider = { it },
                selectedColor = seed,
                onSelectedColor = onSeedColor(seed),
            )
        }
    }
}
