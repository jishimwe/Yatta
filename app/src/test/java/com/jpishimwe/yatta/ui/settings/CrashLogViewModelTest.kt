package com.jpishimwe.yatta.ui.settings

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.jpishimwe.yatta.data.crash.AppExitReader
import com.jpishimwe.yatta.data.crash.CrashLogStore
import com.jpishimwe.yatta.model.CrashLogEntry
import com.jpishimwe.yatta.model.CrashLogKind
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * Real [CrashLogStore] over a temp dir (pure JVM by design). [AppExitReader] is mocked with a real
 * filtering `answers {}` block, not `relaxed = true` — the since-respecting ClearAll test below
 * exercises exactly what a lazy stub would silently no-op past while still passing.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CrashLogViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @TempDir
    lateinit var dir: File

    private lateinit var crashLogStore: CrashLogStore
    private val appExitReader = mockk<AppExitReader>()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        crashLogStore =
            CrashLogStore(crashDir = File(dir, "crash-logs"), deviceInfo = "fake device")
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(store: CrashLogStore = crashLogStore) =
        CrashLogViewModel(store, appExitReader, dispatcher)

    /** Genuinely applies [since] the way the real merge (`AppExitReader.recentEvents` →
     * `selectExitEntries`) would, so a ViewModel that forgot to thread
     * `CrashLogStore.clearWatermarkMillis()` through would show a stale event here exactly like it
     * would on-device. */
    private fun stubExitEvents(events: List<CrashLogEntry>) {
        coEvery { appExitReader.recentEvents(since = any()) } answers {
            val since = firstArg<Long>()
            events.filter { it.timestampMillis > since }
        }
    }

    private fun anrFixture(
        id: String,
        timestampMillis: Long,
    ) = CrashLogEntry(
        id = id,
        timestampMillis = timestampMillis,
        kind = CrashLogKind.Anr,
        title = "ANR",
        subtitle = "Input dispatching timed out",
        filePath = null,
        fullText = "\"main\" prio=5 tid=1 Blocked",
    )

    private suspend fun ReceiveTurbine<CrashLogUiState>.awaitLoaded(): CrashLogUiState.Loaded {
        var state = awaitItem()
        while (state is CrashLogUiState.Loading) state = awaitItem()
        return state as CrashLogUiState.Loaded
    }

    @Test
    fun `uiState reaches Loaded merging a file-backed crash with an ExitInfo entry`() =
        runTest(dispatcher) {
            crashLogStore.writeCrash(Thread.currentThread(), RuntimeException("boom"))
            stubExitEvents(listOf(anrFixture("exit-1-500", 500L)))

            viewModel().uiState.test {
                val loaded = awaitLoaded()
                assertEquals(2, loaded.entries.size)
                assertTrue(loaded.entries.any { it.kind == CrashLogKind.UncaughtException })
                assertTrue(loaded.entries.any { it.kind == CrashLogKind.Anr })
            }
        }

    @Test
    fun `merge sorts file-backed and ExitInfo entries together by timestamp desc`() =
        runTest(dispatcher) {
            var tick = 100L
            val fixedClockStore =
                CrashLogStore(
                    crashDir = File(dir, "crash-logs-2"),
                    deviceInfo = "d",
                    clock = { tick },
                )
            fixedClockStore.writeCrash(Thread.currentThread(), RuntimeException("old crash"))
            tick = 300L
            fixedClockStore.writeCrash(Thread.currentThread(), RuntimeException("new crash"))
            stubExitEvents(listOf(anrFixture("exit-1-200", 200L)))

            viewModel(fixedClockStore).uiState.test {
                val loaded = awaitLoaded()
                assertEquals(listOf(300L, 200L, 100L), loaded.entries.map { it.timestampMillis })
            }
        }

    @Test
    fun `ClearAll empties the merged list and threads the watermark through to AppExitReader`() =
        runTest(dispatcher) {
            crashLogStore.writeCrash(Thread.currentThread(), RuntimeException("boom"))
            // Far in the past relative to any real clock() value deleteAll() will stamp below, so a
            // reader that genuinely respects `since` must drop it once the watermark advances.
            stubExitEvents(listOf(anrFixture("exit-1-500", 500L)))
            val vm = viewModel()

            vm.uiState.test {
                val loaded = awaitLoaded()
                assertEquals(2, loaded.entries.size)

                vm.onEvent(CrashLogEvent.ClearAll)

                assertEquals(CrashLogUiState.Empty, awaitItem())
            }
            coVerify { appExitReader.recentEvents(since = crashLogStore.clearWatermarkMillis()) }
        }

    @Test
    fun `Delete removes only the targeted file-backed entry`() =
        runTest(dispatcher) {
            // Distinct clock values per write — writeCrash filenames on the clock value, so two
            // writes at the same instant would collide on one file instead of producing two.
            var tick = 1_000L
            val store =
                CrashLogStore(
                    crashDir = File(dir, "crash-logs-delete"),
                    deviceInfo = "d",
                    clock = { tick },
                )
            store.writeCrash(Thread.currentThread(), RuntimeException("keep"))
            tick = 2_000L
            val doomed = store.writeCrash(Thread.currentThread(), RuntimeException("doomed"))
            stubExitEvents(emptyList())
            val vm = viewModel(store)

            vm.uiState.test {
                awaitLoaded()

                vm.onEvent(CrashLogEvent.Delete(doomed.name))

                val afterDelete = awaitLoaded()
                assertEquals(1, afterDelete.entries.size)
                assertTrue(afterDelete.entries.none { it.id == doomed.name })
            }
        }

    @Test
    fun `Share emits the entry's file into shareFile`() =
        runTest(dispatcher) {
            val file =
                crashLogStore.writeCrash(
                    Thread.currentThread(),
                    RuntimeException("share me"),
                )
            stubExitEvents(emptyList())
            val vm = viewModel()

            vm.uiState.test {
                awaitLoaded()
                cancelAndIgnoreRemainingEvents()
            }
            vm.shareFile.test {
                vm.onEvent(CrashLogEvent.Share(file.name))
                assertEquals(file.absolutePath, awaitItem().absolutePath)
            }
        }

    @Test
    fun `Expand loads a file-backed entry's full trace lazily`() =
        runTest(dispatcher) {
            crashLogStore.writeCrash(Thread.currentThread(), RuntimeException("expand me"))
            stubExitEvents(emptyList())
            val vm = viewModel()

            vm.uiState.test {
                val loaded = awaitLoaded()
                val entry = loaded.entries.single()
                assertEquals(null, entry.fullText)

                vm.onEvent(CrashLogEvent.Expand(entry.id))

                val expanded = awaitLoaded()
                assertTrue(
                    expanded.entries
                        .single()
                        .fullText
                        ?.contains("RuntimeException") == true,
                    "expected the loaded trace to contain the exception class",
                )
            }
        }
}
