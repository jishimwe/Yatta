package com.jpishimwe.yatta.ui.reader

import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.requireGlassModalController
import kotlinx.coroutines.launch
import java.io.File

private const val COMIC_INFO_ROW_ANCHOR_KEY = "page-actions-comic-info-row"

/**
 * Page-actions bottom sheet opened by long-pressing a page (anchored to the touch point) or the
 * chrome overflow menu (anchored to its button) — see [ModalAnchor]/`Modifier.modalAnchor`
 * (anchored-modals plan, Stage 4 task 14). Actions: Share (full-res via FileProvider), Page info,
 * Set as cover (dispatched via [onEvent]), Bookmark (always stubbed — forward seam for Phase 4
 * metadata), and Comic info — opens the combined comic sheet (D8, unified-modals stage 6) via
 * [onOpenComicInfo], anchored to this row (chained anchoring, task 15), disabled when [comicId] is
 * null (no library record for this comic).
 */
@Composable
fun PageActionsSheet(
    pageIndex: Int,
    pageCount: Int,
    comicId: Long?,
    onDismiss: () -> Unit,
    onEvent: (ReaderEvent) -> Unit,
    onOpenComicInfo: (ModalAnchor?) -> Unit,
    getPageFile: suspend (Int) -> File?,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val modalController = requireGlassModalController()
    val actions = pageActions(pageIndex, comicId)

    YattaActionSheet(
        title = stringResource(R.string.reader_page_actions_title, pageIndex + 1),
        onDismiss = onDismiss,
        modifier = modifier,
        anchor = anchor,
    ) {
        actions.forEach { item ->
            when (item.action) {
                is PageAction.Share ->
                    SheetAction(
                        icon = YattaIcons.Share,
                        label = stringResource(R.string.reader_page_actions_share),
                        enabled = item.enabled,
                        onClick = {
                            scope.launch {
                                val file = getPageFile(pageIndex)
                                if (file != null) {
                                    val uri =
                                        FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            file,
                                        )
                                    val intent =
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "image/*"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                    context.startActivity(
                                        Intent.createChooser(intent, null),
                                    )
                                }
                            }
                            onDismiss()
                        },
                    )
                is PageAction.Info ->
                    SheetAction(
                        icon = YattaIcons.Info,
                        label = stringResource(R.string.reader_page_actions_info),
                        enabled = item.enabled,
                        onClick = {},
                        trailingContent = {
                            Text(
                                text =
                                    stringResource(
                                        R.string.reader_page_actions_info_detail,
                                        pageIndex + 1,
                                        pageCount,
                                    ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                is PageAction.SetAsCover ->
                    SheetAction(
                        icon = YattaIcons.Image,
                        label = stringResource(R.string.reader_page_actions_set_cover),
                        enabled = item.enabled,
                        onClick = {
                            onEvent(ReaderEvent.SetCoverFromPage(pageIndex))
                            onDismiss()
                        },
                    )
                is PageAction.Bookmark ->
                    SheetAction(
                        icon = YattaIcons.Bookmark,
                        label = stringResource(R.string.reader_page_actions_bookmark),
                        enabled = item.enabled,
                        onClick = {},
                    )
                is PageAction.ComicInfo ->
                    SheetAction(
                        icon = YattaIcons.Info,
                        label = stringResource(R.string.reader_page_actions_comic_info),
                        enabled = item.enabled,
                        onClick = {
                            onOpenComicInfo(modalController.anchorFor(COMIC_INFO_ROW_ANCHOR_KEY))
                            onDismiss()
                        },
                        modifier = Modifier.modalAnchor(COMIC_INFO_ROW_ANCHOR_KEY),
                    )
            }
        }
    }
}
