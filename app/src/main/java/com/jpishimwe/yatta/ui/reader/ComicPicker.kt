package com.jpishimwe.yatta.ui.reader

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.reader.ComicInput

/**
 * Temporary Phase-1 open entry point, until the Phase-2 library exists. SAF launchers are
 * `Context`-bound, so they live here in a composable — **never** in the ViewModel. Each pick takes a
 * **persistable** URI permission immediately (resume-on-reopen in 1c depends on it), then hands the
 * resolved [ComicInput] up via [onPicked]; the navigation layer routes it into the reader.
 */
@Composable
fun ComicPicker(
    onPicked: (ComicInput) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    val openFile =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
                onPicked(ComicInput.Archive(uri))
            }
        }

    val openFolder =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
                onPicked(ComicInput.Folder(uri))
            }
        }

    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.home_open_prompt),
            style = MaterialTheme.typography.titleMedium,
        )
        Button(onClick = { openFile.launch(ARCHIVE_MIME_TYPES) }) {
            Text(stringResource(R.string.home_open_file))
        }
        FilledTonalButton(onClick = { openFolder.launch(null) }) {
            Text(stringResource(R.string.home_open_folder))
        }
    }
}

/** CBZ / ZIP / PDF documents the temporary picker accepts. Anything else is tried as a ZIP. */
private val ARCHIVE_MIME_TYPES =
    arrayOf(
        "application/zip",
        "application/x-cbz",
        "application/vnd.comicbook+zip",
        "application/pdf",
        "application/octet-stream",
    )
