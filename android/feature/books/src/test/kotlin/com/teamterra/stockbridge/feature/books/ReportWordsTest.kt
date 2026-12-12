package com.teamterra.stockbridge.feature.books

import com.teamterra.stockbridge.core.model.api.ReportSuggestion
import com.teamterra.stockbridge.feature.books.report.ReportState
import com.teamterra.stockbridge.feature.books.report.ReportWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReportWordsTest {
    @Test
    fun suggestionKindsMapToTheirWords() {
        val offer = ReportWords.advice(ReportSuggestion("answer_offer", itemName = "Good Day ₹20", requestId = "req-1"))
        assertEquals(R.string.books_report_answer_offer, offer.text)
        assertEquals("req-1", offer.requestId)
        assertEquals(R.string.books_report_answer_offer_plain, ReportWords.advice(ReportSuggestion("answer_offer", requestId = "r")).text)
        assertEquals(R.string.books_report_order_less, ReportWords.advice(ReportSuggestion("order_less", "h", "Horlicks 500 g")).text)
        assertEquals(R.string.books_report_order_more, ReportWords.advice(ReportSuggestion("order_more", "p", "Parle-G")).text)
        val none = ReportWords.advice(ReportSuggestion("none"))
        assertEquals(R.string.books_report_all_good, none.text)
        assertNull(none.requestId)
        // An unknown kind from a newer server never shows a made-up line.
        assertEquals(R.string.books_report_all_good, ReportWords.advice(ReportSuggestion("something_new")).text)
    }

    @Test
    fun statesFirstWeekEmptyWeekFull() {
        val r = Samples.report
        assertEquals(ReportState.Full, ReportWords.state(r))
        assertEquals(ReportState.FirstWeek, ReportWords.state(r.copy(firstWeek = true, bills = 0)))
        assertEquals(ReportState.EmptyWeek, ReportWords.state(r.copy(bills = 0)))
    }

    @Test
    fun barsAreSharesOfTheBestDay() {
        val bars = ReportWords.bars(Samples.report.days)
        assertEquals(1f, bars.max())
        assertEquals(7, bars.size)
        assertEquals(listOf(0f, 0f), ReportWords.bars(Samples.report.days.take(2).map { it.copy(salesPaise = 0) }))
    }

    @Test
    fun savedDraftWording() {
        assertEquals(R.string.books_report_credit_note, ReportWords.savedText("credit_note"))
        assertEquals(R.string.books_report_clearance, ReportWords.savedText("clearance_bill"))
        assertEquals(R.string.books_report_claim, ReportWords.savedText("brand_claim"))
    }

    @Test
    fun theCardCarriesTheOneFooterItsDataCallsFor() {
        val real = Samples.report.copy(synthetic = false, simulated = false)
        assertEquals(null, ReportWords.footer(real))
        assertEquals(R.string.books_report_simulated, ReportWords.footer(real.copy(simulated = true)))
        assertEquals(R.string.books_report_synthetic, ReportWords.footer(real.copy(synthetic = true)))
        assertEquals(R.string.books_report_demo_both, ReportWords.footer(real.copy(synthetic = true, simulated = true)))
    }
}
