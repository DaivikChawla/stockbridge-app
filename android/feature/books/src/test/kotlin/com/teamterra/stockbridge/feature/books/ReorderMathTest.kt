package com.teamterra.stockbridge.feature.books

import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.feature.books.reorder.Order
import com.teamterra.stockbridge.feature.books.reorder.ReorderViewModel
import com.teamterra.stockbridge.feature.books.reorder.SendProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReorderMathTest {
    private val sug = Samples.suggestion

    @Test
    fun oneStepperPerItemSumsItsLines() {
        val order = Order.of(sug, 1_000_000)
        assertEquals(listOf("bournvita_500g", "parle_g_10", "tata_salt_1kg"), order.items.map { it.itemId })
        val bournvita = order.items.first()
        assertEquals(6, bournvita.suggested)
        assertEquals(4, bournvita.takeBack)
        assertEquals(6, order.qtyOf("bournvita_500g"))
        // The body has one line per item, never per source.
        assertEquals(3, order.body().lines.size)
    }

    @Test
    fun amountFillsTakeBackFirstThenFreshLikeTheServer() {
        val bournvita = Order.of(sug, 0).items.first()
        assertEquals(3L * 24000, bournvita.amountFor(3))
        assertEquals(9L * 24000, bournvita.amountFor(9)) // past the suggestion: the rest is fresh
        assertEquals(0L, bournvita.amountFor(0))
    }

    @Test
    fun overBudgetBlocksSendAndOffersOnlySendAnyway() {
        val order = Order.of(sug, 176000) // ₹2,480 suggested against ₹1,760 left
        assertEquals(248000L, order.totalPaise)
        assertEquals(72000L, order.overPaise)
        assertFalse(order.canSend)
        assertTrue(order.canSendAnyway)
        // Inside the budget: Send is on, and nothing is accepted over it.
        val trimmed = order.change("bournvita_500g", -3)
        assertEquals(176000L, trimmed.totalPaise)
        assertTrue(trimmed.canSend)
        assertFalse(trimmed.canSendAnyway)
        assertEquals(0, trimmed.body().overBudgetAcceptedPaise)
        assertEquals(0L, trimmed.leftAfterPaise)
    }

    @Test
    fun overrideCarriesExactlyTheOverageShown() {
        val order = Order.of(sug, 176000)
        val body = order.body(order.overPaise)
        assertEquals(72000, body.overBudgetAcceptedPaise)
        assertEquals(listOf(6, 48, 20), body.lines.map { it.qty })
    }

    @Test
    fun anAllZeroOrderCantBeSent() {
        var order = Order.of(sug, 10_000_000)
        order.items.forEach { order = order.change(it.itemId, -1000) }
        assertEquals(0L, order.totalPaise)
        assertFalse(order.canSend)
        assertFalse(order.canSendAnyway)
        assertEquals(Order.MAX_QTY, order.change("parle_g_10", 10_000).qtyOf("parle_g_10"))
    }

    @Test
    fun sendProblemsInWords() {
        assertEquals(SendProblem.Offline, ReorderViewModel.problemOf(ApiError.Offline))
        assertEquals(SendProblem.BudgetChanged, ReorderViewModel.problemOf(http(409, "over_budget")))
        assertEquals(SendProblem.Stale, ReorderViewModel.problemOf(http(409, "suggestion_stale")))
        assertEquals(SendProblem.AlreadySent, ReorderViewModel.problemOf(http(409, "already_sent")))
        assertEquals(SendProblem.Failed, ReorderViewModel.problemOf(http(422, "validation_error")))
    }
}

internal fun http(status: Int, code: String) =
    ApiError.Http(status, com.teamterra.stockbridge.core.model.api.Problem(title = code, status = status, code = code))
