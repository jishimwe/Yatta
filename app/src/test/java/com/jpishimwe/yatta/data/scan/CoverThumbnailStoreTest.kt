package com.jpishimwe.yatta.data.scan

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class CoverThumbnailStoreTest {
    @TempDir
    lateinit var dir: File

    private fun store() = CoverThumbnailStore(thumbsDir = File(dir, "thumbs2"))

    @Test
    fun `thumbFileFor is deterministic and does not create the file`() {
        val s = store()

        val file = s.thumbFileFor("hash-1")

        assertEquals("hash-1.jpg", file.name)
        assertFalse(file.exists())
    }

    @Test
    fun `sizeBytes reflects committed thumbnail files`() =
        runTest {
            val s = store()
            assertEquals(0L, s.sizeBytes())

            s.thumbFileFor("hash-1").writeBytes(ByteArray(100))
            s.thumbFileFor("hash-2").writeBytes(ByteArray(50))

            assertEquals(150L, s.sizeBytes())
        }

    @Test
    fun `clear removes every thumbnail file`() =
        runTest {
            val s = store()
            s.thumbFileFor("hash-1").writeBytes(ByteArray(100))
            s.thumbFileFor("hash-2").writeBytes(ByteArray(50))

            s.clear()

            assertEquals(0L, s.sizeBytes())
            assertFalse(File(dir, "thumbs2").listFiles()?.isNotEmpty() == true)
        }

    @Test
    fun `clear leaves an in-flight tmp file untouched`() =
        runTest {
            val s = store()
            s.thumbFileFor("hash-1").writeBytes(ByteArray(100))
            val tmp = File(dir, "thumbs2/hash-2.jpg.${System.nanoTime()}.tmp")
            tmp.parentFile?.mkdirs()
            tmp.writeBytes(ByteArray(5))

            s.clear()

            assertTrue(tmp.exists(), "an in-flight temp file must survive a clear()")
            assertEquals(0L, s.sizeBytes())
        }
}
