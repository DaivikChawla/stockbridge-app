package com.teamterra.stockbridge.feature.stock

import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.feature.stock.ui.IntakeDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StockIntakeDraftTest {
    private val pack = CatalogueItemOut("lays_10", "Lay's", "₹10 pack", "snacks", 1000, 90, emptyList(), emptyMap(), true)
    private val draft = IntakeDraft(pack, "12", "10.00", "7.90", " B24 ", "2027-03-01")

    @Test
    fun reviewUsesEditedQuantityAndExactPaise() {
        val before = requireNotNull(draft.request())
        val edited = requireNotNull(draft.copy(qty = "14", cost = "8.20").request())
        assertEquals(12, before.qty)
        assertEquals(790, before.purchaseCostPaise)
        assertEquals(14, edited.qty)
        assertEquals(820, edited.purchaseCostPaise)
        assertEquals("B24", edited.batchCode)
    }

    @Test
    fun invalidDraftCannotReachConfirmation() {
        assertNull(draft.copy(mrp = "20").request())
        assertNull(draft.copy(qty = "0").request())
        assertNull(draft.copy(cost = "7.901").request())
        assertNull(draft.copy(expiry = "2027-02-29").request())
    }
}
