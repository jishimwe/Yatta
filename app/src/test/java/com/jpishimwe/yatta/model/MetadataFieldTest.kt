package com.jpishimwe.yatta.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MetadataFieldTest {
    @Test
    fun `serialize joins field names with commas`() {
        val locked = setOf(MetadataField.Writer, MetadataField.Genre)

        assertEquals(setOf("Writer", "Genre"), locked.serializeLockedFields().split(",").toSet())
    }

    @Test
    fun `empty set serializes to an empty string`() {
        assertEquals("", emptySet<MetadataField>().serializeLockedFields())
    }

    @Test
    fun `round-trips through serialize and parse`() {
        val locked = setOf(MetadataField.Writer, MetadataField.Genre, MetadataField.Volume)

        assertEquals(locked, locked.serializeLockedFields().toLockedFields())
    }

    @Test
    fun `empty string parses to an empty set`() {
        assertTrue("".toLockedFields().isEmpty())
    }

    @Test
    fun `unknown tokens are dropped rather than failing`() {
        assertEquals(setOf(MetadataField.Writer), "Writer,NotAField,".toLockedFields())
    }

    @Test
    fun `tokens tolerate surrounding whitespace`() {
        assertEquals(
            setOf(MetadataField.Writer, MetadataField.Genre),
            " Writer , Genre ".toLockedFields(),
        )
    }
}
