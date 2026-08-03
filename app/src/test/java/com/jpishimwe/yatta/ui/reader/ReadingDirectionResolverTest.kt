package com.jpishimwe.yatta.ui.reader

import com.jpishimwe.yatta.model.ReadingDirection
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Unit coverage for the pure [resolveReadingDirection] precedence chain: one case per rung, plus
 * the precedence pairs between adjacent rungs. See the reading-direction-resolution plan's D1.
 */
class ReadingDirectionResolverTest {
    @Test
    fun `pinned wins over everything`() {
        val resolved =
            resolveReadingDirection(
                pinned = ReadingDirection.Ltr,
                series = ReadingDirection.Rtl,
                source = ReadingDirection.Rtl,
                appDefault = ReadingDirection.Rtl,
            )
        assertEquals(ReadingDirection.Ltr, resolved.direction)
        assertEquals(DirectionOrigin.Pinned, resolved.origin)
    }

    @Test
    fun `series wins when unpinned`() {
        val resolved =
            resolveReadingDirection(
                pinned = null,
                series = ReadingDirection.Rtl,
                source = ReadingDirection.Ltr,
                appDefault = ReadingDirection.Ltr,
            )
        assertEquals(ReadingDirection.Rtl, resolved.direction)
        assertEquals(DirectionOrigin.Series, resolved.origin)
    }

    @Test
    fun `source wins when no series`() {
        val resolved =
            resolveReadingDirection(
                pinned = null,
                series = null,
                source = ReadingDirection.Rtl,
                appDefault = ReadingDirection.Ltr,
            )
        assertEquals(ReadingDirection.Rtl, resolved.direction)
        assertEquals(DirectionOrigin.ComicInfo, resolved.origin)
    }

    @Test
    fun `default is the floor`() {
        val resolved =
            resolveReadingDirection(
                pinned = null,
                series = null,
                source = null,
                appDefault = ReadingDirection.Rtl,
            )
        assertEquals(ReadingDirection.Rtl, resolved.direction)
        assertEquals(DirectionOrigin.AppDefault, resolved.origin)
    }
}
