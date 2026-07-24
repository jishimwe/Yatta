package com.jpishimwe.yatta.ui.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SettingsFormatTest {
    @Test
    fun `zero bytes formats as 0 B`() {
        assertEquals("0 B", formatBytes(0L))
    }

    @Test
    fun `sub-kilobyte counts format in bytes`() {
        assertEquals("512 B", formatBytes(512L))
    }

    @Test
    fun `sub-megabyte counts format in kilobytes`() {
        assertEquals("488 KB", formatBytes(500_000L))
    }

    @Test
    fun `sub-gigabyte counts format in megabytes`() {
        assertEquals("148 MB", formatBytes(155_190_723L))
    }

    @Test
    fun `gigabyte-and-above counts format with one decimal`() {
        assertEquals("2.3 GB", formatBytes(2_469_396_397L))
    }
}
