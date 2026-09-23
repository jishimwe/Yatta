package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * Every token — spacing, shape, type, color — on one canvas (design-system audit F9). Not a
 * substitute for each component's own `@Preview` (still the real regression net, one golden per
 * component): this is the map that makes the next audit take ten minutes instead of a grep. The
 * companion component gallery is [DesignSystemComponentGalleryPreview] in
 * `DesignSystemGalleryComponents.kt` — split out to stay inside this file's own 300-line budget,
 * same reason [CoverBadgesPreviews] gives.
 */
@Preview(widthDp = 1280, heightDp = 1500)
@Composable
private fun DesignSystemTokenGalleryPreview() {
    YattaTheme {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.xl),
        ) {
            Text(
                text = "Yatta design system — tokens",
                style = MaterialTheme.typography.displaySmall,
            )
            SpacingSection()
            ShapeSection()
            TypeScaleSection()
            ColorSection()
        }
    }
}

@Composable
internal fun GallerySectionHeader(title: String) {
    Text(text = title, style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun SpacingSection() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        GallerySectionHeader("Spacing")
        listOf(
            "xs" to Spacing.xs,
            "sm" to Spacing.sm,
            "md" to Spacing.md,
            "lg" to Spacing.lg,
            "xl" to Spacing.xl,
            "xxl" to Spacing.xxl,
            "xxxl" to Spacing.xxxl,
        ).forEach { (label, value) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.width(40.dp),
                )
                Box(
                    modifier =
                        Modifier
                            .height(16.dp)
                            .width(value)
                            .background(MaterialTheme.colorScheme.primary),
                )
                Text(text = "${value.value.toInt()}dp", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ShapeSection() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        GallerySectionHeader("Shapes")
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            listOf(
                "cover" to YattaShapes.cover,
                "chip" to YattaShapes.chip,
                "card" to YattaShapes.card,
                "hero" to YattaShapes.hero,
                "fab" to YattaShapes.fab,
                "button" to YattaShapes.button,
                "sheet" to YattaShapes.sheet,
                "dialog" to YattaShapes.dialog,
                "action" to YattaShapes.action,
                "panel" to YattaShapes.panel,
            ).forEach { (label, shape) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier =
                            Modifier
                                .size(64.dp)
                                .clip(shape)
                                .background(MaterialTheme.colorScheme.primary),
                    )
                    Text(text = label, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun TypeScaleSection() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        GallerySectionHeader("Type scale")
        val t = MaterialTheme.typography
        listOf(
            "displayLarge" to t.displayLarge,
            "displayMedium" to t.displayMedium,
            "displaySmall" to t.displaySmall,
            "headlineLarge" to t.headlineLarge,
            "headlineMedium" to t.headlineMedium,
            "headlineSmall" to t.headlineSmall,
            "titleLarge" to t.titleLarge,
            "titleMedium" to t.titleMedium,
            "titleSmall" to t.titleSmall,
            "bodyLarge" to t.bodyLarge,
            "bodyMedium" to t.bodyMedium,
            "bodySmall" to t.bodySmall,
            "labelLarge" to t.labelLarge,
            "labelMedium" to t.labelMedium,
            "labelSmall" to t.labelSmall,
        ).forEach { (name, style) ->
            Text(text = "$name — The quick brown fox", style = style)
        }
    }
}

@Composable
private fun ColorSection() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        GallerySectionHeader("Color — Material roles actually used")
        val scheme = MaterialTheme.colorScheme
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ColorSwatch("primary", scheme.primary, scheme.onPrimary)
            ColorSwatch("surfaceVariant", scheme.surfaceVariant, scheme.onSurfaceVariant)
            ColorSwatch("tertiaryContainer", scheme.tertiaryContainer, scheme.onTertiaryContainer)
            ColorSwatch("error", scheme.error, scheme.onError)
            ColorSwatch("background", scheme.background, scheme.onSurface)
        }
        Spacer(Modifier.height(Spacing.sm))
        GallerySectionHeader("Color — Glass* constants")
        Row(
            modifier = Modifier.fillMaxWidth().background(Color(0xFF15171C)).padding(Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            ColorSwatch("GlassContentColor", GlassContentColor, Color.Black)
            ColorSwatch("GlassMutedColor", GlassMutedColor, Color.Black)
            ColorSwatch("GlassErrorColor", GlassErrorColor, Color.Black)
            ColorSwatch("GlassBorderColor", GlassBorderColor, Color.White)
            ColorSwatch("RecessFill", RecessFill, Color.White)
            ColorSwatch("RecessBorder", RecessBorder, Color.White)
        }
    }
}

@Composable
internal fun ColorSwatch(
    label: String,
    color: Color,
    onColor: Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.size(72.dp).clip(YattaShapes.card).background(color),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "Aa", color = onColor, style = MaterialTheme.typography.labelLarge)
        }
        Text(text = label, style = MaterialTheme.typography.labelSmall)
    }
}
