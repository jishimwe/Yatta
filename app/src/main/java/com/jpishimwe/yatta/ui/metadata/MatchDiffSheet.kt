package com.jpishimwe.yatta.ui.metadata

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.data.metadata.write.DiffFieldStatus
import com.jpishimwe.yatta.data.metadata.write.MetadataFieldDiff
import com.jpishimwe.yatta.model.ComicDisplayName
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.SheetCover
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes

/**
 * A volume's field-by-field diff, opened from [MatchModeCoverCard]'s Info button
 * (match-review-diff plan Stage 3) — renders [com.jpishimwe.yatta.data.metadata.write.MetadataDiff]'s
 * projection directly, so what this shows and what the write-back actually does cannot disagree.
 */
@Composable
fun MatchDiffSheet(
    review: MetadataMatchUiState.Review,
    seriesName: String?,
    onEvent: (MetadataMatchEvent) -> Unit,
) {
    val diff = review.openDiff ?: return
    val reviewEntry = review.entries.firstOrNull { it.comic.id == diff.comicId } ?: return

    YattaActionSheet(
        title = ComicDisplayName.label(reviewEntry.comic, seriesName),
        onDismiss = { onEvent(MetadataMatchEvent.CloseDiff) },
        leading = { SheetCover(reviewEntry.comic.coverThumbPath) },
        supporting = {
            Text(
                text =
                    reviewEntry.entry.matchedVolume?.let {
                        stringResource(R.string.metadata_match_entry_volume, it)
                    } ?: stringResource(R.string.metadata_match_entry_unmatched),
                style = MaterialTheme.typography.bodySmall,
                color = GlassMutedColor,
            )
        },
    ) {
        when (diff) {
            is ComicDiffState.Loading -> MatchDiffLoading()
            is ComicDiffState.Loaded ->
                MatchDiffFields(
                    fields = diff.fields,
                    modifier =
                        Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                )
        }
    }
}

/** Field-shaped skeleton (task 15, rule 5: "a modal never spins") — matches
 * [com.jpishimwe.yatta.ui.metadata.MetadataSearchResultSkeleton]'s bar recipe, one skeleton row per
 * [DiffFieldRow] the loaded state will render in its place. */
private const val DIFF_SKELETON_ROW_COUNT = 4

@Composable
private fun MatchDiffLoading() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        repeat(DIFF_SKELETON_ROW_COUNT) { DiffFieldRowSkeleton() }
    }
}

@Composable
private fun DiffFieldRowSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth(0.25f)
                    .height(12.dp)
                    .clip(YattaShapes.chip)
                    .background(GlassBorderColor),
        )
        Box(
            modifier =
                Modifier
                    .fillMaxWidth(0.6f)
                    .height(16.dp)
                    .clip(YattaShapes.chip)
                    .background(GlassBorderColor),
        )
    }
}

@Composable
private fun MatchDiffFields(
    fields: List<MetadataFieldDiff>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        fields.forEach { diff -> DiffFieldRow(diff) }
    }
}

@Composable
private fun DiffFieldRow(diff: MetadataFieldDiff) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Text(
                text = stringResource(diff.field.labelRes()),
                style = MaterialTheme.typography.labelMedium,
                color = GlassMutedColor,
            )
            if (diff.status == DiffFieldStatus.Locked) {
                Icon(
                    imageVector = YattaIcons.Lock,
                    contentDescription = null,
                    tint = GlassMutedColor,
                    modifier = Modifier.height(14.dp),
                )
            }
        }
        when (diff.status) {
            DiffFieldStatus.Changed ->
                DiffValueChange(
                    diff.current,
                    diff.incoming,
                    strikeIncoming = false,
                )
            DiffFieldStatus.Locked -> {
                DiffValueChange(
                    diff.current,
                    diff.incoming,
                    strikeIncoming = true,
                )
                // Unmistakably read-only (task 16) — the lock glyph beside the label above sat
                // with no caption of its own, reading as a control whose actual toggle lives on
                // the match-mode tile behind this sheet, not here.
                Text(
                    text = stringResource(R.string.metadata_match_diff_locked_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = GlassMutedColor,
                )
            }
            DiffFieldStatus.Unchanged -> DiffSingleValue(diff.current)
            DiffFieldStatus.NotApplicable -> {
                DiffSingleValue(diff.current)
                Text(
                    text = stringResource(R.string.metadata_match_diff_not_applicable),
                    style = MaterialTheme.typography.bodySmall,
                    color = GlassMutedColor,
                )
            }
        }
    }
}

@Composable
private fun DiffSingleValue(value: String?) {
    Text(
        text = value?.ifBlank { null } ?: stringResource(R.string.metadata_match_diff_blank),
        style = MaterialTheme.typography.bodyMedium,
        color = GlassContentColor,
    )
}

@Composable
private fun DiffValueChange(
    current: String?,
    incoming: String?,
    strikeIncoming: Boolean,
) {
    val blank = stringResource(R.string.metadata_match_diff_blank)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            text = current?.ifBlank { null } ?: blank,
            style = MaterialTheme.typography.bodyMedium,
            color = GlassMutedColor,
        )
        Text(
            text = stringResource(R.string.metadata_match_diff_arrow),
            style = MaterialTheme.typography.bodyMedium,
            color = GlassMutedColor,
        )
        Text(
            text = incoming?.ifBlank { null } ?: blank,
            style =
                MaterialTheme.typography.bodyMedium.copy(
                    textDecoration = if (strikeIncoming) TextDecoration.LineThrough else null,
                ),
            color = if (strikeIncoming) GlassMutedColor else GlassContentColor,
        )
    }
}

private fun MetadataField.labelRes(): Int =
    when (this) {
        MetadataField.Title -> R.string.metadata_edit_field_title
        MetadataField.Series -> R.string.metadata_edit_field_series
        MetadataField.IssueNumber -> R.string.metadata_edit_field_issue_number
        MetadataField.Volume -> R.string.metadata_edit_field_volume
        MetadataField.Summary -> R.string.metadata_edit_field_summary
        MetadataField.Writer -> R.string.metadata_edit_field_writer
        MetadataField.Penciller -> R.string.metadata_edit_field_penciller
        MetadataField.Genre -> R.string.metadata_edit_field_genre
        MetadataField.Publisher -> R.string.metadata_edit_field_publisher
        MetadataField.Year -> R.string.metadata_edit_field_year
    }
