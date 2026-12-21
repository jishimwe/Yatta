package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * A representative set of components on one canvas, alongside [DesignSystemTokenGalleryPreview]'s
 * tokens — split into its own file for the same 300-line reason [CoverBadgesPreviews] gives.
 * Buttons, field, glass chrome, cover cards — a cross-section, not a catalog of every component.
 */
@Preview(widthDp = 1280, heightDp = 900)
@Composable
private fun DesignSystemComponentGalleryPreview() {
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
                text = "Yatta design system — components",
                style = MaterialTheme.typography.displaySmall,
            )
            ButtonsSection()
            FieldSection()
            GlassSurfaceSection()
            CoverSection()
        }
    }
}

@Composable
private fun ButtonsSection() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        GallerySectionHeader("Buttons")
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            YattaPrimaryButton(text = "Resume", onClick = {})
            YattaTonalButton(text = "Retry", onClick = {})
            YattaTextButton(text = "See all", onClick = {})
        }
    }
}

@Composable
private fun FieldSection() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        GallerySectionHeader("Field · Section header")
        YattaField(
            value = "Claymore — Vol. 02",
            onValueChange = {},
            label = "Title",
            modifier = Modifier.width(320.dp),
        )
        SectionHeader(title = "Continue Reading", actionLabel = "See all", onAction = {})
    }
}

/** Glass chrome and sheet-content atoms, over the dark backdrop they're actually drawn on. */
@Composable
private fun GlassSurfaceSection() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        GallerySectionHeader("Glass chrome")
        val seed = remember { clampSeedFill(Color(0xFFC49BE0)) }
        Column(
            modifier = Modifier.fillMaxWidth().background(Color(0xFF0B0C0F)).padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                GlassChip(label = "Seinen")
                GlassToggleChip(
                    label = "Sepia",
                    checked = true,
                    onCheckedChange = {},
                    selectedColor = seed,
                    onSelectedColor = onSeedColor(seed),
                )
            }
            SheetTray {
                SheetAction(
                    icon = YattaIcons.MarkRead,
                    label = "Mark read",
                    enabled = true,
                    onClick = {},
                    dense = true,
                )
            }
        }
    }
}

@Composable
private fun CoverSection() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        GallerySectionHeader("Cover card")
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            CoverCard(
                coverPath = null,
                title = "Batman: The Dark Knight Returns",
                badgeLabel = "3 vols",
                primaryAction = CoverPrimaryAction.Read(onClick = {}),
                modifier = Modifier.width(Sizing.coverRail),
            )
            CoverCard(
                coverPath = null,
                title = "One-Punch Man",
                titleStyle = CoverTitleStyle.Overlay,
                progressFraction = 0.6f,
                badgeLabel = "6 vols",
                modifier = Modifier.width(Sizing.coverRail),
            )
        }
    }
}
