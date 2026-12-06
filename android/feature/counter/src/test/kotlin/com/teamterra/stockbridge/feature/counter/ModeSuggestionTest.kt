package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.feature.counter.data.ModeHint
import com.teamterra.stockbridge.feature.counter.data.suggestMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModeSuggestionTest {
    private fun bill(mode: String = "auto", taps: Int = 0, status: String = "saved", id: String) =
        Samples.sale(status, id = id).copy(mode = mode, taps = taps)

    private val today = { _: com.teamterra.stockbridge.core.model.api.SaleOut -> true }

    @Test
    fun manyTapsInAutoTodaySuggestManual() {
        val bills = listOf(bill(taps = 1, id = "1"), bill(status = "flagged", id = "2"), bill(id = "3"), bill(id = "4"))
        assertEquals(ModeHint.TryManual, suggestMode(CounterMode.Auto, true, bills, today))
        assertNull(suggestMode(CounterMode.Auto, true, bills.take(3), today)) // fewer than 4 today: too early to say
        assertNull(suggestMode(CounterMode.Auto, true, bills.map { it.copy(taps = 0, status = "saved") }, today))
    }

    @Test
    fun cleanRecentAutoBillsSuggestAutoOnlyWithTheMicConsent() {
        val clean = (1..10).map { bill(id = "$it") }
        assertEquals(ModeHint.TryAuto, suggestMode(CounterMode.Manual, true, clean, today))
        assertNull(suggestMode(CounterMode.Manual, false, clean, today))
        assertNull(suggestMode(CounterMode.Manual, true, clean.take(9), today))
        val messy = clean.mapIndexed { i, b -> if (i < 3) b.copy(taps = 1) else b }
        assertNull(suggestMode(CounterMode.Manual, true, messy, today))
    }
}
