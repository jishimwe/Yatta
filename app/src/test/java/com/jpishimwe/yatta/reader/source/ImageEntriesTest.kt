package com.jpishimwe.yatta.reader.source

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ImageEntriesTest {
    @Test
    fun `natural order sorts numbers numerically not lexicographically`() {
        val input = listOf("page10.jpg", "page2.jpg", "page1.jpg", "page20.jpg", "page3.jpg")
        val sorted = input.sortedWith(NaturalOrderComparator)
        assertEquals(
            listOf("page1.jpg", "page2.jpg", "page3.jpg", "page10.jpg", "page20.jpg"),
            sorted,
        )
    }

    @Test
    fun `natural order handles zero padding and nested paths`() {
        val input = listOf("ch1/008.png", "ch1/010.png", "ch1/009.png", "ch1/100.png")
        val sorted = input.sortedWith(NaturalOrderComparator)
        assertEquals(listOf("ch1/008.png", "ch1/009.png", "ch1/010.png", "ch1/100.png"), sorted)
    }

    @Test
    fun `natural order is case-insensitive on letters`() {
        val sorted = listOf("B.jpg", "a.jpg", "C.jpg").sortedWith(NaturalOrderComparator)
        assertEquals(listOf("a.jpg", "B.jpg", "C.jpg"), sorted)
    }

    @Test
    fun `image extensions are recognised case-insensitively`() {
        assertTrue(isImageName("cover.JPG"))
        assertTrue(isImageName("a/b/scan.webp"))
        assertTrue(isImageName("page.avif"))
        assertFalse(isImageName("ComicInfo.xml"))
        assertFalse(isImageName("notes"))
        assertFalse(isImageName("trailingdot."))
    }
}
