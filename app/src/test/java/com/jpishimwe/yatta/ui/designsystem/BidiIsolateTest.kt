package com.jpishimwe.yatta.ui.designsystem

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private const val FSI = "\u2068"
private const val PDI = "\u2069"

/**
 * Unit coverage for the bidi isolate behind #46 — a size like `508 MB` rendering as
 * `MB · rebuilds as you read ٥٠٨` once the layout direction went RTL.
 *
 * The characters are invisible, so these assert on code points rather than on anything eyeballable.
 */
class BidiIsolateTest {
    @Test
    fun `wraps the value in a first-strong isolate`() {
        assertEquals("${FSI}508 MB$PDI", bidiIsolate("508 MB"))
    }

    @Test
    fun `leaves the value itself untouched`() {
        val value = "Internal storage / Books"
        val wrapped = bidiIsolate(value)
        assertEquals(value, wrapped.removePrefix(FSI).removeSuffix(PDI))
    }

    @Test
    fun `wraps an empty value without collapsing it`() {
        assertEquals("$FSI$PDI", bidiIsolate(""))
    }

    @Test
    fun `uses first-strong rather than a forced direction`() {
        // U+2066 (LRI) and U+2067 (RLI) would pin the direction; the whole point is that the value
        // decides for itself, so neither may appear.
        val wrapped = bidiIsolate("508 MB")
        assertTrue(wrapped.none { it == '\u2066' || it == '\u2067' })
    }

    @Test
    fun `nests without the inner isolate closing the outer one`() {
        val inner = bidiIsolate("Books")
        val outer = bidiIsolate("Internal / $inner")
        assertEquals(2, outer.count { it == '⁨' })
        assertEquals(2, outer.count { it == '⁩' })
        assertTrue(outer.startsWith(FSI) && outer.endsWith(PDI))
    }
}
