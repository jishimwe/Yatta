package com.jpishimwe.yatta.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test

/**
 * Drives cold start -> library grid scroll -> open a comic -> page forward/back -> pinch-zoom ->
 * back to library on the physical tablet's real library, so the recorded profile reflects actual
 * usage. UiAutomator finds elements via the `cover_card` / `reader_page` testTags exposed as bare
 * resource-ids (no `<package>:id/` prefix) by YattaApp's `testTagsAsResourceId = true` (see
 * app/src/main/.../ui/YattaApp.kt).
 */
class BaselineProfileGenerator {
    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Test
    fun generate() =
        baselineProfileRule.collect(packageName = "com.jpishimwe.yatta") {
            pressHome()
            startActivityAndWait()

            device.wait(Until.hasObject(By.res("cover_card")), 5_000)
            device.swipe(
                device.displayWidth / 2,
                (device.displayHeight * 0.8).toInt(),
                device.displayWidth / 2,
                (device.displayHeight * 0.2).toInt(),
                10,
            )
            device.waitForIdle()

            val cover = device.wait(Until.findObject(By.res("cover_card")), 5_000)
            cover?.click()
            device.waitForIdle()

            // Tapping a series card opens SeriesDetail rather than the reader directly; tap
            // "Start Reading" or the first volume card if reader_page hasn't appeared yet.
            var page = device.wait(Until.findObject(By.res("reader_page")), 4_000)
            if (page == null) {
                val startReading =
                    device.findObject(By.text("Start Reading"))
                        ?: device.findObject(By.res("cover_card"))
                startReading?.click()
                device.waitForIdle()
                page = device.wait(Until.findObject(By.res("reader_page")), 5_000)
            }
            if (page != null) {
                repeat(2) {
                    device.swipe(
                        (device.displayWidth * 0.8).toInt(),
                        device.displayHeight / 2,
                        (device.displayWidth * 0.2).toInt(),
                        device.displayHeight / 2,
                        10,
                    )
                    device.waitForIdle()
                }
                device.swipe(
                    (device.displayWidth * 0.2).toInt(),
                    device.displayHeight / 2,
                    (device.displayWidth * 0.8).toInt(),
                    device.displayHeight / 2,
                    10,
                )
                device.waitForIdle()

                val zoomTarget =
                    device.wait(
                        Until.findObject(By.res("reader_page")),
                        5_000,
                    )
                zoomTarget?.pinchOpen(0.7f)
                device.waitForIdle()
                zoomTarget?.pinchClose(0.7f)
                device.waitForIdle()

                device.pressBack()
                device.waitForIdle()
            }

            // Return from SeriesDetail to the library if we stepped through it.
            if (device.hasObject(By.text("Start Reading"))) {
                device.pressBack()
                device.waitForIdle()
            }
        }
}
