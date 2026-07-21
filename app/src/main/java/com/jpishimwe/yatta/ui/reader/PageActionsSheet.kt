package com.jpishimwe.yatta.ui.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.reader.decode.THUMB_TARGET_PX
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.modalDismiss
import com.jpishimwe.yatta.ui.designsystem.requireGlassModalController
import kotlinx.coroutines.launch
import java.io.File

private const val COMIC_INFO_ROW_ANCHOR_KEY = "page-actions-comic-info-row"

/**
 * Page-actions bottom sheet opened by long-pressing a page (anchored to the touch point) or the
 * chrome overflow menu (anchored to its button) — see [ModalAnchor]/`Modifier.modalAnchor`
 * (anchored-modals plan, Stage 4 task 14).
 *
 * Identity header (task 11): [thumbnailFile] supplies the same small bitmap the page grid already
 * generates via `PageThumbnailStore`, so this costs no extra decode; [seriesVolumeLabel] is already
 * resolved in `ReaderViewModel.resolveNeighbours`, and [writer]/[year] come from
 * `ComicSource.metadata()` (`ReaderViewModel.loadMetadataSummary`). Actions: Share, Save to gallery,
 * Copy image (all driving the same full-resolution [getPageFile] extraction), Set as cover, and
 * Comic info — opens the combined comic sheet (D8, unified-modals stage 6) via [onOpenComicInfo],
 * anchored to this row (chained anchoring, task 15), omitted entirely when [comicId] is null
 * (task 14).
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
    getPageFile: suspend (Int) -> File?,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val modalController = requireGlassModalController()
    val actions = pageActions(comicId)

    YattaActionSheet(
        title =
            seriesVolumeLabel
                ?: stringResource(R.string.reader_page_actions_title, pageIndex + 1),
        onDismiss = onDismiss,
        modifier = modifier,
        anchor = anchor,
        leading = {
            PageActionsThumbnail(
                pageIndex = pageIndex,
                comicKey = comicKey,
                thumbnailFile = thumbnailFile,
            )
        },
        supporting = {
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
    ) {
        // Closes through the sheet's exit animation — see LocalModalDismissRequest.
        val dismiss = modalDismiss(onDismiss)

        actions.forEach { item ->
            when (item.action) {
                PageAction.Share ->
                    SheetAction(
                        icon = YattaIcons.Share,
                        label = stringResource(R.string.reader_page_actions_share),
                        enabled = item.enabled,
                        onClick = {
                            scope.launch {
                                getPageFile(pageIndex)?.let { file -> sharePageFile(context, file) }
                            }
                            dismiss()
                        },
                    )
                PageAction.SaveToGallery ->
                    SheetAction(
                        icon = YattaIcons.Download,
                        label = stringResource(R.string.reader_page_actions_save_gallery),
                        enabled = item.enabled,
                        onClick = {
                            scope.launch {
                                getPageFile(pageIndex)?.let { file ->
                                    savePageToGallery(context, file)
                                }
                            }
                            dismiss()
                        },
                    )
                PageAction.CopyImage ->
                    SheetAction(
                        icon = YattaIcons.Copy,
                        label = stringResource(R.string.reader_page_actions_copy_image),
                        enabled = item.enabled,
                        onClick = {
                            scope.launch {
                                getPageFile(pageIndex)?.let { file -> copyPageImage(context, file) }
                            }
                            dismiss()
                        },
                    )
                PageAction.SetAsCover ->
                    SheetAction(
                        icon = YattaIcons.Image,
                        label = stringResource(R.string.reader_page_actions_set_cover),
                        enabled = item.enabled,
                        onClick = {
                            onEvent(ReaderEvent.SetCoverFromPage(pageIndex))
                            dismiss()
                        },
                    )
                PageAction.ComicInfo ->
                    SheetAction(
                        icon = YattaIcons.BookOpen,
                        label = stringResource(R.string.reader_page_actions_comic_info),
                        enabled = item.enabled,
                        onClick = {
                            onOpenComicInfo(modalController.anchorFor(COMIC_INFO_ROW_ANCHOR_KEY))
                            dismiss()
                        },
                        modifier = Modifier.modalAnchor(COMIC_INFO_ROW_ANCHOR_KEY),
                    )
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
    val file by produceState<File?>(initialValue = null, comicKey, pageIndex) {
        value = thumbnailFile(pageIndex)
    }
    Box(
        modifier =
            Modifier
                .width(40.dp)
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

private fun sharePageFile(
    context: Context,
    file: File,
) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent =
        Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    context.startActivity(Intent.createChooser(intent, null))
}

/**
 * Writes the already-extracted page straight into the system gallery via `MediaStore` — no storage
 * permission needed on API 29+ (min SDK 34) to insert the app's own media (task 15, polish-18).
 */
private fun savePageToGallery(
    context: Context,
    file: File,
) {
    val resolver = context.contentResolver
    val values =
        ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Yatta")
        }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
    resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
}

/** Same `FileProvider` URI as [sharePageFile]; the OS grants the pasting app read access to a
 * clipboard `content://` URI automatically. */
private fun copyPageImage(
    context: Context,
    file: File,
) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val clipboardManager =
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboardManager.setPrimaryClip(ClipData.newUri(context.contentResolver, "Page image", uri))
}
