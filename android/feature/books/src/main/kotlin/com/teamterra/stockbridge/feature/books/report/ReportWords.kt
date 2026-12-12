package com.teamterra.stockbridge.feature.books.report

import com.teamterra.stockbridge.core.model.api.ReportDay
import com.teamterra.stockbridge.core.model.api.ReportSuggestion
import com.teamterra.stockbridge.core.model.api.WeeklyReportOut
import com.teamterra.stockbridge.feature.books.R

/** The one suggestion, worded from resources: the server sends a kind and an item, never words. */
data class Advice(val text: Int, val item: String?, val requestId: String? = null)

/** What the report page shows. */
enum class ReportState { FirstWeek, EmptyWeek, Full }

object ReportWords {
    /**
     * The one footer line on the card, and so on the shared image (ADR-042): seeded sales, simulated UPI payments, or
     * both. It comes from the report's own data, never from the screen; null for a week of real sales.
     */
    fun footer(r: WeeklyReportOut): Int? = when {
        r.synthetic && r.simulated -> R.string.books_report_demo_both
        r.synthetic -> R.string.books_report_synthetic
        r.simulated -> R.string.books_report_simulated
        else -> null
    }

    fun state(r: WeeklyReportOut): ReportState = when {
        r.firstWeek -> ReportState.FirstWeek
        r.bills == 0 -> ReportState.EmptyWeek
        else -> ReportState.Full
    }

    fun advice(s: ReportSuggestion): Advice = when (s.kind) {
        "answer_offer" -> if (s.itemName != null) {
            Advice(R.string.books_report_answer_offer, s.itemName, s.requestId)
        } else {
            Advice(R.string.books_report_answer_offer_plain, null, s.requestId)
        }

        "order_less" -> s.itemName?.let { Advice(R.string.books_report_order_less, it) } ?: Advice(R.string.books_report_all_good, null)

        "order_more" -> s.itemName?.let { Advice(R.string.books_report_order_more, it) } ?: Advice(R.string.books_report_all_good, null)

        else -> Advice(R.string.books_report_all_good, null)
    }

    /** Each day's bar as a share of the best day (0 to 1). A week of ₹0 draws no bars. */
    fun bars(days: List<ReportDay>): List<Float> {
        val best = days.maxOfOrNull { it.salesPaise } ?: 0
        return days.map { if (best <= 0) 0f else it.salesPaise.toFloat() / best }
    }

    /** Which document line wording a saved draft takes. */
    fun savedText(type: String): Int = when (type) {
        "credit_note" -> R.string.books_report_credit_note
        "clearance_bill" -> R.string.books_report_clearance
        else -> R.string.books_report_claim
    }
}
