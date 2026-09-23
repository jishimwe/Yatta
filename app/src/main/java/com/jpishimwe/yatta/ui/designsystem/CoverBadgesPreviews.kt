package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * [CoverBadges.kt]'s previews. Kept out of that file to stay inside the 300-line budget — the same
 * pattern [YattaHeroPreviews] uses for [YattaHero].
 */
@Preview
@Composable
private fun CoverBadgesRowPreview() {
    YattaTheme {
        Row(
            modifier = Modifier.background(Color.Black).padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            CoverBadge(label = "Vol. 3")
            CoverBadge(label = "No match", icon = YattaIcons.Info)
            CoverCheckBadge()
            CoverSelectionBadge(
                selection = CoverSelection.Included,
                contentDescription = "Included",
            )
            CoverSelectionBadge(
                selection = CoverSelection.Excluded,
                contentDescription = "Left out",
            )
            CoverActionButton(
                icon = YattaIcons.Play,
                contentDescription = "Read",
                containerColor = MaterialTheme.colorScheme.primary,
                iconColor = MaterialTheme.colorScheme.onPrimary,
                onClick = {},
            )
        }
    }
}

/** Caption mode (the seam plus a solid plate) beside overlay mode (the two-piece scrim). */
@Preview
@Composable
private fun CoverBottomStripPreview() {
    YattaTheme {
        Row(
            modifier = Modifier.background(Color.Black).padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Column(modifier = Modifier.width(160.dp)) {
                Column(
                    modifier =
                        Modifier
                            .width(160.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    CoverProgressSeam(fraction = 0.4f, color = null)
                    CoverBottomStrip(
                        title = "Batman: The Dark Knight Returns",
                        completed = true,
                        progressFraction = 0f,
                        progressColor = null,
                        reserveActionInset = false,
                        isOverlay = false,
                    )
                }
            }
            Column(modifier = Modifier.width(160.dp)) {
                CoverBottomStrip(
                    title = "One-Punch Man",
                    completed = false,
                    progressFraction = 0.6f,
                    progressColor = null,
                    reserveActionInset = true,
                    isOverlay = true,
                )
            }
        }
    }
}
