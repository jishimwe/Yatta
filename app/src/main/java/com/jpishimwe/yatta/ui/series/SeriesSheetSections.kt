package com.jpishimwe.yatta.ui.series

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassChip
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.SheetIconButton
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton

/** Genre/demographic/year chips (task 18) — none of which the series-detail hero or the retired
 * `SeriesInfoDetail` ever showed, since [SeriesMetadata] wasn't decoded anywhere but the match
 * flow's own review grid before this sheet. `null` when there's no fetched metadata at all. */
@Composable
internal fun SeriesSheetChips(
    metadata: SeriesMetadata?,
    modifier: Modifier = Modifier,
) {
    if (metadata == null) return
    val chips =
        buildList {
            addAll(metadata.genres.filter { it.isNotBlank() })
            listOfNotNull(
                metadata.demographic?.takeIf { it.isNotBlank() },
                metadata.year?.toString(),
            ).joinToString(" · ")
                .takeIf { it.isNotBlank() }
                ?.let { add(it) }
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

/** Author/artist credit rows (task 18) — mirrors
 * [com.jpishimwe.yatta.ui.comic.ComicSheetCredits]'s label:value layout. */
@Composable
internal fun SeriesSheetCredits(
    metadata: SeriesMetadata?,
    modifier: Modifier = Modifier,
) {
    val credits =
        buildList {
            metadata?.author?.takeIf { it.isNotBlank() }?.let {
                add(stringResource(R.string.series_sheet_field_author) to it)
            }
            metadata?.artist?.takeIf { it.isNotBlank() }?.let {
                add(stringResource(R.string.series_sheet_field_artist) to it)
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

/** Content-sized, not full-height — see `ComicSheetSkeleton`'s doc for why (the panel would
 * otherwise open near-full-height and visibly collapse onto the real, usually shorter body). */
@Composable
internal fun SeriesSheetSkeleton(onDismiss: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier =
                    Modifier
                        .width(72.dp)
                        .aspectRatio(2f / 3f)
                        .clip(YattaShapes.cover)
                        .background(GlassBorderColor),
            )
            SheetIconButton(
                icon = YattaIcons.Close,
                contentDescription = stringResource(R.string.metadata_edit_close_desc),
                onClick = onDismiss,
            )
        }
        Column(
            modifier =
                Modifier.fillMaxWidth().padding(
                    horizontal = Spacing.lg,
                    vertical = Spacing.lg,
                ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            repeat(3) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(GlassBorderColor),
                )
            }
        }
    }
}

/** [onRetry] re-runs the load — mirrors `ComicSheetErrorBody`'s doc: this fires when the series'
 * own Room row is gone (e.g. reconciled into another series mid-session by a metadata write-back),
 * so the message names the situation rather than the series. */
@Composable
internal fun SeriesSheetErrorBody(
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            horizontalArrangement = Arrangement.End,
        ) {
            SheetIconButton(
                icon = YattaIcons.Close,
                contentDescription = stringResource(R.string.metadata_edit_close_desc),
                onClick = onDismiss,
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.series_sheet_load_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = GlassContentColor,
                textAlign = TextAlign.Center,
            )
            YattaTonalButton(
                text = stringResource(R.string.reader_retry),
                onClick = onRetry,
                modifier = Modifier.padding(top = Spacing.lg),
            )
        }
    }
}
