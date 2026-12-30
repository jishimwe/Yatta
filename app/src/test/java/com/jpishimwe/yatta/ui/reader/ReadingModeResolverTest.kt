package com.jpishimwe.yatta.ui.reader

import androidx.window.core.layout.WindowSizeClass
import com.jpishimwe.yatta.model.ReadingMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Unit coverage for the pure [resolveReadingMode] decision: every window width × starting mode ×
 * pin combination. Pillar A of window adaptivity.
 */
class ReadingModeResolverTest {
    private val pagedModes = listOf(ReadingMode.Single, ReadingMode.Spread)
    private val continuousModes =
        listOf(ReadingMode.WebtoonVertical, ReadingMode.ContinuousHorizontal)
    private val compactWidth = WindowSizeClass(0, 0)
    private val mediumWidth = WindowSizeClass(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND, 0)
    private val expandedWidth = WindowSizeClass(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND, 0)
    private val largeWidth = WindowSizeClass(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND, 0)
    private val allWidths = listOf(compactWidth, mediumWidth, expandedWidth, largeWidth)

    @Test
    fun `expanded and large landscape windows default a paged mode to Spread when unpinned`() {
        for (width in listOf(expandedWidth, largeWidth)) {
            for (mode in pagedModes) {
                assertEquals(
                    ReadingMode.Spread,
                    resolveReadingMode(
                        windowSizeClass = width,
                        isLandscape = true,
                        current = mode,
                        userPinned = false,
                    ),
                )
            }
        }
    }

    @Test
    fun `expanded portrait window stays Single even when unpinned`() {
        // A huge tablet (e.g. Tab S11 Ultra) is EXPANDED-width in portrait too; a portrait-shaped
        // window must not force a cramped two-page spread.
        for (mode in pagedModes) {
            assertEquals(
                ReadingMode.Single,
                resolveReadingMode(
                    windowSizeClass = expandedWidth,
                    isLandscape = false,
                    current = mode,
                    userPinned = false,
                ),
            )
        }
    }

    @Test
    fun `medium and compact windows default a paged mode to Single at any aspect`() {
        for (width in listOf(mediumWidth, compactWidth)) {
            for (mode in pagedModes) {
                for (landscape in listOf(true, false)) {
                    assertEquals(
                        ReadingMode.Single,
                        resolveReadingMode(
                            windowSizeClass = width,
                            isLandscape = landscape,
                            current = mode,
                            userPinned = false,
                        ),
                    )
                }
            }
        }
    }

    @Test
    fun `a pinned mode is never overridden by the window default`() {
        for (width in allWidths) {
            for (mode in pagedModes + continuousModes) {
                for (landscape in listOf(true, false)) {
                    assertEquals(
                        mode,
                        resolveReadingMode(
                            windowSizeClass = width,
                            isLandscape = landscape,
                            current = mode,
                            userPinned = true,
                        ),
                    )
                }
            }
        }
    }

    @Test
    fun `continuous modes are left untouched at every width even when unpinned`() {
        for (width in allWidths) {
            for (mode in continuousModes) {
                for (landscape in listOf(true, false)) {
                    assertEquals(
                        mode,
                        resolveReadingMode(
                            windowSizeClass = width,
                            isLandscape = landscape,
                            current = mode,
                            userPinned = false,
                        ),
                    )
                }
            }
        }
    }
}
