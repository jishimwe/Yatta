package com.jpishimwe.yatta.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.jpishimwe.yatta.model.AppSettings
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class AppSettingsStoreTest {
    @TempDir
    lateinit var dir: File

    private fun store(fileName: String = "test.preferences_pb") =
        AppSettingsStore(
            PreferenceDataStoreFactory.create(produceFile = { File(dir, fileName) }),
        )

    @Test
    fun `defaults on first read`() =
        runTest {
            assertEquals(AppSettings(), store().settings.first())
        }

    // One test per field rather than both setters in one test: AndroidX DataStore's file-based
    // storage renames a temp file onto the target on every write, and issuing that rename twice in
    // immediate succession against the same file is flaky on Windows (a spurious "multiple
    // instances of DataStore for this file" IOException) even though it's a single instance being
    // written to sequentially. One write per test keeps this a real round-trip without racing that.
    @Test
    fun `writing the default reading direction persists and reads back`() =
        runTest {
            val store = store()
            store.setDefaultReadingDirection(ReadingDirection.Rtl)
            assertEquals(ReadingDirection.Rtl, store.settings.first().defaultReadingDirection)
        }

    @Test
    fun `writing the default reading mode persists and reads back`() =
        runTest {
            val store = store()
            store.setDefaultReadingMode(ReadingMode.WebtoonVertical)
            assertEquals(ReadingMode.WebtoonVertical, store.settings.first().defaultReadingMode)
        }

    @Test
    fun `writing reduce motion persists and reads back`() =
        runTest {
            val store = store()
            store.setReduceMotion(true)
            assertEquals(true, store.settings.first().reduceMotion)
        }

    @Test
    fun `write metadata to files defaults to true`() =
        runTest {
            assertEquals(true, store().settings.first().writeMetadataToFiles)
        }

    @Test
    fun `withdrawing write-metadata consent persists and reads back`() =
        runTest {
            val store = store()
            store.setWriteMetadataToFiles(false)
            assertEquals(false, store.settings.first().writeMetadataToFiles)
        }

    @Test
    fun `a corrupt preferences file falls back to defaults`() =
        runTest {
            val file = File(dir, "corrupt.preferences_pb")
            file.writeBytes(byteArrayOf(1, 2, 3, 4, 5))

            val corrupt =
                AppSettingsStore(PreferenceDataStoreFactory.create(produceFile = { file }))

            assertEquals(AppSettings(), corrupt.settings.first())
        }
}
