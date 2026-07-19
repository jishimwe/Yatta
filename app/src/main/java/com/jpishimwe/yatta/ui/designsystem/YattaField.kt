package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

private val FieldShape = YattaShapes.card
private val FocusRing = 1.5.dp
private val DisabledAlpha = 0.38f

/** Placeholder text sits a step below the label rather than at full strength — it is a hint, not a value. */
private val PlaceholderAlpha = 0.55f

/**
 * The app's one text field.
 *
 * Material's filled `TextField` is the loudest "default Android" tell left in the app: a
 * `surfaceContainerHighest` slab with a 4dp top-only radius and an indicator underline. None of
 * that is ours. This is the same hand-rolled register as [FloatingGlassSearchField] — the existing
 * proof that this app's fields want building rather than theming — but in the **container** material
 * rather than glass, per [[unified-controls-plan]]'s "one rule, two materials": glass is chrome over
 * live art; a field inside a sheet or a form is container.
 *
 * | Aspect | M3 `TextField` | here |
 * |---|---|---|
 * | Fill | `surfaceContainerHighest` `#24272F` | `surfaceVariant` `#1E2127` (design language §2, "inert fills") |
 * | Shape | 4dp top-only + underline | [YattaShapes.card] (12dp), no indicator |
 * | Label | floats between placeholder and caption | fixed above the value |
 * | Focus | accent underline | a 1.5dp accent ring, and the label takes the accent |
 *
 * **The label is sentence case, not uppercase.** The plan for this component called it an "eyebrow",
 * which would imply the app's existing uppercase-tracked treatment (`SeriesDetailScreenContent`'s
 * "SERIES", the hero's "CONTINUE READING"). Design language §8 is explicit that sentence case is for
 * "all labels and headers" and that uppercase eyebrows are "the single exception, used only above
 * the hero / sections that warrant an overline" — a form field is a label, not an overline, and ten
 * stacked uppercase labels would spend the eyebrow's emphasis on chrome. Position and scale separate
 * label from value here; case does not.
 *
 * Takes a plain [value] / [onValueChange] rather than a `TextFieldState`. That deliberately preserves
 * today's behavior — including the latent IME desync under fast typing that [FloatingGlassSearchField]
 * documents — so that migrating the metadata form is a purely visual change. Moving the form onto
 * `TextFieldState` reshapes its ViewModel's event surface and is its own pass; a `TextFieldState`
 * overload should land **with** that pass, not before it, so it never ships without a caller.
 */
@Composable
fun YattaField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    placeholder: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    /** A small glyph on the label row (the comic sheet's per-field lock toggle, polish-18 task 10)
     * — always present when supplied, never conditional, so it can't shift under a fast typist's
     * thumb the way a value-dependent trailing icon would. */
    labelTrailing: (@Composable () -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    val contentColor =
        MaterialTheme.colorScheme.onSurface.let {
            if (enabled) it else it.copy(alpha = DisabledAlpha)
        }

    YattaFieldContainer(
        label = label,
        focused = focused,
        enabled = enabled,
        labelTrailing = labelTrailing,
        modifier = modifier,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = contentColor),
            cursorBrush = SolidColor(accent),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
            decorationBox = { innerTextField ->
                Box {
                    if (value.isEmpty() && placeholder != null) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color =
                                MaterialTheme.colorScheme.onSurfaceVariant
                                    .copy(alpha = PlaceholderAlpha),
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

/**
 * The field's visual shell — fill, radius, focus ring, and label — with the editor itself passed in.
 *
 * Split out so [YattaFieldPreview] can render the focused look: focus is internal state driven by a
 * real IME, which a static `@Preview` never grants.
 *
 * The ring is always drawn and merely goes transparent when unfocused, so gaining focus can't shift
 * layout. Clip-then-border matches [FloatingGlass]'s recipe: the border straddles the edge, and the
 * clip keeps its outer half, leaving a ring inside the shape.
 */
@Composable
private fun YattaFieldContainer(
    label: String,
    focused: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    labelTrailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val labelColor =
        when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = DisabledAlpha)
            focused -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }

    Column(
        modifier =
            modifier
                .clip(FieldShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(
                    width = FocusRing,
                    color = if (focused) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = FieldShape,
                ).padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
                modifier = Modifier.weight(1f),
            )
            labelTrailing?.invoke()
        }
        content()
    }
}

@Preview
@Composable
private fun YattaFieldPreview() {
    YattaTheme {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            YattaField(
                value = "Claymore — Vol. 02",
                onValueChange = {},
                label = "Title",
            )
            YattaField(
                value = "",
                onValueChange = {},
                label = "Volume",
                placeholder = "Add",
            )
            // Focus is IME-driven, so the ring can only be previewed through the shell directly.
            YattaFieldContainer(label = "Series", focused = true, enabled = true) {
                Text("Claymore", style = MaterialTheme.typography.bodyLarge)
            }
            YattaField(
                value =
                    "It is the Middle Ages, and the remnants of mankind are plagued by paranoia " +
                        "and death.",
                onValueChange = {},
                label = "Summary",
                singleLine = false,
            )
            YattaField(
                value = "VIZ Media",
                onValueChange = {},
                label = "Publisher",
                enabled = false,
            )
        }
    }
}
