package com.jpishimwe.yatta.data.crash

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.IOException

/**
 * [LogTailReader.processRunner] is `internal`, not `private` (see the class's own KDoc) — exactly
 * so this test can substitute a fake that never shells out for real, by MockK'ing [Process]
 * itself rather than launching one. Every [waitTimeoutMillis] passed here is short (task 22) so
 * the suite never actually waits out the real 2-second default.
 */
class LogTailReaderTest {
    private fun fakeProcess(
        output: String = "",
        waitForResult: Boolean = true,
    ): Process {
        val process = mockk<Process>()
        every { process.inputStream } returns ByteArrayInputStream(output.toByteArray())
        every { process.waitFor(any(), any()) } returns waitForResult
        every { process.destroyForcibly() } returns process
        return process
    }

    @Test
    fun `tail returns the captured lines on success`() =
        runTest {
            val process = fakeProcess(output = "line one\nline two")
            val reader = LogTailReader { process }

            val result = reader.tail(lines = 200, waitTimeoutMillis = 10)

            assertEquals("line one\nline two", result)
        }

    @Test
    fun `tail returns null when the process launch throws`() =
        runTest {
            val reader = LogTailReader { throw IOException("no logcat binary") }

            val result = reader.tail(lines = 200, waitTimeoutMillis = 10)

            assertNull(result)
        }

    @Test
    fun `tail returns null, not a hang, when the process never completes`() =
        runTest {
            val process = fakeProcess(output = "partial output", waitForResult = false)
            val reader = LogTailReader { process }

            val result = reader.tail(lines = 200, waitTimeoutMillis = 10)

            assertNull(result)
            verify { process.destroyForcibly() }
        }
}
