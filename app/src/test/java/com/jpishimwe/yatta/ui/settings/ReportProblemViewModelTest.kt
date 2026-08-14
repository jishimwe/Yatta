package com.jpishimwe.yatta.ui.settings

import app.cash.turbine.test
import com.jpishimwe.yatta.data.crash.CrashLogStore
import com.jpishimwe.yatta.data.crash.LogTailReader
import com.jpishimwe.yatta.model.ReportContext
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Real [CrashLogStore] over a temp dir (pure JVM by design, same as [CrashLogViewModelTest]).
 * [LogTailReader] is mocked — its own seam/timeout behavior is [LogTailReaderTest]'s job, not this
 * ViewModel's.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReportProblemViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @TempDir
    lateinit var dir: File

    private lateinit var crashLogStore: CrashLogStore
    private val logTailReader = mockk<LogTailReader>()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        crashLogStore =
            CrashLogStore(crashDir = File(dir, "crash-logs"), deviceInfo = "fake device")
        coEvery { logTailReader.tail() } returns null
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(context: ReportContext? = null) =
        ReportProblemViewModel(context, crashLogStore, logTailReader, dispatcher)

    @Test
    fun `Share writes a report and emits its file`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.onEvent(ReportProblemEvent.TitleChanged("Bug"))
            vm.onEvent(ReportProblemEvent.DescriptionChanged("Broken"))

            vm.shareFile.test {
                vm.onEvent(ReportProblemEvent.Share)
                val file = awaitItem()
                assertTrue(file.readText().contains("Title: Bug"), "must contain the title")
            }
        }

    @Test
    fun `OpenGithub emits a URLEncoder-encoded URL built from title and description`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.onEvent(ReportProblemEvent.TitleChanged("Pages don't turn"))
            vm.onEvent(ReportProblemEvent.DescriptionChanged("Broken near the edge"))

            vm.openGithub.test {
                vm.onEvent(ReportProblemEvent.OpenGithub)
                val url = awaitItem()
                assertTrue(url.startsWith("https://github.com/jishimwe/Yatta/issues/new?"))
                assertTrue(url.contains("labels=bug"))
                val encodedTitle = url.substringAfter("title=").substringBefore("&body=")
                assertEquals(
                    "Pages don't turn",
                    URLDecoder.decode(encodedTitle, StandardCharsets.UTF_8),
                )
            }
        }

    @Test
    fun `the GitHub URL never includes the log tail even when one is available`() =
        runTest(dispatcher) {
            coEvery { logTailReader.tail() } returns "a very telling log line"
            val vm = viewModel()
            vm.onEvent(ReportProblemEvent.TitleChanged("Bug"))
            vm.onEvent(ReportProblemEvent.DescriptionChanged("Broken"))

            vm.openGithub.test {
                vm.onEvent(ReportProblemEvent.OpenGithub)
                val url = awaitItem()
                assertFalse(url.contains("telling"), "the log tail must never reach the URL")
            }
        }

    @Test
    fun `OpenGithub falls back to Share when the built URL is over the length guard`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.onEvent(ReportProblemEvent.TitleChanged("Bug"))
            vm.onEvent(ReportProblemEvent.DescriptionChanged("x".repeat(9_000)))

            vm.shareFile.test {
                vm.onEvent(ReportProblemEvent.OpenGithub)
                val file = awaitItem()
                assertTrue(file.exists(), "the fallback must still persist a report")
            }
        }

    @Test
    fun `Share, a corrected title, then OpenGithub write the same file with the corrected title`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.onEvent(ReportProblemEvent.TitleChanged("First title"))
            vm.onEvent(ReportProblemEvent.DescriptionChanged("Broken"))

            var sharedFile: File? = null
            vm.shareFile.test {
                vm.onEvent(ReportProblemEvent.Share)
                sharedFile = awaitItem()
            }

            vm.onEvent(ReportProblemEvent.TitleChanged("Corrected title"))
            vm.openGithub.test {
                vm.onEvent(ReportProblemEvent.OpenGithub)
                awaitItem()
            }

            // One file, not two — the second exit overwrote the first tap's file rather than
            // writing a second one (task 18's memoize-by-path fix).
            assertEquals(1, crashLogStore.list().size)
            assertTrue(
                requireNotNull(sharedFile).readText().contains("Title: Corrected title"),
                "the shared file's own path must reflect the later, corrected title",
            )
        }
}
