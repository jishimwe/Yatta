package com.jpishimwe.yatta.data.metadata.write

import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.model.ComicMetadata
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/** #35: [GatingMetadataWriter] is the single choke point every metadata edit passes through — this
 * proves the gate itself, independent of which call site (`MetadataWriteWorker` or
 * `ComicSheetViewModel.save()`) is asking. */
class GatingMetadataWriterTest {
    @TempDir
    lateinit var dir: File

    private fun settingsStore(fileName: String = "settings.preferences_pb") =
        AppSettingsStore(
            PreferenceDataStoreFactory.create(produceFile = { File(dir, fileName) }),
        )

    private val uri = mockk<Uri>()
    private val metadata = ComicMetadata(pageCount = 20)

    @Test
    fun `delegates and returns the delegate's result when consent is on`() =
        runTest {
            val delegate = mockk<MetadataWriter>()
            coEvery {
                delegate.writeMetadata(uri, "CBZ", metadata)
            } returns MetadataWriteResult.Success
            val gate = GatingMetadataWriter(delegate, settingsStore())

            val result = gate.writeMetadata(uri, "CBZ", metadata)

            assertEquals(MetadataWriteResult.Success, result)
            coVerify(exactly = 1) { delegate.writeMetadata(uri, "CBZ", metadata) }
        }

    @Test
    fun `never touches the delegate and returns SkippedByPreference when consent is withdrawn`() =
        runTest {
            val delegate = mockk<MetadataWriter>()
            val store = settingsStore()
            store.setWriteMetadataToFiles(false)
            val gate = GatingMetadataWriter(delegate, store)

            val result = gate.writeMetadata(uri, "CBZ", metadata)

            assertEquals(MetadataWriteResult.SkippedByPreference, result)
            coVerify(exactly = 0) { delegate.writeMetadata(any(), any(), any()) }
        }
}
