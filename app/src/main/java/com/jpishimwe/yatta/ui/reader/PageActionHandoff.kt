package com.jpishimwe.yatta.ui.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/**
 * Hands the already-extracted page file off to the OS — share sheet, system gallery, or clipboard.
 * Split out of `PageActionsSheet.kt` (no Compose here, just platform intents/`MediaStore`/clipboard)
 * to keep that file under the project's per-file line budget; `internal` rather than `private` so
 * the sheet composable can still call these.
 */
internal fun sharePageFile(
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
internal fun savePageToGallery(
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
internal fun copyPageImage(
    context: Context,
    file: File,
) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val clipboardManager =
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboardManager.setPrimaryClip(ClipData.newUri(context.contentResolver, "Page image", uri))
}
