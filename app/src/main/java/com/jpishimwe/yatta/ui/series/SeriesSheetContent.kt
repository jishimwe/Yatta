package com.jpishimwe.yatta.ui.series

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.model.seriesFacts
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.GlassChip
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.InlineConfirmStrip
import com.jpishimwe.yatta.ui.designsystem.ObjectSheetArtWidth
import com.jpishimwe.yatta.ui.designsystem.ObjectSheetHeader
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.SheetCover
import com.jpishimwe.yatta.ui.designsystem.SheetTray
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaPrimaryButton
import com.jpishimwe.yatta.ui.designsystem.clampSeedFill
import com.jpishimwe.yatta.ui.designsystem.modalDismiss
import com.jpishimwe.yatta.ui.designsystem.onSeedColor
import com.jpishimwe.yatta.ui.designsystem.rememberCoverSeedColor
import com.jpishimwe.yatta.ui.designsystem.seriesFactsStrings

/**
 * The series sheet's body (modal-grammar plan Stage 5, D2-equivalent) — an editorial detail card:
 * a cover-seed header with a progress line, summary prose, genre/demographic/year chips, an
 * author/artist credits row, and the ported `CoverActionsSheet` series action rows. View mode
 * only — see [SeriesSheetUiState]'s doc.
 */
@Composable
fun SeriesSheetContent(
    uiState: SeriesSheetUiState,
    onEvent: (SeriesSheetEvent) -> Unit,
    onDismiss: () -> Unit,
    paletteCache: CoverPaletteCache,
    modifier: Modifier = Modifier,
    onReadNext: (() -> Unit)? = null,
    onMatchMetadata: (() -> Unit)? = null,
) {
    // Content-sized, same recipe as ComicSheetContent — a ceiling, not a target.
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val maxSheetHeight = maxHeight * 0.92f
        Column(modifier = Modifier.fillMaxWidth().heightIn(max = maxSheetHeight)) {
            when (uiState) {
                SeriesSheetUiState.Loading -> SeriesSheetSkeleton(onDismiss)
                SeriesSheetUiState.Error ->
                    SeriesSheetErrorBody(
                        onDismiss = onDismiss,
                        onRetry = { onEvent(SeriesSheetEvent.Retry) },
                    )
                is SeriesSheetUiState.Loaded ->
                    SeriesSheetBody(
                        state = uiState,
                        onEvent = onEvent,
                        onDismiss = onDismiss,
                        paletteCache = paletteCache,
                        onReadNext = onReadNext,
                        onMatchMetadata = onMatchMetadata,
                    )
            }
        }
    }
}

@Composable
private fun SeriesSheetBody(
    state: SeriesSheetUiState.Loaded,
    onEvent: (SeriesSheetEvent) -> Unit,
    onDismiss: () -> Unit,
    paletteCache: CoverPaletteCache,
    onReadNext: (() -> Unit)?,
    onMatchMetadata: (() -> Unit)?,
) {
    val series = state.series
    val metadata = state.metadata
    val seedColor = rememberCoverSeedColor(series.coverThumbPath, paletteCache)

    // Closes through the sheet's exit animation — see LocalModalDismissRequest.
    val dismiss = modalDismiss(onDismiss)

    // ReadNext/MatchMetadata are the caller's navigation to own, not a ViewModel concern —
    // intercepted here rather than reaching SeriesSheetViewModel (see each event's doc).
    val dispatch: (SeriesSheetEvent) -> Unit = { event ->
        when (event) {
            SeriesSheetEvent.ReadNext -> onReadNext?.invoke()
            SeriesSheetEvent.MatchMetadata -> onMatchMetadata?.invoke()
            else -> onEvent(event)
        }
    }

    val fill = clampSeedFill(seedColor)
    val onFill = onSeedColor(fill)

    Column(modifier = Modifier.fillMaxWidth()) {
        SeriesSheetHeader(
            series = series,
            seedColor = seedColor,
            progressColor = fill,
            onDismiss = onDismiss,
        )

        Column(
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.lg),
        ) {
            series.summary?.takeIf { it.isNotBlank() }?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlassContentColor,
                    modifier = Modifier.padding(top = Spacing.lg),
                )
            }

            SeriesSheetChips(metadata, modifier = Modifier.padding(top = Spacing.lg))
            SeriesSheetCredits(
                metadata,
                modifier = Modifier.padding(top = Spacing.lg, bottom = Spacing.lg),
            )
        }

        if (onReadNext != null) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.sm),
                horizontalArrangement = Arrangement.Center,
            ) {
                YattaPrimaryButton(
                    text = stringResource(R.string.cover_actions_read_next),
                    onClick = {
                        dispatch(SeriesSheetEvent.ReadNext)
                        dismiss()
                    },
                    containerColor = fill,
                    contentColor = onFill,
                    modifier = Modifier.widthIn(min = 180.dp),
                )
            }
        }

        SheetTray(
            modifier =
                Modifier.padding(
                    horizontal = Spacing.lg,
                    vertical = Spacing.sm,
                ),
        ) {
            seriesSheetActions(series).forEach { row ->
                SheetAction(
                    icon = row.icon,
                    label = row.label,
                    enabled = row.enabled,
                    onClick = {
                        dispatch(row.event)
                        if (row.dismissOnClick) dismiss()
                    },
                    dense = true,
                )
            }
        }

        // #81: "Mark series unread" resets every volume's progress in one shot — the tray row
        // above only ever requests this strip, never the reset itself (see
        // SeriesSheetEvent.RequestMarkUnread's doc).
        AnimatedVisibility(visible = state.isConfirmingMarkUnread) {
            InlineConfirmStrip(
                body =
                    pluralStringResource(
                        R.plurals.series_sheet_mark_unread_confirm_body,
                        series.comicCount,
                        series.comicCount,
                    ),
                cancelLabel = stringResource(R.string.series_sheet_mark_unread_cancel),
                confirmLabel = stringResource(R.string.series_sheet_mark_unread_confirm_action),
                onCancel = { dispatch(SeriesSheetEvent.CancelMarkUnread) },
                onConfirm = { dispatch(SeriesSheetEvent.MarkUnread) },
                modifier =
                    Modifier.padding(
                        horizontal = Spacing.lg,
                        vertical = Spacing.sm,
                    ),
            )
        }
    }
}

/** [ObjectSheetHeader] adopted (task 19) — facts and progress come from the same [seriesFacts]/
 * [seriesFactsStrings] formatter [com.jpishimwe.yatta.ui.library.SeriesInfoDetail] (retired by this
 * stage) and the series-detail hero already share, so this sheet's identity block agrees with
 * both instead of adding a fourth phrasing. No hand-offs, no edit — a series has no single file
 * to share, and edit is out of scope (see [SeriesSheetUiState]'s doc). */
@Composable
private fun SeriesSheetHeader(
    series: Series,
    seedColor: Color,
    progressColor: Color,
    onDismiss: () -> Unit,
) {
    val facts = seriesFactsStrings(seriesFacts(series))
    val progressFraction =
        if (series.comicCount > 0) series.completedCount.toFloat() / series.comicCount else null

    ObjectSheetHeader(
        art = {
            SheetCover(path = series.coverThumbPath, modifier = Modifier.width(ObjectSheetArtWidth))
        },
        name = {
            Text(
                text = series.name,
                style = MaterialTheme.typography.headlineSmall,
                color = GlassContentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        onClose = onDismiss,
        closeContentDescription = stringResource(R.string.metadata_edit_close_desc),
        seedColor = seedColor,
        facts = {
            Text(
                text = "${facts.volumeCount} · ${facts.completedCount}",
                style = MaterialTheme.typography.bodySmall,
                color = GlassMutedColor,
            )
            Text(
                text = facts.matched,
                style = MaterialTheme.typography.bodySmall,
                color = GlassMutedColor,
            )
            if (facts.status != null || facts.direction != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    facts.status?.let { GlassChip(it) }
                    facts.direction?.let { GlassChip(it) }
                }
            }
        },
        progressFraction = progressFraction,
        progressColor = progressColor,
    )
}
