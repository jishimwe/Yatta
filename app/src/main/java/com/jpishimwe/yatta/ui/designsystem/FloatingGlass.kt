package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

internal val GlassBorderColor = Color.White.copy(alpha = 0.16f)
private val GlassFlatColor = Color(0xFF16171B).copy(alpha = 0.72f)
private val GlassBlurRadius = 24.dp

/**
 * The tint has to *floor* the surface's luminance, not merely darken it: comic pages are mostly
 * white paper, and at 55% this composited to ~#737373 — mid-grey — leaving [GlassContentColor]
 * at 4.29:1 and anything dimmer illegible. At 72% the surface lands near #474747 on white paper,
 * which keeps white-alpha content above 4.5:1 on any page.
 */
private val GlassTint = Color.Black.copy(alpha = 0.72f)

internal val GlassContentColor = Color(0xFFF2F3F5)

/** Secondary content on glass. An alpha composites *against* the surface, so it holds a fixed
 * step above it on any backdrop; a fixed grey (the old #6B7079) drifts into it over bright pages. */
internal val GlassMutedColor = Color.White.copy(alpha = 0.62f)

/**
 * Error text on glass. A fixed constant rather than `MaterialTheme.colorScheme.error`, for the same
 * reason as [GlassContentColor]/[GlassMutedColor]: [GlassTint] always darkens the surface toward
 * black regardless of the app's light/dark theme, so a *light*-theme `error` (tuned for a bright
 * `surface`) would under-contrast here. Pinned to the dark scheme's own `error` value, which is
 * already tuned for a dark backdrop — exactly what glass always composites toward.
 */
internal val GlassErrorColor = Color(0xFFFFB4AB)

/**
 * Shadow → clip → (blur or flat fill) → border, in that order so the shadow draws unclipped
 * and the blur/fill is contained to [shape]. Mirrors the hand-rolled surface already used by
 * [com.jpishimwe.yatta.ui.reader.PageTracker]'s `ScrubCard`, and is now the single Haze recipe
 * for all reader chrome when [hazeState] is available.
 *
 * `internal` rather than `private`: [GlassSheet] and [GlassDialog] (same package, different files)
 * are the same recipe applied to modals — see [[unified-modals-plan]] D1.
 */
internal fun Modifier.floatingGlassSurface(
    hazeState: HazeState?,
    shape: Shape,
): Modifier =
    this
        .shadow(
            elevation = 8.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.4f),
            spotColor = Color.Black.copy(alpha = 0.4f),
        ).clip(shape)
        .let { base ->
            if (hazeState != null) {
                base.hazeEffect(
                    state = hazeState,
                    style =
                        HazeStyle(
                            blurRadius = GlassBlurRadius,
                            tints = listOf(HazeTint(GlassTint)),
                            noiseFactor = 0f,
                        ),
                )
            } else {
                base.background(GlassFlatColor)
            }
        }.border(1.dp, GlassBorderColor, shape)

/**
 * Floating icon-only chrome control — back, overflow, grid. 44dp circle, always clickable.
 * Pass [hazeState] to blur whatever backdrop is behind it; leave null on screens with no
 * meaningful backdrop to blur (falls back to a flat translucent fill).
 *
 * [selected] turns the circle into a control that **wears its own state**, which is the rule every
 * other piece of reader chrome already follows (the direction pill says "LTR"; the dock says
 * "6 left"). A selected circle fills with [selectedColor] over the glass and takes
 * [onSelectedColor] for its glyph, and its semantics role becomes a switch rather than a button —
 * so the reader's auto-crop toggle needs no label beside it to say whether it is on.
 *
 * [selectedColor] must be a **fill**-role seed (`clampSeedFill`) with [onSelectedColor] derived by
 * `onSeedColor` — §2's two-tier rule: this fill bears a glyph, so a pinned white one can land near
 * 1.4:1 on a pastel cover seed.
 */
@Composable
fun FloatingGlassCircle(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    selected: Boolean = false,
    selectedColor: Color = Color.Unspecified,
    onSelectedColor: Color = Color.Unspecified,
    content: @Composable () -> Unit,
) {
    val filled = selected && selectedColor.isSpecified
    Box(
        modifier =
            modifier
                .size(44.dp)
                .floatingGlassSurface(hazeState, CircleShape)
                .then(if (filled) Modifier.background(selectedColor, CircleShape) else Modifier)
                .clickable(
                    role = if (selected || filled) Role.Switch else Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        val ink = if (filled) onSelectedColor else GlassContentColor
        CompositionLocalProvider(LocalContentColor provides ink, content = content)
    }
}

/**
 * Floating label-bearing chrome control — series/volume identity, direction toggle, "left"
 * count. 44dp tall pill, intrinsic width. [onClick] is optional: omit it for a purely
 * informational pill (no ripple, no button semantics).
 */
@Composable
fun FloatingGlassPill(
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            modifier
                .height(44.dp)
                .floatingGlassSurface(hazeState, RoundedCornerShape(999.dp))
                .then(
                    if (onClick != null) {
                        Modifier.clickable(role = Role.Button, onClick = onClick)
                    } else {
                        Modifier
                    },
                ).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides GlassContentColor) {
            content()
        }
    }
}

/**
 * Floating glass **panel** — chrome that is one continuous control plus the readouts belonging to
 * it, rather than a single tappable thing. The reader's page dock is the case this exists for: a
 * scrub rail is one gesture, and its numerals and remaining-count are that rail's readouts, so
 * fragmenting them into separate pills would produce pieces that float but cannot be pressed.
 * Independent controls still get their own [FloatingGlassCircle] / [FloatingGlassPill].
 *
 * Intrinsic height, so the panel can grow when content expands into it (the thumbnail grid).
 */
@Composable
fun FloatingGlassPanel(
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    shape: Shape = YattaShapes.panel,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.floatingGlassSurface(hazeState, shape)) {
        CompositionLocalProvider(LocalContentColor provides GlassContentColor) {
            content()
        }
    }
}

/**
 * Full-width glass search field — the active state of the library search. Built on the same
 * [floatingGlassSurface] recipe as [FloatingGlassCircle]/[FloatingGlassPill], so its material,
 * border, and shadow are pixel-identical to the rest of the floating chrome. Deliberately a
 * *container* (leading icon + [BasicTextField] + trailing count/clear slot): result rows can be
 * dropped in later without a rewrite.
 *
 * The edit buffer is a [TextFieldState] owned by the caller, **not** a hoisted `String`. Keystrokes
 * therefore apply synchronously in the field itself; the caller observes [state] to drive filtering
 * one-way. Round-tripping the value back through an async `StateFlow` (as the plain-`String`
 * overload requires) desynchronises the IME buffer — the cursor snaps to 0 and fast typing reorders
 * characters — which is exactly what this overload avoids.
 *
 * Leave [hazeState] null on screens with no backdrop worth blurring (the library) — it falls back
 * to the flat translucent fill, exactly like the other primitives. The leading glyph tints to the
 * accent while the field holds focus. The accent count chip shows only while the text is non-blank
 * and [matchCount] is known; the clear (×) shows only while the text is non-empty.
 */
@Composable
fun FloatingGlassSearchField(
    state: TextFieldState,
    onSearch: () -> Unit,
    focusRequester: FocusRequester,
    matchCount: Int?,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    val text = state.text

    Row(
        modifier =
            modifier
                .height(44.dp)
                .floatingGlassSurface(hazeState, RoundedCornerShape(999.dp))
                .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = YattaIcons.Search,
            contentDescription = null,
            tint = if (focused) accent else GlassContentColor,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            state = state,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = GlassContentColor),
            cursorBrush = SolidColor(accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { onSearch() },
            modifier =
                Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused },
            decorator = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.library_search_placeholder),
                            style = MaterialTheme.typography.bodyLarge,
                            color = GlassContentColor.copy(alpha = 0.55f),
                            maxLines = 1,
                        )
                    }
                    innerTextField()
                }
            },
        )
        if (text.isNotBlank() && matchCount != null) {
            val countDesc =
                pluralStringResource(R.plurals.library_search_match_count, matchCount, matchCount)
            Box(
                modifier =
                    Modifier
                        .padding(horizontal = 4.dp)
                        .background(accent, CircleShape)
                        .padding(horizontal = 9.dp, vertical = 2.dp)
                        .clearAndSetSemantics { contentDescription = countDesc },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = matchCount.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
        IconButton(
            onClick = {
                state.clearText()
                focusRequester.requestFocus()
            },
            enabled = text.isNotEmpty(),
            modifier = Modifier.size(36.dp),
        ) {
            if (text.isNotEmpty()) {
                Icon(
                    imageVector = YattaIcons.Close,
                    contentDescription = stringResource(R.string.library_search_clear_desc),
                    tint = GlassContentColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Preview
@Composable
private fun FloatingGlassPreview() {
    YattaTheme {
        Box(modifier = Modifier.background(Color.Black).padding(24.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FloatingGlassCircle(onClick = {}) {
                    Icon(
                        imageVector = YattaIcons.ArrowBack,
                        contentDescription = null,
                    )
                }
                FloatingGlassPill {
                    Text(
                        text = "Wind Breaker — Vol. 03",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                FloatingGlassPill(onClick = {}) {
                    Text(text = "LTR", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Preview
@Composable
private fun FloatingGlassSearchFieldPreview() {
    YattaTheme {
        Box(modifier = Modifier.background(Color.Black).padding(24.dp).fillMaxWidth()) {
            FloatingGlassSearchField(
                state = rememberTextFieldState(initialText = "wind"),
                onSearch = {},
                focusRequester = remember { FocusRequester() },
                matchCount = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
