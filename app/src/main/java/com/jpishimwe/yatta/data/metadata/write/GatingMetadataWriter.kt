package com.jpishimwe.yatta.data.metadata.write

import android.net.Uri
import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.di.ArchiveMetadataWriter
import com.jpishimwe.yatta.model.ComicMetadata
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The single choke point every metadata edit passes through before touching an archive (#35) —
 * `MetadataWriteWorker`'s batch write-back and `ComicSheetViewModel.save()`'s manual edits both
 * depend on the plain [MetadataWriter] interface, so binding this as *that* type (see
 * `MetadataWriteModule`) gates both without either call site knowing the gate exists.
 */
@Singleton
class GatingMetadataWriter
    @Inject
    constructor(
        @ArchiveMetadataWriter private val delegate: MetadataWriter,
        private val appSettingsStore: AppSettingsStore,
    ) : MetadataWriter {
        override suspend fun writeMetadata(
            uri: Uri,
            format: String,
            metadata: ComicMetadata,
        ): MetadataWriteResult =
            if (appSettingsStore.settings.first().writeMetadataToFiles) {
                delegate.writeMetadata(uri, format, metadata)
            } else {
                MetadataWriteResult.SkippedByPreference
            }
    }
