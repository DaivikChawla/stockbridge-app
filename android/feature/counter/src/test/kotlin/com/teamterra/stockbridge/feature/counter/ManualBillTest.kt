package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.core.model.api.ParsedLineOut
import com.teamterra.stockbridge.feature.counter.data.ManualDraft
import com.teamterra.stockbridge.feature.counter.data.ManualDraft.Check
import com.teamterra.stockbridge.feature.counter.data.ManualPayment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Manual's bill being made (task 21): taps, long-press, steppers, spoken lines, unclear packs and the check. */
class ManualBillTest {
    private val price = mapOf("maggi_14" to 1400L, "lays_10" to 1000L, "surf_10" to 1000L, "surf_20" to 2000L)::get
    private val empty = ManualDraft(id = "d")

    @Test
    fun twoTapsAndTheUpiAmountAddUp() {
        val d = empty.copy(payment = ManualPayment.Typed(3800)).add("maggi_14").add("maggi_14").add("lays_10")
        assertEquals(listOf("maggi_14" to 2, "lays_10" to 1), d.lines.map { it.itemId to it.qty })
        assertEquals(3800L, d.totalPaise(price))
        assertEquals(Check.AddsUp(3800), d.check(price))
    }

    @Test
    fun longPressAndTheStepperTakeOneAwayAndTheLineGoesAtZero() {
        val d = empty.add("maggi_14", 2)
        assertEquals(1, d.remove("maggi_14").qtyOf("maggi_14"))
        assertTrue(d.remove("maggi_14").remove("maggi_14").lines.isEmpty())
        assertTrue(d.setQty("maggi_14", 0).lines.isEmpty())
        assertEquals(5, d.setQty("lays_10", 5).qtyOf("lays_10"))
        assertEquals(ManualDraft.MAX_QTY, d.setQty("lays_10", 500).qtyOf("lays_10"))
    }

    @Test
    fun spokenLinesJoinAndAnUnclearPackIsAskedNeverGuessed() {
        val d =
            empty.addSpoken(
                listOf(ParsedLineOut(2, listOf("maggi_14")), ParsedLineOut(1, listOf("surf_10", "surf_20"), "ek surf"))
            )
        assertEquals(2, d.qtyOf("maggi_14"))
        assertEquals(0, d.qtyOf("surf_10") + d.qtyOf("surf_20"))
        assertEquals(Check.Asking, d.check(price))
        val answered = d.answer("surf_20")
        assertEquals(1, answered.qtyOf("surf_20"))
        assertTrue(answered.asking.isEmpty())
        // An answer that isn't one of the options changes nothing; "leave it out" drops the line.
        assertEquals(d, d.answer("lays_10"))
        assertEquals(0, d.skipAsk().qtyOf("surf_20"))
    }

    @Test
    fun theCheckSaysWhatIsMissing() {
        assertEquals(Check.Empty, empty.check(price))
        assertEquals(Check.NoPayment(1000), empty.add("lays_10").check(price))
        assertEquals(Check.DoesNotAddUp(1000, 5000), empty.copy(payment = ManualPayment.Typed(5000)).add("lays_10").check(price))
        assertEquals(Check.Unknown, empty.add("not_in_catalogue").check(price))
    }

    @Test
    fun clearKeepsThePayment() {
        val d = empty.copy(payment = ManualPayment.Typed(1000)).add("lays_10").clear()
        assertTrue(d.isEmpty)
        assertEquals(ManualPayment.Typed(1000), d.payment)
    }
}
