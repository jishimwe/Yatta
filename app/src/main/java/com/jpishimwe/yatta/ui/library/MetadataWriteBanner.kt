package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.MetadataWriteState
import com.jpishimwe.yatta.ui.designsystem.Spacing

/** Mirrors `LibraryScreenContent`'s `ScanBanner` shape for a metadata write-back run. */
@Composable
fun MetadataWriteBanner(writeState: MetadataWriteState) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
    ) {
        if (writeState.error != null) {
            Text(
                text = stringResource(R.string.metadata_write_failed, writeState.error),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        } else if (writeState.running) {
            val progress =
                if (writeState.total > 0) writeState.done.toFloat() / writeState.total else -1f
            if (progress < 0) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
            Text(
                text =
                    if (writeState.total > 0) {
                        stringResource(
                            R.string.metadata_write_progress,
                            writeState.done,
                            writeState.total,
                        )
                    } else {
                        stringResource(R.string.metadata_write_progress_generic)
                    },
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
        if (!writeState.running && writeState.failed > 0) {
            Text(
                text =
                    pluralStringResource(
                        R.plurals.metadata_write_failed_partial,
                        writeState.total,
                        writeState.failed,
                        writeState.total,
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
    }
}
