package com.jpishimwe.yatta.baselineprofile

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test

private const val PACKAGE_NAME = "com.jpishimwe.yatta"
private const val ITERATIONS = 5
private const val DEBOUNCE_WAIT_MS = 600L

private const val MODE_SINGLE_DESC = "Reading mode, Single page"
private const val MODE_WEBTOON_DESC = "Reading mode, Webtoon (vertical)"
private const val DISPLAY_OPTIONS_DESC = "Display options"
private const val FILTERS_DESC = "Filters"
private const val RESET_FILTERS_TEXT = "Reset filters"
private const val DENOISE_DESC = "Denoise"
private const val SHARPEN_TEXT = "Sharpen"
private const val CLOSE_DESC = "Close"

/**
 * Macrobenchmark measuring the `RenderEffect` (denoise + sharpen) fling performance risk
 * tracked in GitHub issue #80 on a physical tablet.
 */
class PageFilterFlingBenchmark {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    private var isRtl: Boolean = false

    @Test
    fun flingSinglePageBaseline() {
        runFlingBenchmark(
            modeContentDesc = MODE_SINGLE_DESC,
            enableSpatial = false,
            isWebtoon = false,
        )
    }

    @Test
    fun flingSinglePageDenoiseAndSharpen() {
        try {
            runFlingBenchmark(
                modeContentDesc = MODE_SINGLE_DESC,
                enableSpatial = true,
                isWebtoon = false,
            )
        } finally {
            restoreDefaults()
        }
    }

    @Test
    fun flingWebtoonBaseline() {
        runFlingBenchmark(
            modeContentDesc = MODE_WEBTOON_DESC,
            enableSpatial = false,
            isWebtoon = true,
        )
    }

    @Test
    fun flingWebtoonDenoiseAndSharpen() {
        try {
            runFlingBenchmark(
                modeContentDesc = MODE_WEBTOON_DESC,
                enableSpatial = true,
                isWebtoon = true,
            )
        } finally {
            restoreDefaults()
        }
    }

    private fun runFlingBenchmark(
        modeContentDesc: String,
        enableSpatial: Boolean,
        isWebtoon: Boolean,
    ) {
        benchmarkRule.measureRepeated(
            packageName = PACKAGE_NAME,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.Full(),
            startupMode = StartupMode.WARM,
            iterations = ITERATIONS,
            setupBlock = {
                openComicIntoReader()
                configureModeAndFilters(
                    modeContentDesc = modeContentDesc,
                    enableSpatial = enableSpatial,
                )
                if (!isWebtoon) {
                    isRtl = device.hasObject(By.text("RTL"))
                }
                hideChrome()
                warmDecodeCache(isWebtoon = isWebtoon)
            },
            measureBlock = {
                performFlings(isWebtoon = isWebtoon)
            },
        )
    }

    private fun MacrobenchmarkScope.openComicIntoReader() {
        pressHome()
        startActivityAndWait()

        device.wait(Until.hasObject(By.res("cover_card")), 8_000)

        val heroCta =
            device.findObject(By.textStartsWith("Resume"))
                ?: device.findObject(By.text("Open"))
        if (heroCta != null) {
            heroCta.click()
        } else {
            val cover = device.findObject(By.res("cover_card"))
            cover?.click()
        }
        device.waitForIdle()

        var page = device.wait(Until.findObject(By.res("reader_page")), 4_000)
        if (page == null) {
            val startReading =
                device.findObject(By.text("Start Reading"))
                    ?: device.findObject(By.res("cover_card"))
            startReading?.click()
            device.waitForIdle()
            page = device.wait(Until.findObject(By.res("reader_page")), 8_000)
        }
        if (page == null) {
            throw AssertionError(
                "Could not locate reader_page in $PACKAGE_NAME after attempting to open a comic.",
            )
        }
    }

    private fun MacrobenchmarkScope.configureModeAndFilters(
        modeContentDesc: String,
        enableSpatial: Boolean,
    ) {
        ensureChromeVisible()
        if (modeContentDesc == MODE_SINGLE_DESC) {
            isRtl = device.hasObject(By.text("RTL"))
        }

        val displayButton =
            device.wait(Until.findObject(By.desc(DISPLAY_OPTIONS_DESC)), 3_000)
                ?: throw AssertionError("Could not find '$DISPLAY_OPTIONS_DESC' button.")
        displayButton.click()

        device.wait(Until.findObject(By.desc(FILTERS_DESC)), 3_000)
            ?: throw AssertionError("Could not find '$FILTERS_DESC' button in Display panel.")

        val modeButton =
            device.findObject(By.desc(modeContentDesc))
                ?: throw AssertionError("Could not find mode segment '$modeContentDesc'.")
        modeButton.click()
        device.waitForIdle()

        val filtersButtonAfterMode =
            device.wait(Until.findObject(By.desc(FILTERS_DESC)), 3_000)
                ?: throw AssertionError(
                    "Could not find '$FILTERS_DESC' button after selecting mode.",
                )
        filtersButtonAfterMode.click()

        val resetButton =
            device.wait(Until.findObject(By.text(RESET_FILTERS_TEXT)), 3_000)
                ?: throw AssertionError(
                    "Could not find '$RESET_FILTERS_TEXT' button in Filters panel.",
                )
        resetButton.click()
        device.waitForIdle()

        if (enableSpatial) {
            val denoiseSlider =
                device.wait(Until.findObject(By.desc(DENOISE_DESC)), 3_000)
                    ?: throw AssertionError("Could not find '$DENOISE_DESC' slider.")
            val bounds = denoiseSlider.visibleBounds
            val targetX = bounds.left + (bounds.width() * 0.75f).toInt()
            device.click(targetX, bounds.centerY())
            device.waitForIdle()

            val sharpenChip =
                device.findObject(By.text(SHARPEN_TEXT))
                    ?: throw AssertionError("Could not find '$SHARPEN_TEXT' toggle chip.")
            sharpenChip.click()
            device.waitForIdle()
        }

        val closeButton =
            device.wait(Until.findObject(By.desc(CLOSE_DESC)), 3_000)
                ?: throw AssertionError("Could not find '$CLOSE_DESC' button in Filters panel.")
        closeButton.click()
        device.waitForIdle()
        Thread.sleep(DEBOUNCE_WAIT_MS)
    }

    private fun MacrobenchmarkScope.ensureChromeVisible() {
        if (device.findObject(By.desc(DISPLAY_OPTIONS_DESC)) == null) {
            device.click(device.displayWidth / 2, device.displayHeight / 2)
            device.wait(Until.hasObject(By.desc(DISPLAY_OPTIONS_DESC)), 3_000)
        }
    }

    private fun MacrobenchmarkScope.hideChrome() {
        if (device.hasObject(By.desc(DISPLAY_OPTIONS_DESC))) {
            device.click(device.displayWidth / 2, device.displayHeight / 2)
            device.wait(Until.gone(By.desc(DISPLAY_OPTIONS_DESC)), 3_000)
        }
    }

    private fun MacrobenchmarkScope.warmDecodeCache(isWebtoon: Boolean) {
        if (isWebtoon) {
            val x = device.displayWidth / 2
            val startY = (device.displayHeight * 0.80f).toInt()
            val endY = (device.displayHeight * 0.20f).toInt()
            repeat(2) {
                device.swipe(x, startY, x, endY, 10)
                device.waitForIdle()
            }
            repeat(2) {
                device.swipe(x, endY, x, startY, 10)
                device.waitForIdle()
            }
        } else {
            val y = device.displayHeight / 2
            val forwardStartX =
                if (isRtl) {
                    (device.displayWidth * 0.15f).toInt()
                } else {
                    (device.displayWidth * 0.85f)
                        .toInt()
                }
            val forwardEndX =
                if (isRtl) {
                    (device.displayWidth * 0.85f).toInt()
                } else {
                    (device.displayWidth * 0.15f)
                        .toInt()
                }
            repeat(2) {
                device.swipe(forwardStartX, y, forwardEndX, y, 10)
                device.waitForIdle()
            }
            repeat(2) {
                device.swipe(forwardEndX, y, forwardStartX, y, 10)
                device.waitForIdle()
            }
        }
        Thread.sleep(DEBOUNCE_WAIT_MS)
    }

    private fun MacrobenchmarkScope.performFlings(isWebtoon: Boolean) {
        if (isWebtoon) {
            val x = device.displayWidth / 2
            val downStartY = (device.displayHeight * 0.80f).toInt()
            val downEndY = (device.displayHeight * 0.20f).toInt()
            repeat(4) {
                device.swipe(x, downStartY, x, downEndY, 6)
                Thread.sleep(500L)
            }
            repeat(4) {
                device.swipe(x, downEndY, x, downStartY, 6)
                Thread.sleep(500L)
            }
        } else {
            val y = device.displayHeight / 2
            val forwardStartX =
                if (isRtl) {
                    (device.displayWidth * 0.15f).toInt()
                } else {
                    (device.displayWidth * 0.85f)
                        .toInt()
                }
            val forwardEndX =
                if (isRtl) {
                    (device.displayWidth * 0.85f).toInt()
                } else {
                    (device.displayWidth * 0.15f)
                        .toInt()
                }
            repeat(4) {
                device.swipe(forwardStartX, y, forwardEndX, y, 6)
                Thread.sleep(450L)
            }
            repeat(4) {
                device.swipe(forwardEndX, y, forwardStartX, y, 6)
                Thread.sleep(450L)
            }
        }
    }

    private fun restoreDefaults() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        if (!device.hasObject(By.res("reader_page"))) return

        if (device.findObject(By.desc(DISPLAY_OPTIONS_DESC)) == null) {
            device.click(device.displayWidth / 2, device.displayHeight / 2)
            if (!device.wait(Until.hasObject(By.desc(DISPLAY_OPTIONS_DESC)), 3_000)) return
        }
        val displayButton = device.findObject(By.desc(DISPLAY_OPTIONS_DESC)) ?: return
        displayButton.click()

        val filtersButton = device.wait(Until.findObject(By.desc(FILTERS_DESC)), 3_000) ?: return
        device.findObject(By.desc(MODE_SINGLE_DESC))?.click()
        device.waitForIdle()

        filtersButton.click()
        device.wait(Until.findObject(By.text(RESET_FILTERS_TEXT)), 3_000)?.click()
        device.waitForIdle()

        device.wait(Until.findObject(By.desc(CLOSE_DESC)), 3_000)?.click()
        device.waitForIdle()
        Thread.sleep(DEBOUNCE_WAIT_MS)
    }
}
