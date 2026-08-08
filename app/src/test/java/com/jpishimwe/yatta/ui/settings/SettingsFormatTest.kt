package com.jpishimwe.yatta.ui.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.Locale

class SettingsFormatTest {
    // Literal (not stringResource-sourced) labels, deliberately decoupled from the app's real
    // strings.xml values so this test doesn't need Robolectric — see ByteUnitLabels' doc.
    private val units =
        ByteUnitLabels(bytes = "B", kilobytes = "KB", megabytes = "MB", gigabytes = "GB")

    @Test
    fun `zero bytes formats as 0 B`() {
        assertEquals("0 B", formatBytes(0L, units, Locale.US))
    }

    @Test
    fun `sub-kilobyte counts format in bytes`() {
        assertEquals("512 B", formatBytes(512L, units, Locale.US))
    }

    @Test
    fun `sub-megabyte counts format in kilobytes`() {
        assertEquals("488 KB", formatBytes(500_000L, units, Locale.US))
    }

    @Test
    fun `sub-gigabyte counts format in megabytes`() {
        assertEquals("148 MB", formatBytes(155_190_723L, units, Locale.US))
    }

    @Test
    fun `gigabyte-and-above counts format with one decimal`() {
        assertEquals("2.3 GB", formatBytes(2_469_396_397L, units, Locale.US))
    }

    // N9: previously only the GB branch used a Locale at all, and none used one for digit
    // grouping — a value that groups by thousands under a US locale never did under any locale.

    @Test
    fun `thousands separators follow the given locale, not just the GB branch`() {
        // The B/KB/MB branches are each capped just under their next unit (1023 max), so a
        // four-digit grouped value can only ever appear in the B branch — but before this change
        // none of the three interpolated a raw Int with no grouping at all.
        assertEquals("1,023 B", formatBytes(1023L, units, Locale.US))
    }

    @Test
    fun `the decimal separator follows the given locale`() {
        assertEquals("2,3 GB", formatBytes(2_469_396_397L, units, Locale.GERMANY))
    }
}
