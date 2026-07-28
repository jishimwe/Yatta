package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * Shared button metrics. The 44dp height and pill silhouette deliberately match
 * [FloatingGlassCircle]/[FloatingGlassPill] so a button sitting near the floating chrome reads as
 * the same family rather than as a stock Material control (Material's own default is 40dp).
 */
internal val YattaButtonHeight = 44.dp
private val ButtonPadding = PaddingValues(horizontal = 24.dp, vertical = 0.dp)

/**
 * The app's primary call-to-action — a filled pill (Resume / Read / Save / Write back).
 *
 * [containerColor] defaults to the fixed brand accent (`primary`); pass a cover-seed on
 * single-cover surfaces per the design language's two-tier accent rule (§2).
 *
 * [contentColor] is a parameter rather than derived from [containerColor] because the two CTA sites
 * legitimately disagree: series detail draws `onPrimary` over the accent, while the hero passes a
 * cover-seed fill and derives its label from it via
 * [com.jpishimwe.yatta.ui.designsystem.onSeedColor]. A seeded [containerColor] must always be
 * clamped by [clampSeedFill] and paired with [onSeedColor] — never passed raw (design-language §2).
 */
@Composable
fun YattaPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = YattaShapes.button,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = contentColor,
            ),
        contentPadding = ButtonPadding,
        modifier = modifier.heightIn(min = YattaButtonHeight),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        )
    }
}

/**
 * The quiet secondary action (reader retry) — same pill, neutral fill.
 *
 * Uses `tertiaryContainer` rather than Material's default `secondaryContainer`, which this theme
 * maps to a muddy brown (`#5A2A14`). The reader is true-black and accent is reserved for primary
 * actions, so a neutral quiet button is the right register here.
 */
@Composable
fun YattaTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = YattaShapes.button,
        colors =
            ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ),
        contentPadding = ButtonPadding,
        modifier = modifier.heightIn(min = YattaButtonHeight),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * The low-emphasis text action ("See all", Cancel, dialog confirm/dismiss). [contentColor] defaults
 * to the accent; pass `error` for a destructive confirm.
 */
@Composable
fun YattaTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.primary,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        shape = YattaShapes.button,
        colors = ButtonDefaults.textButtonColors(contentColor = contentColor),
        modifier = modifier.heightIn(min = YattaButtonHeight),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Preview
@Composable
private fun YattaButtonPreview() {
    YattaTheme {
        Column(
            modifier =
                Modifier
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            YattaPrimaryButton(text = "Read", onClick = {})
            YattaPrimaryButton(
                text = "Resume",
                onClick = {},
                containerColor = Color(0xFF3F6DB5),
                contentColor = Color.White,
            )
            YattaPrimaryButton(text = "Save", onClick = {}, enabled = false)
            YattaTonalButton(text = "Retry", onClick = {})
            YattaTextButton(text = "See all", onClick = {})
            YattaTextButton(
                text = "Remove",
                onClick = {},
                contentColor = MaterialTheme.colorScheme.error,
            )
        }
    }
}
