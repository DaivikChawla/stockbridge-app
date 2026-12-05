package com.teamterra.stockbridge.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatRupeesTest {
    @Test
    fun indianGroupingAndPaise() {
        assertEquals("₹0", formatRupees(0))
        assertEquals("₹10", formatRupees(1_000))
        assertEquals("₹999", formatRupees(99_900))
        assertEquals("₹2,160", formatRupees(216_000))
        assertEquals("₹1,23,456.50", formatRupees(12_345_650))
        assertEquals("₹12,34,56,789", formatRupees(123_456_789_00))
        assertEquals("₹28.05", formatRupees(2_805))
        assertEquals("−₹50", formatRupees(-5_000))
    }
}
