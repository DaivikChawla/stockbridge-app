package com.teamterra.stockbridge.feature.bills

import com.teamterra.stockbridge.core.data.outbox.OutboxEntity
import com.teamterra.stockbridge.core.data.outbox.OutboxKind
import com.teamterra.stockbridge.core.data.outbox.OutboxState
import com.teamterra.stockbridge.core.model.api.Problem
import com.teamterra.stockbridge.core.model.api.SaleLineOut
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.core.network.http.ApiError
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** Bills grouped by shop day (IST), totals of settled bills only, outbox rows, and edit problems in words (task 21). */
class BillGroupsTest {
    private val today = LocalDate.of(2026, 12, 6)

    private fun sale(id: String, at: String, status: String = "saved", paid: Int? = 3800, source: String = "upi") = SaleOut(
        id = id,
        shopId = "shop-1",
        mode = "manual",
        status = status,
        paidPaise = paid,
        totalPaise = paid ?: 2800,
        paymentSource = source,
        parser = "tiles",
        checksumResult = "match",
        clientCreatedAt = at,
        lines = listOf(SaleLineOut("maggi_14", 2, 1400), SaleLineOut("lays_10", 1, 1000))
    )

    private val rows =
        listOfNotNull(
            // 00:10 IST on the 6th is still the 5th in UTC: it belongs to today, shop time.
            rowOf(sale("a", "2026-12-05T18:40:00Z")),
            rowOf(sale("b", "2026-12-06T05:00:00Z", status = "flagged", paid = 5000)),
            rowOf(sale("c", "2026-12-06T06:00:00Z", status = "cash_confirmed", paid = null, source = "cash")),
            rowOf(sale("d", "2026-12-05T10:00:00Z")),
            rowOf(sale("e", "2026-11-25T10:00:00Z"))
        )

    @Test
    fun todayCountsSettledBillsOnlyAndSaysHowManyNeedTheOwner() {
        val s = summarize(rows, BillRange.Today, today)
        assertEquals(listOf("c", "b", "a"), s.days.single().rows.map { it.id })
        assertEquals(2, s.count)
        assertEquals(3800L + 2800L, s.settledPaise)
        assertEquals(1, s.needYou)
    }

    @Test
    fun yesterdayAndTheWeekUseShopDays() {
        assertEquals(listOf("d"), summarize(rows, BillRange.Yesterday, today).days.single().rows.map { it.id })
        val week = summarize(rows, BillRange.Week, today)
        assertEquals(listOf(today, today.minusDays(1)), week.days.map { it.day })
        assertEquals(3, week.count)
    }

    @Test
    fun aBillInTheOutboxShowsAsWaitingToSend() {
        val body = """{"shop_id":"shop-1","items":[{"item_id":"maggi_14","qty":2}],"paid_paise":2800,"payment_source":"upi",
            "client_created_at":"2026-12-06T07:00:00Z"}"""
        val entry = OutboxEntity(1, "b", "u", "shop", "shop-1", OutboxKind.Sale, "POST", "/v1/sales", body, "k", 0)
        val row = rowOf(entry)!!
        assertEquals(BillStatus.Waiting, row.status)
        assertEquals(2800L, row.amountPaise)
        assertEquals(BillStatus.CouldNotSend, rowOf(entry.copy(state = OutboxState.Failed))!!.status)
        assertEquals(null, rowOf(entry.copy(state = OutboxState.Sent)))
        // Waiting bills are shown but not added to the settled total.
        assertEquals(0L, summarize(listOf(row), BillRange.Today, today).settledPaise)
    }

    /** Issue #56 (money): a bill the server refused stays with its items and amount, and counts as needing the owner. */
    @Test
    fun aRefusedBillKeepsItsItemsAndSaysWhy() {
        val body = """{"shop_id":"shop-1","items":[{"item_id":"maggi_14","qty":2}],"paid_paise":2800,"payment_source":"upi",
            "client_created_at":"2026-12-06T07:00:00Z"}"""
        val entry =
            OutboxEntity(
                7, "b", "u", "shop", "shop-1", OutboxKind.Sale, "POST", "/v1/sales", body, "k", 0,
                state = OutboxState.Failed, lastErrorCode = "payment_used"
            )
        val row = rowOf(entry)!!
        assertEquals(listOf("maggi_14" to 2), row.itemIds)
        assertEquals(2800L, row.amountPaise)
        assertEquals(RefusedBill(7, paymentUsed = true), row.refused)
        assertEquals(1, summarize(listOf(row), BillRange.Today, today).needYou)
        assertEquals("found from any day", 1, summarize(listOf(row), BillRange.Today, today.plusDays(9)).needYou)
        assertEquals(false, rowOf(entry.copy(lastErrorCode = "total_changed"))!!.refused!!.paymentUsed)
        assertEquals(null, rowOf(entry.copy(state = OutboxState.Pending))!!.refused)
        assertEquals("refused before it kept anything", null, rowOf(entry.copy(bodyJson = ""))!!.refused)
    }

    @Test
    fun editRefusalsBecomeWordsTheOwnerCanActOn() {
        fun http(code: String) = ApiError.Http(409, Problem(type = "about:blank", title = "x", status = 409, code = code))
        assertEquals(EditProblem.Changed, editProblem(http("version_conflict")))
        assertEquals(EditProblem.WindowClosed, editProblem(http("edit_window_closed")))
        assertEquals(EditProblem.DoesNotAddUp, editProblem(http("does_not_add_up")))
        assertEquals(EditProblem.OnKhata, editProblem(http("on_khata")))
        assertEquals(EditProblem.StockCounted, editProblem(http("stock_counted")))
        assertEquals(EditProblem.Offline, editProblem(ApiError.Offline))
    }
}
