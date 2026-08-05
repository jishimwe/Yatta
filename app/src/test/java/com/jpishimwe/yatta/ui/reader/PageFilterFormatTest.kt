package com.jpishimwe.yatta.ui.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("filterValueLabel")
class PageFilterFormatTest {
    @Test
    fun `neutral prints bare zero, not a percentage`() {
        // At rest every readout in the panel should say "untouched", not report data.
        assertEquals("0", filterValueLabel(0f, bipolar = true))
        assertEquals("0", filterValueLabel(0f, bipolar = false))
    }

    @Test
    fun `bipolar values carry an explicit sign`() {
        assertEquals("+15%", filterValueLabel(0.15f, bipolar = true))
        assertEquals("−15%", filterValueLabel(-0.15f, bipolar = true))
        assertEquals("+100%", filterValueLabel(1f, bipolar = true))
        assertEquals("−100%", filterValueLabel(-1f, bipolar = true))
    }

    @Test
    fun `the negative sign is U+2212, not a hyphen`() {
        // A hyphen is narrower than "+", so a tabular-nums column twitches as a value crosses zero.
        assertEquals('−', filterValueLabel(-0.4f, bipolar = true).first())
    }

    @Test
    fun `unipolar values carry no sign`() {
        assertEquals("30%", filterValueLabel(0.3f, bipolar = false))
        assertEquals("100%", filterValueLabel(1f, bipolar = false))
    }

    @Test
    fun `values rounding to zero print as neutral rather than a signed zero`() {
        // 0.004 -> 0.4% -> rounds to 0. "+0%" would be a readout that contradicts its own slider.
        assertEquals("0", filterValueLabel(0.004f, bipolar = true))
        assertEquals("0", filterValueLabel(-0.004f, bipolar = true))
    }

    @Test
    fun `rounding is half-up on the percentage, not truncation`() {
        assertEquals("+16%", filterValueLabel(0.155f, bipolar = true))
        assertEquals("+1%", filterValueLabel(0.005f, bipolar = true))
    }
}
