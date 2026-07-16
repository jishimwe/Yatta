package com.jpishimwe.yatta.ui.metadata

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicDisplayName
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaPrimaryButton

@Composable
fun MetadataMatchReviewContent(
    state: MetadataMatchUiState.Review,
    onEvent: (MetadataMatchEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        when {
            state.isLoading ->
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

            state.error != null ->
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.metadata_match_aggregate_error, state.error),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(Spacing.lg),
                    )
                }

            else ->
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    item { MetadataReviewHeader(state) }
                    items(state.entries, key = { it.comic.id }) { reviewEntry ->
                        MatchReviewEntryRow(
                            reviewEntry = reviewEntry,
                            availableVolumes = state.availableVolumes,
                            onEvent = onEvent,
                        )
                        HorizontalDivider()
                    }
                }
        }

        YattaPrimaryButton(
            text = stringResource(R.string.metadata_match_write_back),
            onClick = { onEvent(MetadataMatchEvent.ConfirmWriteBack) },
            enabled =
                !state.isLoading && state.error == null && state.entries.any { !it.entry.skipped },
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
        )
    }
}

@Composable
private fun MetadataReviewHeader(state: MetadataMatchUiState.Review) {
    val count = state.entries.size
    Column(modifier = Modifier.padding(bottom = Spacing.sm)) {
        Text(state.series.title, style = MaterialTheme.typography.titleLarge)
        Text(
            LocalResources.current.getQuantityString(
                R.plurals.metadata_match_review_subtitle,
                count,
                count,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.editionLabel?.let { label ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
            ) {
                Text(
                    stringResource(R.string.metadata_match_edition_notice, label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(Spacing.md),
                )
            }
        }
    }
}

@Composable
private fun MatchReviewEntryRow(
    reviewEntry: MatchReviewEntry,
    availableVolumes: List<String>,
    onEvent: (MetadataMatchEvent) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val entry = reviewEntry.entry
    val comicId = reviewEntry.comic.id

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                ComicDisplayName.label(reviewEntry.comic, reviewEntry.comic.seriesName),
                style = MaterialTheme.typography.bodyLarge,
            )
            Row {
                Checkbox(
                    checked = entry.skipped,
                    onCheckedChange = { onEvent(MetadataMatchEvent.ToggleSkip(comicId)) },
                )
                Text(
                    stringResource(R.string.metadata_match_entry_skip),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                Checkbox(
                    checked = entry.applySeriesOnly,
                    onCheckedChange = { onEvent(MetadataMatchEvent.ToggleSeriesOnly(comicId)) },
                )
                Text(
                    stringResource(R.string.metadata_match_entry_series_only),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
        }

        Box {
            OutlinedButton(onClick = { menuExpanded = true }) {
                Text(
                    if (entry.matchedVolume != null) {
                        stringResource(R.string.metadata_match_entry_volume, entry.matchedVolume)
                    } else {
                        stringResource(R.string.metadata_match_entry_unmatched)
                    },
                )
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                availableVolumes.forEach { volume ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.metadata_match_entry_volume, volume),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onEvent(MetadataMatchEvent.RemapVolume(comicId, volume))
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.metadata_match_entry_unmatched)) },
                    onClick = {
                        menuExpanded = false
                        onEvent(MetadataMatchEvent.RemapVolume(comicId, null))
                    },
                )
            }
        }
    }
}
