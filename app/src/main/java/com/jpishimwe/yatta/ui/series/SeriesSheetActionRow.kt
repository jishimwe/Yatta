package com.jpishimwe.yatta.ui.series

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.designsystem.YattaIcons

/** One [SheetAction][com.jpishimwe.yatta.ui.designsystem.SheetAction] row in the series sheet's
 * [com.jpishimwe.yatta.ui.designsystem.SheetTray] — ported from the retired `CoverActionsSheet`'s
 * series case (`seriesCoverActions`). Read is not one of these: it's the seeded primary button
 * above the tray, same as `ComicSheet`. */
data class SeriesSheetActionRow(
    val icon: ImageVector,
    val label: String,
    val enabled: Boolean,
    val event: SeriesSheetEvent,
    val dismissOnClick: Boolean = false,
)

/**
 * Which [SeriesSheetEvent]s the tray offers, in order — pure, mirrors `comicSheetTrayEvents`.
 *
 * The read-state toggle mirrors the retired `CoverActionsSheet`'s own visual collapse of
 * MarkRead/MarkUnread into one row (it never let an in-progress series revert to unread from this
 * control either — only a fully-[ReadingStatus.Read] series offers "Mark as unread"): this is a
 * straight port, not new behavior.
 *
 * **Open series is deliberately absent** (action-parity table, modal-grammar plan) — this sheet
 * already shows everything the series-detail page's own identity would (summary, credits, genres,
 * progress), so a jump to that page from here would be a near no-op; unlike `ComicSheet`'s
 * `OpenSeries`, which crosses from the reader to a screen with genuinely different content.
 *
 * The unread side of the toggle fires [SeriesSheetEvent.RequestMarkUnread], not
 * [SeriesSheetEvent.MarkUnread] itself (#81) — it reveals `SeriesSheetContent`'s inline confirm
 * strip rather than wiping every volume's progress on the one tap.
 */
fun seriesSheetTrayEvents(series: Series): List<SeriesSheetEvent> =
    buildList {
        add(
            if (series.readingStatus == ReadingStatus.Read) {
                SeriesSheetEvent.RequestMarkUnread
            } else {
                SeriesSheetEvent.MarkRead
            },
        )
        add(SeriesSheetEvent.MatchMetadata)
        add(SeriesSheetEvent.RescanSeries)
    }

/** Resolves [seriesSheetTrayEvents] into the rows the tray renders — icon, label, and whether the
 * row dismisses the sheet on tap. */
@Composable
fun seriesSheetActions(series: Series): List<SeriesSheetActionRow> =
    seriesSheetTrayEvents(series).map { event ->
        when (event) {
            SeriesSheetEvent.MarkRead ->
                SeriesSheetActionRow(
                    icon = YattaIcons.Check,
                    label = stringResource(R.string.cover_actions_mark_read),
                    enabled = true,
                    event = event,
                )
            SeriesSheetEvent.RequestMarkUnread ->
                SeriesSheetActionRow(
                    icon = YattaIcons.Check,
                    label = stringResource(R.string.cover_actions_mark_unread),
                    enabled = true,
                    event = event,
                )
            SeriesSheetEvent.MatchMetadata ->
                SeriesSheetActionRow(
                    icon = YattaIcons.FindMetadata,
                    label = stringResource(R.string.cover_actions_match_metadata),
                    enabled = true,
                    event = event,
                    dismissOnClick = true,
                )
            SeriesSheetEvent.RescanSeries ->
                SeriesSheetActionRow(
                    icon = YattaIcons.Refresh,
                    label = stringResource(R.string.cover_actions_rescan_series),
                    enabled = true,
                    event = event,
                    dismissOnClick = true,
                )
            else ->
                error(
                    "seriesSheetTrayEvents never emits $event — every tray-worthy event has a " +
                        "branch above",
                )
        }
    }
