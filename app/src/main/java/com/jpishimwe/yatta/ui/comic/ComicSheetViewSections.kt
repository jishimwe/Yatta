package com.jpishimwe.yatta.ui.comic

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicFilePath
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaShapes

/** [ComicSheetMode.View]'s fact chips, credits grid, and file-facts strip — the editorial detail
 * card's supporting sections, under the header and above the action rows. */
@Composable
internal fun ComicSheetChips(
    metadata: ComicMetadata?,
    modifier: Modifier = Modifier,
) {
    if (metadata == null) return
    val chips =
        buildList {
            metadata.genre?.takeIf { it.isNotBlank() }?.let { add(it) }
            listOfNotNull(metadata.publisher?.takeIf { it.isNotBlank() }, metadata.year?.toString())
                .joinToString(" · ")
                .takeIf { it.isNotBlank() }
                ?.let { add(it) }
            metadata.readingDirection?.let {
                add(if (it == ReadingDirection.Rtl) "RTL" else "LTR")
            }
        }
    if (chips.isEmpty()) return
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        chips.forEach { GlassChip(it) }
    }
}

@Composable
private fun GlassChip(label: String) {
    Box(
        modifier =
            Modifier
                .clip(YattaShapes.chip)
                .border(1.dp, GlassBorderColor, YattaShapes.chip)
                .padding(horizontal = Spacing.sm, vertical = 4.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = GlassContentColor)
    }
}

@Composable
internal fun ComicSheetCredits(
    metadata: ComicMetadata?,
    modifier: Modifier = Modifier,
) {
    val credits =
        buildList {
            metadata?.writer?.takeIf { it.isNotBlank() }?.let {
                add(stringResource(R.string.metadata_edit_field_writer) to it)
            }
            metadata?.penciller?.takeIf { it.isNotBlank() }?.let {
                add(stringResource(R.string.metadata_edit_field_penciller) to it)
            }
        }
    if (credits.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        credits.forEach { (label, value) ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = GlassMutedColor,
                    modifier = Modifier.width(100.dp),
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    color = GlassContentColor,
                )
            }
        }
    }
}

/**
 * Read/unread as a two-segment toggle rather than two stacked "Mark as…" rows — a comic's read
 * status is a state to reflect, not a list of one-shot actions to pick from (the segmented-button
 * style already used for reading direction in edit mode, [ComicSheetReadingSection]). Tapping the
 * already-selected segment is a no-op; only the transition fires an event.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ComicSheetReadStatusToggle(
    completed: Boolean,
    onEvent: (ComicSheetEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = !completed,
            onClick = { if (completed) onEvent(ComicSheetEvent.MarkUnread) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            label = { Text(stringResource(R.string.cover_actions_status_unread)) },
        )
        SegmentedButton(
            selected = completed,
            onClick = { if (!completed) onEvent(ComicSheetEvent.MarkRead) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            label = { Text(stringResource(R.string.cover_actions_status_read)) },
        )
    }
}

@Composable
internal fun ComicSheetFileFacts(
    format: String,
    pageCount: Int,
    fileUri: String,
    modifier: Modifier = Modifier,
) {
    val pagesText =
        if (pageCount > 0) {
            pluralStringResource(R.plurals.library_page_count_badge, pageCount, pageCount)
        } else {
            null
        }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = listOfNotNull(format, pagesText).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = GlassMutedColor,
        )
        ComicFilePath.folderLabel(fileUri)?.let { folder ->
            Text(
                text = folder,
                style = MaterialTheme.typography.bodySmall,
                color = GlassMutedColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
