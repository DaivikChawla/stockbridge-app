package com.teamterra.stockbridge.feature.stock

import com.teamterra.stockbridge.core.model.api.BillPhotoRowOut
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.feature.stock.ui.BillPhotoDraftRow
import com.teamterra.stockbridge.feature.stock.ui.IntakeIssue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Focused tests for purchase bill photo drafts (p79). */
class StockBillPhotoDraftTest {
    private val lays = CatalogueItemOut("lays_10", "Lay's", "₹10 pack", "snacks", 1000, 90, emptyList(), emptyMap(), true)
    private val maggi = CatalogueItemOut("maggi_14", "Maggi", "70 g", "noodles", 1400, 180, emptyList(), emptyMap(), true)
    private val catalogue = listOf(lays, maggi)

    @Test
    fun orderedQtyRemainsBlockedUntilOwnerConfirmsReceivedAndNetCostReflectsDiscount() {
        val apiRow = BillPhotoRowOut(
            itemId = "lays_10",
            candidates = listOf("lays_10"),
            orderedQty = 24,
            mrpPaise = 1000,
            purchaseCostPaise = 800,
            discountPct = 5.0,
            batchCode = "B24",
            expiryOn = "2027-03-15"
        )
        val draft = BillPhotoDraftRow.fromApi(apiRow, catalogue)
        assertEquals("24", draft.orderedQty)
        assertEquals("", draft.receivedQty)
        assertEquals(760, draft.netCostPaise())
        assertNull(draft.toRequest(duplicateInvoice = false, duplicateReviewed = false))
        assertTrue(IntakeIssue.Qty in draft.issues(duplicateInvoice = false, duplicateReviewed = false))

        val confirmed = draft.copy(receivedQty = "22")
        val req = confirmed.toRequest(duplicateInvoice = false, duplicateReviewed = false)
        assertNotNull(req)
        assertEquals(22, req?.qty)
        assertEquals(1000, req?.mrpPaise)
        assertEquals(760, req?.purchaseCostPaise)
    }

    @Test
    fun duplicateInvoiceBlocksConfirmationUntilExplicitlyReviewed() {
        val ready = BillPhotoDraftRow(
            candidates = listOf("maggi_14"),
            pack = maggi,
            orderedQty = "12",
            receivedQty = "12",
            mrp = "14",
            grossCost = "12",
            discountRs = "1",
            batch = "M09",
            expiry = "2027-04-20"
        )
        assertNull(ready.toRequest(duplicateInvoice = true, duplicateReviewed = false))
        assertTrue(IntakeIssue.DuplicateReview in ready.issues(duplicateInvoice = true, duplicateReviewed = false))
        assertNotNull(ready.toRequest(duplicateInvoice = true, duplicateReviewed = true))
        assertEquals(1100, ready.toRequest(duplicateInvoice = true, duplicateReviewed = true)?.purchaseCostPaise)
    }

    @Test
    fun partialExpiryHintNeverInfersADate() {
        val apiRow = BillPhotoRowOut(
            itemId = "maggi_14",
            candidates = listOf("maggi_14"),
            orderedQty = 12,
            mrpPaise = 1400,
            purchaseCostPaise = 1100,
            batchCode = "M09",
            expiryOn = null,
            expiryHint = "2027-04"
        )
        val draft = BillPhotoDraftRow.fromApi(apiRow, catalogue)
        assertEquals("2027-04", draft.expiryHint)
        assertEquals("", draft.expiry)
        assertTrue(IntakeIssue.Expiry in draft.issues(duplicateInvoice = false, duplicateReviewed = false))
    }
}
