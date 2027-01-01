package com.jpishimwe.yatta.ui.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.window.core.layout.WindowSizeClass
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReportContext
import com.jpishimwe.yatta.model.toReportString
import com.jpishimwe.yatta.ui.comic.ComicSheet
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.YattaDialog
import com.jpishimwe.yatta.ui.settings.ReportProblemSheet
import java.io.File

/**
 * [LoadedReader]'s sheets and dialogs — the page-actions sheet, the combined comic sheet, the
 * user-initiated bug-report sheet, the volume-switch resume prompt and the direction-default
 * confirmation. Grouped here so [LoadedReader] reads as pager host + chrome; every show/anchor flag
 * stays hoisted in [LoadedReader] (state hoisting) and is threaded down as plain values + lambdas.
 */
@Composable
internal fun ReaderModalLayer(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    gestureState: ReaderGestureState,
    thumbnailFile: suspend (Int) -> File?,
    getPageFile: suspend (Int) -> File?,
    windowSizeClass: WindowSizeClass,
    showComicInfo: Boolean,
    comicInfoAnchor: ModalAnchor?,
    onOpenComicInfo: (ModalAnchor?) -> Unit,
    onDismissComicInfo: () -> Unit,
    showReportProblem: Boolean,
    reportProblemAnchor: ModalAnchor?,
    reportContext: ReportContext?,
    onOpenReportProblem: (ModalAnchor?, ReportContext) -> Unit,
    onDismissReportProblem: () -> Unit,
    showDirectionDefaultPrompt: Boolean,
    onDismissDirectionDefaultPrompt: () -> Unit,
    onOpenSeries: ((seriesId: Long) -> Unit)?,
    onMatchMetadata: ((seriesId: Long) -> Unit)?,
) {
    val pageActionsIndex by gestureState.pageActionsIndex
    val pageActionsAnchor by gestureState.pageActionsAnchor

    // Page-actions sheet — opened by long-press (anchored to the touch point) or the Display
    // panel's "Page actions…" row (anchored to that row); see PageImageSurface/ReaderDisplayPanel.
    if (pageActionsIndex != null) {
        PageActionsSheet(
            pageIndex = pageActionsIndex!!,
            pageCount = state.pageCount,
            comicId = state.comicId,
            seriesVolumeLabel = state.seriesVolumeLabel,
            comicKey = state.comicKey,
            writer = state.writer,
            year = state.year,
            thumbnailFile = thumbnailFile,
            onDismiss = { gestureState.hidePageActions() },
            onEvent = onEvent,
            onOpenComicInfo = onOpenComicInfo,
            onReportProblem = { anchor ->
                // Captured now, from state.currentPage — not this sheet's own pageIndex param,
                // which can differ when opened from the page grid on a different page than the
                // one currently being read (task 20: "what I was looking at when I noticed the
                // bug" means the latter).
                val context =
                    ReportContext(
                        comicLabel = state.seriesVolumeLabel,
                        readingMode = state.readingMode.name,
                        pageIndex = state.currentPage,
                        pageCount = state.pageCount,
                        direction = state.direction.name,
                        windowWidthSizeClass = windowSizeClass.widthClassLabel(),
                        filterSpec = state.filterSpec.toReportString(),
                    )
                onOpenReportProblem(anchor, context)
            },
            getPageFile = getPageFile,
            anchor = pageActionsAnchor,
        )
    }

    // The combined comic sheet (D8, unified-modals stage 6) — "Comic info…" from the page
    // actions sheet above, chained-anchored to that row (anchored-modals plan, Stage 4 task 15).
    // state.comicId is re-checked here (not just at dispatch time) since it's null until
    // resolveNeighbours completes.
    val comicId = state.comicId
    if (showComicInfo && comicId != null) {
        ComicSheet(
            comicId = comicId,
            onDismiss = onDismissComicInfo,
            anchor = comicInfoAnchor,
            // Both close the sheet before navigating away, same as every other in-tray
            // dismiss-then-act row (modal-grammar plan Stage 4, task 13) — the reader is
            // otherwise a dead end for reaching a comic's series or its match flow.
            onMatchMetadata = { seriesId ->
                onDismissComicInfo()
                onMatchMetadata?.invoke(seriesId)
            },
            onOpenSeries = { seriesId ->
                onDismissComicInfo()
                onOpenSeries?.invoke(seriesId)
            },
        )
    }

    // The user-initiated bug-report sheet (crash-visibility-plan Layer 7, #41) — "Report a
    // problem" from the page actions sheet above, chained-anchored to that row (anchored-modals
    // plan, Stage 4). reportContext is a frozen snapshot built at tap time (Approach: "the
    // context snapshot is captured at the call site, not read live by the sheet").
    if (showReportProblem) {
        ReportProblemSheet(
            context = reportContext,
            onDismiss = onDismissReportProblem,
            anchor = reportProblemAnchor,
        )
    }

    // Volume-switch resume prompt (#24) — a `Next` over-pull into a volume with saved progress
    // asks rather than silently resuming there; see ReaderUiState.Loaded.pendingVolumeSwitch.
    val pendingVolumeSwitch = state.pendingVolumeSwitch
    if (pendingVolumeSwitch != null) {
        YattaDialog(
            title =
                stringResource(
                    R.string.reader_volume_switch_title,
                    pendingVolumeSwitch.title,
                ),
            body =
                stringResource(
                    R.string.reader_volume_switch_body,
                    pendingVolumeSwitch.savedPage + 1,
                ),
            confirmLabel = stringResource(R.string.reader_volume_switch_start_over),
            onConfirm = { onEvent(ReaderEvent.ResolveVolumeSwitch(startFromBeginning = true)) },
            dismissLabel =
                stringResource(
                    R.string.hero_cta_resume_page,
                    pendingVolumeSwitch.savedPage + 1,
                ),
            onDismiss = {
                onEvent(
                    ReaderEvent.ResolveVolumeSwitch(startFromBeginning = false),
                )
            },
            onCancel = { onEvent(ReaderEvent.CancelVolumeSwitch) },
        )
    }

    // The direction pill's long-press confirmation (#32/N7) — promoting to the app-wide
    // default is a one-way write, so this gives it a beat to read before it commits, unlike the
    // plain tap (which just pins this comic, no dialog).
    if (showDirectionDefaultPrompt) {
        val directionName =
            stringResource(
                if (state.direction == ReadingDirection.Ltr) {
                    R.string.reader_direction_ltr_name
                } else {
                    R.string.reader_direction_rtl_name
                },
            )
        YattaDialog(
            title = stringResource(R.string.reader_direction_default_title, directionName),
            body = stringResource(R.string.reader_direction_default_body),
            confirmLabel = stringResource(R.string.reader_direction_default_confirm),
            onConfirm = {
                onEvent(ReaderEvent.PromoteDirectionToDefault)
                onDismissDirectionDefaultPrompt()
            },
            dismissLabel = stringResource(R.string.reader_direction_default_cancel),
            onDismiss = onDismissDirectionDefaultPrompt,
        )
    }
}

private fun WindowSizeClass.widthClassLabel(): String =
    when {
        isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXTRA_LARGE_LOWER_BOUND) -> "EXTRA_LARGE"
        isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND) -> "LARGE"
        isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) -> "EXPANDED"
        isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) -> "MEDIUM"
        else -> "COMPACT"
    }
