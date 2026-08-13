package com.jpishimwe.yatta.data.scan

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Unit coverage for the pure half of the unmounted-volume probe (#47).
 *
 * The important cases are the negative ones: an id this parser cannot read must yield `null` so the
 * caller treats the volume as unknown rather than missing. Reporting "unmounted" off a bad parse
 * would turn healthy roots red, which is worse than the bug being fixed.
 */
class TreeUriVolumeTest {
    @Test
    fun `reads the volume token from a removable card id`() {
        assertEquals("1B45-B9F0", TreeUriVolume.volumeOf("1B45-B9F0:YattaCardScratch"))
    }

    @Test
    fun `reads primary for internal storage`() {
        assertEquals("primary", TreeUriVolume.volumeOf("primary:Books"))
    }

    @Test
    fun `reads the volume when the path itself contains colons`() {
        assertEquals("primary", TreeUriVolume.volumeOf("primary:Books/12:34/x"))
    }

    @Test
    fun `reads the volume when the path is empty`() {
        assertEquals("1B45-B9F0", TreeUriVolume.volumeOf("1B45-B9F0:"))
    }

    @Test
    fun `returns null for an id with no separator`() {
        assertNull(TreeUriVolume.volumeOf("some-opaque-cloud-id"))
    }

    @Test
    fun `returns null for a leading separator rather than an empty volume`() {
        assertNull(TreeUriVolume.volumeOf(":Books"))
    }

    @Test
    fun `returns null for null and blank ids`() {
        assertNull(TreeUriVolume.volumeOf(null))
        assertNull(TreeUriVolume.volumeOf(""))
    }

    @Test
    fun `recognises primary case-insensitively and rejects other volumes`() {
        assertTrue(TreeUriVolume.isPrimary("primary"))
        assertTrue(TreeUriVolume.isPrimary("PRIMARY"))
        assertFalse(TreeUriVolume.isPrimary("1B45-B9F0"))
        assertFalse(TreeUriVolume.isPrimary("home"))
    }
}
