package com.jpishimwe.yatta.ui.metadata

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassPanel
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaPrimaryButton
import dev.chrisbanes.haze.HazeState

/**
 * Match mode's control surface, floating over the covers it is about.
 *
 * Glass rather than the container material, and correctly so: [[unified-controls-plan]]'s rule is
 * that glass is chrome *over live art*, which is exactly what this is — the grid of covers being
 * matched is right behind it. (The search sheet next door is container, because a modal over a scrim
 * is the other half of that same rule.)
 *
 * Replaces `MetadataMatchReviewContent`'s full-screen list: everything here is what the grid behind
 * it cannot say for itself — the total, the batch decision, and the commit.
 */
@Composable
fun MatchModeBar(
    review: MetadataMatchUiState.Review,
    onEvent: (MetadataMatchEvent) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
) {
    FloatingGlassPanel(modifier = modifier.fillMaxWidth(), hazeState = hazeState) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = review.series.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            when {
                review.isLoading ->
                    Box(
                        Modifier.fillMaxWidth().height(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.height(24.dp))
                    }

                review.error != null ->
                    Text(
                        text =
                            stringResource(
                                R.string.metadata_match_aggregate_error,
                                review.error,
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )

                else -> MatchModeControls(review = review, onEvent = onEvent)
            }
        }
    }
}

@Composable
private fun MatchModeControls(
    review: MetadataMatchUiState.Review,
    onEvent: (MetadataMatchEvent) -> Unit,
) {
    review.editionLabel?.let { label ->
        Text(
            text = stringResource(R.string.metadata_match_edition_notice, label),
            style = MaterialTheme.typography.bodySmall,
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.metadata_match_series_only),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.metadata_match_series_only_detail),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Switch(
            checked = review.seriesOnly,
            onCheckedChange = { onEvent(MetadataMatchEvent.SetSeriesOnlyForAll(it)) },
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text =
                    stringResource(
                        R.string.metadata_match_selected_count,
                        review.includedCount,
                        review.entries.size,
                    ),
                style = MaterialTheme.typography.bodyMedium,
            )
            // Unmatched only matters when volume data is actually being written: with series-info
            // only, every issue gets the same series fields whether or not it found a volume.
            if (review.unmatchedCount > 0 && !review.seriesOnly) {
                Text(
                    text =
                        stringResource(
                            R.string.metadata_match_unmatched_count,
                            review.unmatchedCount,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (review.lockedCount > 0) {
                Text(
                    text =
                        pluralStringResource(
                            R.plurals.metadata_match_locked_count,
                            review.lockedCount,
                            review.lockedCount,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        YattaPrimaryButton(
            text = stringResource(R.string.metadata_match_write_back),
            onClick = { onEvent(MetadataMatchEvent.ConfirmWriteBack) },
            enabled = review.includedCount > 0,
        )
    }
}
