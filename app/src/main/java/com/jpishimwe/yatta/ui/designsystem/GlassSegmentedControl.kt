package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import com.jpishimwe.yatta.ui.theme.YattaTheme

private val SegmentSize = 36.dp
private val ControlHeight = 44.dp

/**
 * A **segmented control that names its own selection** — the selected segment carries a word on a
 * seeded lozenge, the rest carry only their glyph.
 *
 * It exists to delete a caption. A group label over a row of choices ("Reading mode" over four
 * chips) is what made the reader's display surface read as a settings form through three rebuilds;
 * a control that already reads `Spread` does not need a line above it saying what `Spread` is a kind
 * of. **The selected segment carrying its word is the whole trick** — it is what lets four options
 * live in ~250 dp without becoming four cryptic icons.
 *
 * The control **fills its parent's width and keeps it**: the selected segment takes what its word
 * needs and the rest share the remainder. Sizing to content instead would make the whole surface
 * reflow every time you changed mode ("Continuous" is twice "Single"), and would leave each row in
 * the host panel ending at a different place.
 *
 * Drawn as a **recess** ([RecessFill] / [RecessBorder]), not a floating surface: it lives inside an
 * already-glass panel, and a shadowed pill inside a shadowed sheet reads as mush. The floating
 * treatment belongs to controls that sit directly on the page ([FloatingGlassPill]).
 *
 * [selectedColor] must always be a **fill**-role seed run through `clampSeedFill`, with
 * [onSelectedColor] from `onSeedColor` — the selected lozenge bears a glyph *and* a label, and §2's
 * two-tier rule exists because a pinned white label on a pastel cover seed lands near 1.4:1. Seeded
 * everywhere is the rule; the two-tier split (design-language §2) is only about *where the seed
 * color comes from* — per-cover on a single-cover surface, the fixed brand accent on a surface with
 * no cover (the settings sheet's reading-direction and title-language controls are that case, #26).
 * Never pass `MaterialTheme.colorScheme.primary`/`onPrimary` straight through: that skips the clamp
 * and the guaranteed-contrast pairing, pinning a hand-picked on-color instead.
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
) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(ControlHeight)
                .clip(shape)
                .background(RecessFill)
                .border(1.dp, RecessBorder, shape)
                .padding(4.dp)
                .selectableGroup(),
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
                // The selected segment takes exactly the width its word needs; the others share
                // whatever is left. That keeps the control's own width **constant** across
                // selections, so the panel never reflows when you change mode — and it keeps every
                // row in the panel flush to the same edges, which intrinsic sizing did not.
                modifier = if (selected) Modifier else Modifier.weight(1f),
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
    modifier: Modifier = Modifier,
) {
    // Unselected glyphs sit near full strength rather than at GlassMutedColor. That token is tuned
    // for *text* beside brighter text on the same glass; a 19 dp line glyph has far less ink to
    // spend, and over a white comic page the 62 % white composited to roughly 3.4:1 — the "Single"
    // and "Spread" glyphs went ghostly on exactly the bright pages this control is used to fix.
    // Selection is carried by the seeded lozenge, so the alternatives do not also need to be dim.
    val ink = if (selected) onSelectedColor else GlassContentColor.copy(alpha = 0.82f)
    Row(
        modifier =
            modifier
                .height(SegmentSize)
                .clip(CircleShape)
                .then(
                    if (selected) Modifier.background(selectedColor, CircleShape) else Modifier,
                ).selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = if (selected) 10.dp else 0.dp)
                // One announcement per segment, not "icon, label, selected" fragments — and the
                // `selected` state still rides along because `selectable` sets it outside this
                // block's replacement.
                .clearAndSetSemantics { contentDescription = accessibleName },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            // Unselected: fill the share the parent's weight handed us, so the glyph centres in its
            // slot rather than hugging the left of it.
            modifier = if (selected) Modifier else Modifier.fillMaxWidth(),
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
