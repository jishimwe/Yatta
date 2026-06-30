package com.jpishimwe.yatta.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test

/**
 * Drives cold start -> library grid scroll -> open a comic -> page forward/back -> pinch-zoom ->
 * back to library on the physical tablet's real library, so the recorded profile reflects actual
 * usage. UiAutomator finds elements via the `cover_card` / `reader_page` testTags exposed as
 * resource-ids by MainActivity's `testTagsAsResourceId = true` (see app/src/main/.../MainActivity.kt).
 */
class BaselineProfileGenerator {
    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Test
    fun generate() =
        baselineProfileRule.collect(packageName = "com.jpishimwe.yatta") {
            pressHome()
            startActivityAndWait()

            device.wait(Until.hasObject(By.res(packageName, "cover_card")), 5_000)
            device.swipe(
                device.displayWidth / 2,
                (device.displayHeight * 0.8).toInt(),
                device.displayWidth / 2,
                (device.displayHeight * 0.2).toInt(),
                10,
            )
            device.waitForIdle()

            val cover = device.wait(Until.findObject(By.res(packageName, "cover_card")), 5_000)
            cover?.click()
            device.waitForIdle()

            val page = device.wait(Until.findObject(By.res(packageName, "reader_page")), 5_000)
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
                        Until.findObject(By.res(packageName, "reader_page")),
                        5_000,
                    )
                zoomTarget?.pinchOpen(0.7f)
                device.waitForIdle()
                zoomTarget?.pinchClose(0.7f)
                device.waitForIdle()
            }

            device.pressBack()
            device.waitForIdle()
        }
}
