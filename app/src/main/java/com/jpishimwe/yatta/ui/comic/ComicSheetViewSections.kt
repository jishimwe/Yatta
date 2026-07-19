package com.jpishimwe.yatta.ui.comic

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicFilePath
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.YattaSlidingPillToggle

/** Comma-delimited `ComicInfo.xml` genre string → one trimmed, non-blank entry per chip (task 7).
 * Pure so it's unit-testable without a Compose rule, unlike [ComicSheetChips] itself. */
fun splitGenres(genre: String?): List<String> =
    genre
        ?.split(',')
        ?.map { it.trim() }
        ?.filter { it.isNotBlank() }
        .orEmpty()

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
            // One chip per genre, not one chip for the whole comma-delimited string — a five-genre
            // ComicInfo.xml value would otherwise be a single unwrappable chip that pushes every
            // chip after it off the sheet (task 7).
            addAll(splitGenres(metadata.genre))
            listOfNotNull(metadata.publisher?.takeIf { it.isNotBlank() }, metadata.year?.toString())
                .joinToString(" · ")
                .takeIf { it.isNotBlank() }
                ?.let { add(it) }
            metadata.readingDirection?.let {
                add(if (it == ReadingDirection.Rtl) "RTL" else "LTR")
            }
        }
    if (chips.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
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
 * Progress readout (task 5) plus the read/unread toggle, as one row — "page N of M" and a hairline
 * bar say *how far*; the toggle stays the trailing control for the one-tap "mark done/undo" case a
 * bare percentage can't express — stacked below rather than beside it, since
 * [YattaSlidingPillToggle] always sizes itself to `fillMaxWidth()` internally and would otherwise
 * starve a `Row`-sibling text column down to near-zero width. Read/unread is a two-segment toggle
 * rather than two stacked "Mark as…" rows — a comic's read status is a state to reflect, not a list
 * of one-shot actions to pick from (the segmented-button style already used for reading direction in
 * edit mode, [ComicSheetReadingSection]). Tapping the already-selected segment is a no-op; only the
 * transition fires an event.
 */
@Composable
internal fun ComicSheetProgressRow(
    cwp: ComicWithProgress,
    onEvent: (ComicSheetEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        val progress = cwp.progress
        val pageCount = cwp.comic.pageCount
        Text(
            text =
                if (progress != null && pageCount > 0) {
                    stringResource(R.string.comic_sheet_page_of, progress.page + 1, pageCount)
                } else {
                    stringResource(R.string.comic_sheet_not_started)
                },
            style = MaterialTheme.typography.bodySmall,
            color = GlassMutedColor,
        )
        LinearProgressIndicator(
            progress = { cwp.progressFraction },
            color = GlassContentColor,
            trackColor = GlassBorderColor,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
        )
        YattaSlidingPillToggle(
            options = listOf(false, true),
            selectedOption = cwp.progress?.completed == true,
            onOptionSelected = { isCompleted ->
                if (isCompleted) {
                    onEvent(ComicSheetEvent.MarkRead)
                } else {
                    onEvent(ComicSheetEvent.MarkUnread)
                }
            },
            labelProvider = { isCompleted ->
                stringResource(
                    if (isCompleted) {
                        R.string.cover_actions_status_read
                    } else {
                        R.string.cover_actions_status_unread
                    },
                )
            },
            modifier = Modifier.padding(top = Spacing.sm),
        )
    }
}

/** The comic's folder, the only fact left here once task 6 promoted format/page-count into the
 * header (where it no longer duplicates this strip) and out of this one. */
@Composable
internal fun ComicSheetFileFacts(
    fileUri: String,
    modifier: Modifier = Modifier,
) {
    val folder = ComicFilePath.folderLabel(fileUri) ?: return
    Text(
        text = folder,
        style = MaterialTheme.typography.bodySmall,
        color = GlassMutedColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth(),
    )
}
