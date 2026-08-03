package com.jpishimwe.yatta.ui.comic

import android.content.Context
import android.content.Intent
import android.net.Uri

private fun mimeTypeForComicFormat(format: String): String =
    if (format == "PDF") "application/pdf" else "application/octet-stream"

/** Shares the comic's own SAF document — already a `content://` URI the receiving app can read
 * directly, unlike the reader's page share, which extracts a plain [java.io.File] first and needs
 * `FileProvider` to make it accessible outside this app's sandbox (task 9, polish-18). */
internal fun shareComic(
    context: Context,
    fileUri: String,
    format: String,
) {
    val intent =
        Intent(Intent.ACTION_SEND).apply {
            type = mimeTypeForComicFormat(format)
            putExtra(Intent.EXTRA_STREAM, Uri.parse(fileUri))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    context.startActivity(Intent.createChooser(intent, null))
}

/** Hands the comic's document off to whatever app the system resolves for it — typically the Files
 * app the SAF tree was granted from, landing on this file. No `runCatching`-free guarantee across
 * every OEM file manager, so this is one of the behaviors this plan couldn't verify on a device. */
internal fun showComicInFiles(
    context: Context,
    fileUri: String,
    format: String,
) {
    val intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(fileUri), mimeTypeForComicFormat(format))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    runCatching { context.startActivity(intent) }
}
