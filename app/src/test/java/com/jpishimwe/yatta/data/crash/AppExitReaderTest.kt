package com.jpishimwe.yatta.data.crash

import android.app.ApplicationExitInfo
import com.jpishimwe.yatta.model.CrashLogKind
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.IOException

/** Exercises the two pure top-level functions directly — MockK'd [ApplicationExitInfo], no
 * `ActivityManager`/`Context` involved (see [AppExitReader]'s own KDoc). */
class AppExitReaderTest {
    private fun exitInfo(
        reason: Int,
        timestamp: Long = 1_000L,
        pid: Int = 555,
        description: String? = "some description",
        traceInputStream: (() -> java.io.InputStream?)? = { null },
    ): ApplicationExitInfo {
        val info = mockk<ApplicationExitInfo>()
        every { info.reason } returns reason
        every { info.timestamp } returns timestamp
        every { info.pid } returns pid
        every { info.description } returns description
        if (traceInputStream != null) {
            every { info.traceInputStream } answers { traceInputStream() }
        } else {
            every { info.traceInputStream } throws IOException("no trace available")
        }
        return info
    }

    // --- toCrashLogEntry ---

    @Test
    fun `an ANR maps to kind Anr and reads its plain-text trace`() {
        val trace = "\"main\" prio=5 tid=1 Blocked"
        val info =
            exitInfo(
                reason = ApplicationExitInfo.REASON_ANR,
                traceInputStream = { ByteArrayInputStream(trace.toByteArray()) },
            )

        val entry = info.toCrashLogEntry()

        assertEquals(CrashLogKind.Anr, entry.kind)
        assertEquals("ANR", entry.title)
        assertEquals(trace, entry.fullText)
    }

    @Test
    fun `an ANR with no trace stream falls back to the description`() {
        val info =
            exitInfo(
                reason = ApplicationExitInfo.REASON_ANR,
                description = "input dispatching timed out",
                traceInputStream = { null },
            )

        val entry = info.toCrashLogEntry()

        assertEquals("input dispatching timed out", entry.fullText)
    }

    @Test
    fun `an ANR whose trace stream throws falls back to the description rather than crashing`() {
        val info =
            exitInfo(
                reason = ApplicationExitInfo.REASON_ANR,
                description = "input dispatching timed out",
                traceInputStream = null,
            )

        val entry = info.toCrashLogEntry()

        assertEquals("input dispatching timed out", entry.fullText)
    }

    @Test
    fun `a native crash maps to NativeCrash and never decodes the protobuf tombstone as text`() {
        val info =
            exitInfo(
                reason = ApplicationExitInfo.REASON_CRASH_NATIVE,
                description = "native crash description",
                // A non-null stream here would produce garbage if read as text — asserting the
                // description is used proves the native branch never even attempts the read.
                traceInputStream = { ByteArrayInputStream(byteArrayOf(0, 1, 2, 3)) },
            )

        val entry = info.toCrashLogEntry()

        assertEquals(CrashLogKind.NativeCrash, entry.kind)
        assertEquals("Native crash", entry.title)
        assertEquals("native crash description", entry.fullText)
    }

    @Test
    fun `low memory and excessive resource usage map to their own kinds using the description`() {
        val lowMemory =
            exitInfo(
                reason = ApplicationExitInfo.REASON_LOW_MEMORY,
                description = "low mem",
            ).toCrashLogEntry()
        val excessive =
            exitInfo(
                reason = ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE,
                description = "too much cpu",
            ).toCrashLogEntry()

        assertEquals(CrashLogKind.LowMemory, lowMemory.kind)
        assertEquals("low mem", lowMemory.fullText)
        assertEquals(CrashLogKind.ExcessiveResource, excessive.kind)
        assertEquals("too much cpu", excessive.fullText)
    }

    @Test
    fun `timestamp and pid round-trip into the entry`() {
        val info = exitInfo(reason = ApplicationExitInfo.REASON_ANR, timestamp = 42_000L, pid = 777)

        val entry = info.toCrashLogEntry()

        assertEquals(42_000L, entry.timestampMillis)
        assertTrue(entry.id.contains("777"), "id should carry the pid, got ${entry.id}")
        assertNull(entry.filePath, "an ExitInfo-sourced entry has no file")
    }

    // --- selectExitEntries ---

    @Test
    fun `selectExitEntries drops REASON_CRASH (the JVM handler already covers it)`() {
        val jvmCrash = exitInfo(reason = ApplicationExitInfo.REASON_CRASH)
        val anr = exitInfo(reason = ApplicationExitInfo.REASON_ANR)

        val result = selectExitEntries(listOf(jvmCrash, anr), since = 0L)

        assertEquals(1, result.size)
        assertEquals(CrashLogKind.Anr, result.single().kind)
    }

    @Test
    fun `selectExitEntries drops entries at or before the since watermark`() {
        val before = exitInfo(reason = ApplicationExitInfo.REASON_ANR, timestamp = 100L)
        val exactly = exitInfo(reason = ApplicationExitInfo.REASON_ANR, timestamp = 200L)
        val after = exitInfo(reason = ApplicationExitInfo.REASON_ANR, timestamp = 300L)

        val result = selectExitEntries(listOf(before, exactly, after), since = 200L)

        assertEquals(1, result.size)
        assertEquals(300L, result.single().timestampMillis)
    }

    @Test
    fun `selectExitEntries keeps every relevant reason`() {
        val infos =
            listOf(
                exitInfo(reason = ApplicationExitInfo.REASON_ANR, timestamp = 1L),
                exitInfo(reason = ApplicationExitInfo.REASON_CRASH_NATIVE, timestamp = 2L),
                exitInfo(reason = ApplicationExitInfo.REASON_LOW_MEMORY, timestamp = 3L),
                exitInfo(
                    reason = ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE,
                    timestamp = 4L,
                ),
            )

        val result = selectExitEntries(infos, since = 0L)

        assertEquals(4, result.size)
    }
}
