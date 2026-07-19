package com.jpishimwe.yatta.ui.metadata

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.data.metadata.match.MatchEntry
import com.jpishimwe.yatta.model.ComicDisplayName
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.ui.designsystem.CoverCard
import com.jpishimwe.yatta.ui.designsystem.CoverPrimaryAction
import com.jpishimwe.yatta.ui.designsystem.CoverSelection
import com.jpishimwe.yatta.ui.designsystem.YattaIcons

/**
 * One volume, as reviewed in match mode — the same [CoverCard] that was already on screen, wearing
 * what the match knows about it.
 *
 * This replaces `MatchReviewEntryRow`, which described a cover in words ("Claymore - c001-004 (v01)")
 * on a screen you reached by leaving the covers behind. Here the row *is* the cover:
 * - **TopStart badge** — the matched volume, or "No match".
 * - **TopEnd** — included / left out.
 * - **Hairline** — this one found no volume and volume data is about to be written.
 * - **Tap** — include or leave out. The whole tile, rather than `MatchReviewEntryRow`'s 20 dp
 *   `Checkbox`.
 * - **Long-press** — remap, the same `DropdownMenu` as before, re-anchored to the tile.
 * - **BottomEnd** — [CoverPrimaryAction.Info] opens the per-volume diff (match-review-diff plan
 *   Stage 3), the opt-in file-IO tier — loading `ComicInfo.xml` only for the row the user opens.
 *
 * Reading progress and the read-check are deliberately absent: in match mode the question is what
 * gets written, and how far you got through a volume has no bearing on it.
 *
 * [lockedFields] adds a lock glyph to the TopStart badge when non-empty (match-review-diff plan
 * Stage 2) — Room-only, so this costs nothing to show for every tile in the grid.
 */
@Composable
fun MatchModeCoverCard(
    cwp: ComicWithProgress,
    seriesName: String?,
    entry: MatchEntry,
    availableVolumes: List<String>,
    seriesOnly: Boolean,
    lockedFields: Set<MetadataField>,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    onEvent: (MetadataMatchEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val included = !entry.skipped
    val unmatched = entry.matchedVolume == null

    Box(modifier = modifier) {
        CoverCard(
            coverPath = cwp.comic.coverThumbPath,
            title = ComicDisplayName.label(cwp.comic, seriesName),
            badgeLabel =
                entry.matchedVolume?.let {
                    stringResource(
                        R.string.metadata_match_entry_volume,
                        it,
                    )
                }
                    ?: stringResource(R.string.metadata_match_entry_unmatched),
            badgeIcon = if (lockedFields.isNotEmpty()) YattaIcons.Lock else null,
            selection = if (included) CoverSelection.Included else CoverSelection.Excluded,
            selectionDescription =
                stringResource(
                    if (included) {
                        R.string.metadata_match_include_desc
                    } else {
                        R.string.metadata_match_exclude_desc
                    },
                ),
            // Only a problem when a volume is what's being written. With series-info-only on, every
            // issue gets the same series fields whether or not it matched, so a hairline would be
            // crying wolf on every tile.
            outlineColor =
                if (unmatched && included && !seriesOnly) {
                    MaterialTheme.colorScheme.error
                } else {
                    null
                },
            primaryAction =
                CoverPrimaryAction.Info(
                    onClick = { onEvent(MetadataMatchEvent.OpenDiff(cwp.comic.id)) },
                ),
            onClick = { onEvent(MetadataMatchEvent.ToggleSkip(cwp.comic.id)) },
            onLongClick = { onMenuExpandedChange(true) },
        )

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { onMenuExpandedChange(false) },
        ) {
            availableVolumes.forEach { volume ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.metadata_match_entry_volume, volume)) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onEvent(MetadataMatchEvent.RemapVolume(cwp.comic.id, volume))
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.metadata_match_remap_none)) },
                onClick = {
                    onMenuExpandedChange(false)
                    onEvent(MetadataMatchEvent.RemapVolume(cwp.comic.id, null))
                },
            )
        }
    }
}
