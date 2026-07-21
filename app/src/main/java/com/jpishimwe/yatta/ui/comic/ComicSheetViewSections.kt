package com.jpishimwe.yatta.ui.comic

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicFilePath
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassChip
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.Spacing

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
 * Progress readout (task 5) — "page N of M" and a hairline bar seeded to the cover's colour. Pure
 * display: the read/unread control is now a row in the sheet's [com.jpishimwe.yatta.ui.designsystem.SheetTray],
 * not a toggle here, so this composable emits no events. [progressColor] is the cover seed already
 * clamped by [com.jpishimwe.yatta.ui.designsystem.clampSeedFill] (shared with the seeded primary
 * button so bar and button read as one accent); it clears WCAG's 3:1 non-text minimum against the
 * track and must never be used as text.
 */
@Composable
internal fun ComicSheetProgressRow(
    cwp: ComicWithProgress,
    progressColor: Color,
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
            color = progressColor,
            trackColor = GlassBorderColor,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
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
