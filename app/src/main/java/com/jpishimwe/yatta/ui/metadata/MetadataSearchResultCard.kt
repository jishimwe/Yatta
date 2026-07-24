package com.jpishimwe.yatta.ui.metadata

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.data.metadata.match.ConfidenceBucket
import com.jpishimwe.yatta.data.metadata.match.ScoredResult
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes

/**
 * A search-result row with optional confidence score badge and "Best match" preselection chip.
 */
@Composable
fun MetadataSearchResultCard(
    result: SeriesMetadata,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    scoredResult: ScoredResult? = null,
    isPreselected: Boolean = false,
) {
    val borderModifier =
        if (isPreselected) {
            Modifier.border(
                width = 2.dp,
                color = MaterialTheme.colorScheme.primary,
                shape = YattaShapes.cover,
            )
        } else {
            Modifier
        }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(YattaShapes.cover)
                .then(borderModifier)
                .padding(if (isPreselected) Spacing.xs else 0.dp)
                .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(
            modifier =
                Modifier
                    .width(72.dp)
                    .aspectRatio(2f / 3f)
                    .clip(YattaShapes.cover)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (result.coverUrl != null) {
                AsyncImage(
                    model = result.coverUrl,
                    contentDescription = result.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Icon(
                        YattaIcons.Book,
                        contentDescription = null,
                        tint = GlassMutedColor,
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(
                    text = result.title,
                    style =
                        MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                    color = GlassContentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )

                if (isPreselected) {
                    Text(
                        text = "Best match",
                        style =
                            MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }

                if (scoredResult != null) {
                    val (badgeBg, badgeText) =
                        when (scoredResult.confidence) {
                            ConfidenceBucket.High -> Color(0x334CAF50) to Color(0xFF81C784)
                            ConfidenceBucket.Medium -> Color(0x33FFC107) to Color(0xFFFFD54F)
                            ConfidenceBucket.Low -> Color(0x339E9E9E) to Color(0xFFB0BEC5)
                        }

                    Text(
                        text = "${(scoredResult.score * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeText,
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(badgeBg)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            Text(
                text = metadataResultSubtitle(result),
                style = MaterialTheme.typography.bodySmall,
                color = GlassMutedColor,
            )
            if (result.summary != null) {
                Text(
                    text = result.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = GlassMutedColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun metadataResultSubtitle(result: SeriesMetadata): String =
    listOfNotNull(result.year?.toString(), result.author, result.status, result.demographic)
        .joinToString(" · ")

@Composable
fun MetadataSearchResultSkeleton(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(
            modifier =
                Modifier
                    .width(72.dp)
                    .aspectRatio(2f / 3f)
                    .clip(YattaShapes.cover)
                    .background(GlassBorderColor),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(0.7f)
                        .height(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(GlassBorderColor),
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(0.4f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(GlassBorderColor),
            )
        }
    }
}
