package com.jpishimwe.yatta.ui.metadata

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes

/**
 * A search-result row: MangaDex cover thumbnail (loaded over the network via Coil's
 * `coil-network-okhttp` fetcher) plus title/year/author/status/demographic and a summary snippet —
 * enough to disambiguate same-named series before committing to a match.
 */
@Composable
fun MetadataSearchResultCard(
    result: SeriesMetadata,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(YattaShapes.cover)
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
            Text(
                text = result.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = GlassContentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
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

/** [MetadataSearchResultCard]-shaped placeholder for the search's loading state (task 25,
 * polish-18) — replaces the bare spinner [[design-language-plan]] §6 retired. */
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
