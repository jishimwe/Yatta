package com.jpishimwe.yatta.ui.reader

import androidx.window.core.layout.WindowWidthSizeClass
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
    private val allWidths =
        listOf(
            WindowWidthSizeClass.COMPACT,
            WindowWidthSizeClass.MEDIUM,
            WindowWidthSizeClass.EXPANDED,
        )

    @Test
    fun `expanded landscape window defaults a paged mode to Spread when unpinned`() {
        for (mode in pagedModes) {
            assertEquals(
                ReadingMode.Spread,
                resolveReadingMode(
                    WindowWidthSizeClass.EXPANDED,
                    isLandscape = true,
                    current = mode,
                    userPinned = false,
                ),
            )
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
                    WindowWidthSizeClass.EXPANDED,
                    isLandscape = false,
                    current = mode,
                    userPinned = false,
                ),
            )
        }
    }

    @Test
    fun `medium and compact windows default a paged mode to Single at any aspect`() {
        for (width in listOf(WindowWidthSizeClass.MEDIUM, WindowWidthSizeClass.COMPACT)) {
            for (mode in pagedModes) {
                for (landscape in listOf(true, false)) {
                    assertEquals(
                        ReadingMode.Single,
                        resolveReadingMode(
                            width,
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
                            width,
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
                            width,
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
