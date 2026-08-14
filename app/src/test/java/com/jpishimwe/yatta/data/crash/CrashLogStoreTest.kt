package com.jpishimwe.yatta.data.crash

import com.jpishimwe.yatta.model.CrashLogKind
import com.jpishimwe.yatta.model.ReportContext
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * Real file I/O against a `@TempDir` — no `Context`/`PackageManager` mocking, the same shape as
 * `PageExtractionCacheTest` ([CrashLogStore]'s own KDoc explains why the class is split this way).
 */
class CrashLogStoreTest {
    @TempDir
    lateinit var dir: File

    private fun store(clock: () -> Long = System::currentTimeMillis) =
        CrashLogStore(
            crashDir = File(dir, "crash-logs"),
            deviceInfo = "fake device info",
            clock = clock,
        )

    private fun exception(): Throwable =
        try {
            error("boom: inner failure")
        } catch (inner: IllegalStateException) {
            RuntimeException("outer failure", inner)
        }

    @Test
    fun `writeCrash writes the exception class, message, causal chain, and device block`() =
        runTest {
            val store = store()

            val file = store.writeCrash(Thread.currentThread(), exception())
            val text = file.readText()

            assertTrue(text.contains("RuntimeException"), "must contain the exception class: $text")
            assertTrue(text.contains("outer failure"), "must contain the exception message: $text")
            assertTrue(text.contains("Caused by"), "must contain the causal chain: $text")
            assertTrue(
                text.contains("IllegalStateException"),
                "must contain the cause's class: $text",
            )
            assertTrue(text.contains("fake device info"), "must contain the device block: $text")
        }

    @Test
    fun `the ring buffer trims to RETENTION keeping the newest`() =
        runTest {
            var tick = 1_000L
            val store =
                store(clock = {
                    tick += 1_000
                    tick
                })

            repeat(CrashLogStore.RETENTION + 5) {
                store.writeCrash(Thread.currentThread(), RuntimeException("crash $it"))
            }

            val remaining = store.list()
            assertEquals(CrashLogStore.RETENTION, remaining.size)
            // The five oldest ("crash 0".."crash 4") must be gone; the newest must survive.
            assertTrue(remaining.none { it.subtitle == "crash 0" })
            assertTrue(remaining.any { it.subtitle == "crash ${CrashLogStore.RETENTION + 4}" })
        }

    @Test
    fun `deleteAll empties the file list and advances the clear watermark to the clock value`() =
        runTest {
            // Distinct clock values per write — writeCrash filenames on the clock value, so two
            // writes at the same instant would collide on one file instead of producing two.
            var now = 1_000L
            val store = store(clock = { now })
            store.writeCrash(Thread.currentThread(), RuntimeException("one"))
            now = 2_000L
            store.writeCrash(Thread.currentThread(), RuntimeException("two"))
            assertEquals(2, store.list().size)

            now = 9_999L
            store.deleteAll()

            assertTrue(store.list().isEmpty())
            assertEquals(9_999L, store.clearWatermarkMillis())
        }

    @Test
    fun `clearWatermarkMillis is zero before any clear`() {
        assertEquals(0L, store().clearWatermarkMillis())
    }

    @Test
    fun `list round-trips headers`() =
        runTest {
            val store = store()
            store.writeCrash(Thread.currentThread(), IllegalArgumentException("bad argument"))

            val entries = store.list()

            assertEquals(1, entries.size)
            val entry = entries.single()
            assertEquals(CrashLogKind.UncaughtException, entry.kind)
            assertEquals("IllegalArgumentException", entry.title)
            assertEquals("bad argument", entry.subtitle)
            assertNotEquals(null, entry.filePath)
            assertEquals(null, entry.fullText)
        }

    @Test
    fun `read returns the body without the header`() =
        runTest {
            val store = store()
            val file = store.writeCrash(Thread.currentThread(), RuntimeException("read me"))

            val body = store.read(file.name)

            assertFalse(body.startsWith("Kind:"), "read() must strip the header, got: $body")
            assertTrue(
                body.contains("RuntimeException"),
                "the body must still contain the trace: $body",
            )
        }

    // --- buildCrashHandler (task 12) ---

    @Test
    fun `buildCrashHandler always chains to previous, even when the write succeeds`() =
        runTest {
            val store = store()
            var chainedThread: Thread? = null
            var chainedThrowable: Throwable? = null
            val previous =
                Thread.UncaughtExceptionHandler { thread, throwable ->
                    chainedThread = thread
                    chainedThrowable = throwable
                }
            val handler = store.buildCrashHandler(previous)
            val throwable = RuntimeException("chained crash")

            handler.uncaughtException(Thread.currentThread(), throwable)

            assertEquals(Thread.currentThread(), chainedThread)
            assertEquals(throwable, chainedThrowable)
            assertEquals(1, store.list().size)
        }

    @Test
    fun `buildCrashHandler still delegates to previous when the write itself throws`() =
        runTest {
            // A non-directory crashDir makes File#writeText fail inside writeCrash — the guard's
            // one try/catch must swallow that without blocking delegation to previous (task 12).
            val notADirectory = File(dir, "not-a-directory").apply { writeText("occupied") }
            val store = CrashLogStore(crashDir = notADirectory, deviceInfo = "fake device info")
            var chained = false
            val previous = Thread.UncaughtExceptionHandler { _, _ -> chained = true }
            val handler = store.buildCrashHandler(previous)

            handler.uncaughtException(Thread.currentThread(), RuntimeException("unwritable"))

            assertTrue(chained, "previous must still be invoked when writeCrash throws")
        }

    @Test
    fun `buildCrashHandler is safe with a null previous handler`() {
        val store = store()
        val handler = store.buildCrashHandler(null)

        handler.uncaughtException(Thread.currentThread(), RuntimeException("no previous"))
        // No assertion beyond "did not throw" — a null previous is the one platform-signature
        // case this seam must not crash on.
    }

    // --- writeReport (tasks 16, 21, #41) ---

    private fun reportContext() =
        ReportContext(
            comicLabel = "Claymore",
            readingMode = "Single",
            pageIndex = 3,
            pageCount = 20,
            direction = "Ltr",
            windowWidthSizeClass = "EXPANDED",
            filterSpec = "None",
        )

    @Test
    fun `writeReport writes the header, title, description, context, and log tail`() =
        runTest {
            val store = store()

            val file =
                store.writeReport(
                    title = "Pages don't turn",
                    description = "Tapping does nothing near the edge.",
                    context = reportContext(),
                    logTail = "line one\nline two",
                )
            val text = file.readText()

            assertTrue(text.contains("Kind: UserReport"), "must record the UserReport kind: $text")
            assertTrue(text.contains("Title: Pages don't turn"), "must contain the title: $text")
            assertTrue(
                text.contains("Tapping does nothing near the edge."),
                "must contain the description: $text",
            )
            assertTrue(text.contains("## Context"), "must contain a Context section: $text")
            assertTrue(text.contains("Claymore"), "the context section must render: $text")
            assertTrue(
                text.contains("## Recent log lines"),
                "must contain the log-tail section: $text",
            )
            assertTrue(text.contains("line one"), "must contain the log tail itself: $text")
            assertTrue(text.contains("fake device info"), "must contain the device block: $text")
        }

    @Test
    fun `writeReport omits the Context and log-tail sections when both are null`() =
        runTest {
            val store = store()

            val file =
                store.writeReport(
                    title = "Something's wrong",
                    description = "No details.",
                    context = null,
                    logTail = null,
                )
            val text = file.readText()

            assertFalse(text.contains("## Context"), "no context section without one: $text")
            assertFalse(
                text.contains("## Recent log lines"),
                "no log-tail section without one: $text",
            )
        }

    @Test
    fun `a written report is merged into list with kind UserReport`() =
        runTest {
            val store = store()
            store.writeReport(title = "Bug", description = "Broken", context = null, logTail = null)

            val entries = store.list()

            assertEquals(1, entries.size)
            assertEquals(CrashLogKind.UserReport, entries.single().kind)
            assertEquals("Bug", entries.single().title)
        }

    @Test
    fun `writeReport overwrites an explicit file rather than creating a new one`() =
        runTest {
            val store = store()
            val first =
                store.writeReport(
                    title = "First",
                    description = "d",
                    context = null,
                    logTail = null,
                )

            val second =
                store.writeReport(
                    title = "Second",
                    description = "d2",
                    context = null,
                    logTail = null,
                    file = first,
                )

            assertEquals(first.absolutePath, second.absolutePath)
            assertEquals(1, store.list().size)
            assertEquals("Second", store.list().single().title)
        }

    @Test
    fun `the ring buffer trim spans crash and report files as one population`() =
        runTest {
            var tick = 1_000L
            val store =
                store(clock = {
                    tick += 1_000
                    tick
                })

            repeat(CrashLogStore.RETENTION + 1) { i ->
                if (i % 2 == 0) {
                    store.writeCrash(Thread.currentThread(), RuntimeException("crash $i"))
                } else {
                    store.writeReport(
                        title = "report $i",
                        description = "d",
                        context = null,
                        logTail = null,
                    )
                }
            }

            val remaining = store.list()
            assertEquals(CrashLogStore.RETENTION, remaining.size)
            // The oldest write (i = 0, a crash) must be gone regardless of which prefix it used.
            assertTrue(remaining.none { it.subtitle == "crash 0" })
        }

    @Test
    fun `the ring buffer trims even when every write is a report and writeCrash is never called`() =
        runTest {
            var tick = 1_000L
            val store =
                store(clock = {
                    tick += 1_000
                    tick
                })

            repeat(CrashLogStore.RETENTION + 1) { i ->
                store.writeReport(
                    title = "report $i",
                    description = "d",
                    context = null,
                    logTail = null,
                )
            }

            val remaining = store.list()
            assertEquals(CrashLogStore.RETENTION, remaining.size)
            assertTrue(remaining.none { it.title == "report 0" })
            assertTrue(remaining.any { it.title == "report ${CrashLogStore.RETENTION}" })
        }
}
