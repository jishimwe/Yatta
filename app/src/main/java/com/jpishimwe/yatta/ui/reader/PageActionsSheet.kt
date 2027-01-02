package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.reader.decode.THUMB_TARGET_PX
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.ObjectSheetArtWidth
import com.jpishimwe.yatta.ui.designsystem.ObjectSheetHeader
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.SheetIconButton
import com.jpishimwe.yatta.ui.designsystem.SheetTray
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaBottomSheet
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.modalDismiss
import kotlinx.coroutines.launch
import java.io.File

private const val COMIC_INFO_ROW_ANCHOR_KEY = "page-actions-comic-info-row"
private const val REPORT_PROBLEM_ROW_ANCHOR_KEY = "page-actions-report-problem-row"

/**
 * Page-actions bottom sheet opened by long-pressing a page (anchored to the touch point) or the
 * chrome overflow menu (anchored to its button) — see [ModalAnchor]/`Modifier.modalAnchor`
 * (anchored-modals plan, Stage 4 task 14).
 *
 * Built directly on [YattaBottomSheet] + [ObjectSheetHeader] (modal-grammar plan Stage 3) — an
 * object sheet, not a task panel, so it shares `ComicSheet`/`CoverActionsSheet`'s header language
 * (72 dp art, `headlineSmall` name) rather than `YattaActionSheet`'s plain one.
 *
 * Identity header (task 11): [thumbnailFile] supplies the same small bitmap the page grid already
 * generates via `PageThumbnailStore`, so this costs no extra decode; [seriesVolumeLabel] is already
 * resolved in `ReaderViewModel.resolveNeighbours`, and [writer]/[year] come from
 * `ComicSource.metadata()` (`ReaderViewModel.loadMetadataSummary`).
 *
 * Hand-offs sit exactly where the rest of the object-sheet family keeps them (`ComicSheet`): Share /
 * Save to gallery / Copy image are OS-trained glyphs, so they live in the header's trailing cluster —
 * left of the close ✕, as [SheetIconButton]s — the family's one home for hand-offs, rather than a
 * separate divided cluster at the tray's foot. [PageAction.SetAsCover]/[PageAction.ComicInfo]/
 * [PageAction.ReportProblem] are in-app decisions with no settled glyph, so they stay labelled
 * rows in a [SheetTray]. [onOpenComicInfo] opens the combined comic sheet (D8, unified-modals
 * stage 6), anchored to this row (chained anchoring, task 15), omitted entirely when [comicId] is
 * null (task 14). [onReportProblem] opens the user-initiated bug-report sheet
 * (crash-visibility-plan Layer 7, #41) the same anchored way, always present regardless of
 * [comicId] (a `ReportContext` needs only the reader's own state).
 */
@Composable
fun PageActionsSheet(
    pageIndex: Int,
    pageCount: Int,
    comicId: Long?,
    seriesVolumeLabel: String?,
    comicKey: String,
    writer: String?,
    year: Int?,
    thumbnailFile: suspend (Int) -> File?,
    onDismiss: () -> Unit,
    onEvent: (ReaderEvent) -> Unit,
    onOpenComicInfo: (ModalAnchor?) -> Unit,
    onReportProblem: (ModalAnchor?) -> Unit,
    getPageFile: suspend (Int) -> File?,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val trayActions =
        pageActions(comicId).filter {
            it.action == PageAction.SetAsCover ||
                it.action == PageAction.ComicInfo ||
                it.action == PageAction.ReportProblem
        }

    YattaBottomSheet(
        onDismiss = onDismiss,
        modifier = modifier,
        anchor = anchor,
    ) {
        // Closes through the sheet's exit animation — see LocalModalDismissRequest.
        val dismiss = modalDismiss(onDismiss)

        ObjectSheetHeader(
            art = {
                PageActionsThumbnail(
                    pageIndex = pageIndex,
                    comicKey = comicKey,
                    thumbnailFile = thumbnailFile,
                )
            },
            name = {
                Text(
                    text =
                        seriesVolumeLabel
                            ?: stringResource(R.string.reader_page_actions_title, pageIndex + 1),
                    style = MaterialTheme.typography.headlineSmall,
                    color = GlassContentColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            onClose = onDismiss,
            closeContentDescription = stringResource(R.string.metadata_edit_close_desc),
            facts = {
                Text(
                    text =
                        stringResource(
                            R.string.reader_page_actions_info_detail,
                            pageIndex + 1,
                            pageCount,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = GlassMutedColor,
                )
                val creditLine = listOfNotNull(writer, year?.toString()).joinToString(" · ")
                if (creditLine.isNotEmpty()) {
                    Text(
                        text = creditLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = GlassMutedColor,
                    )
                }
            },
            handoffs = {
                SheetIconButton(
                    icon = YattaIcons.Share,
                    contentDescription = stringResource(R.string.reader_page_actions_share),
                    onClick = {
                        scope.launch {
                            getPageFile(pageIndex)?.let { file -> sharePageFile(context, file) }
                        }
                        dismiss()
                    },
                )
                SheetIconButton(
                    icon = YattaIcons.Download,
                    contentDescription = stringResource(R.string.reader_page_actions_save_gallery),
                    onClick = {
                        scope.launch {
                            getPageFile(pageIndex)?.let { file -> savePageToGallery(context, file) }
                        }
                        dismiss()
                    },
                )
                SheetIconButton(
                    icon = YattaIcons.Copy,
                    contentDescription = stringResource(R.string.reader_page_actions_copy_image),
                    onClick = {
                        scope.launch {
                            getPageFile(pageIndex)?.let { file -> copyPageImage(context, file) }
                        }
                        dismiss()
                    },
                )
            },
        )

        SheetTray(
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        ) {
            trayActions.forEach { item ->
                when (item.action) {
                    PageAction.SetAsCover ->
                        SheetAction(
                            icon = YattaIcons.Image,
                            label = stringResource(R.string.reader_page_actions_set_cover),
                            enabled = item.enabled,
                            onClick = {
                                onEvent(ReaderEvent.SetCoverFromPage(pageIndex))
                                dismiss()
                            },
                            dense = true,
                        )
                    PageAction.ComicInfo ->
                        SheetAction(
                            icon = YattaIcons.BookOpen,
                            label = stringResource(R.string.reader_page_actions_comic_info),
                            enabled = item.enabled,
                            onClick = {
                                onOpenComicInfo(
                                    ModalAnchor.Live(COMIC_INFO_ROW_ANCHOR_KEY),
                                )
                                dismiss()
                            },
                            modifier = Modifier.modalAnchor(COMIC_INFO_ROW_ANCHOR_KEY),
                            dense = true,
                        )
                    PageAction.ReportProblem ->
                        SheetAction(
                            icon = YattaIcons.Info,
                            label = stringResource(R.string.reader_page_actions_report_problem),
                            enabled = item.enabled,
                            onClick = {
                                onReportProblem(
                                    ModalAnchor.Live(REPORT_PROBLEM_ROW_ANCHOR_KEY),
                                )
                                dismiss()
                            },
                            modifier = Modifier.modalAnchor(REPORT_PROBLEM_ROW_ANCHOR_KEY),
                            dense = true,
                        )
                    else -> {}
                }
            }
        }
    }
}

@Composable
private fun PageActionsThumbnail(
    pageIndex: Int,
    comicKey: String,
    thumbnailFile: suspend (Int) -> File?,
) {
    val currentThumbnailFile by rememberUpdatedState(thumbnailFile)
    val file by produceState<File?>(initialValue = null, comicKey, pageIndex) {
        value = currentThumbnailFile(pageIndex)
    }
    Box(
        modifier =
            Modifier
                .width(ObjectSheetArtWidth)
                .aspectRatio(2f / 3f)
                .clip(YattaShapes.cover)
                .background(GlassBorderColor),
    ) {
        file?.let { thumb ->
            val context = LocalContext.current
            AsyncImage(
                model =
                    ImageRequest
                        .Builder(context)
                        .data(thumb)
                        .size(THUMB_TARGET_PX)
                        .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
