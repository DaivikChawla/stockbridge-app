package com.teamterra.stockbridge.feature.stock

import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.VoiceStockRowOut
import com.teamterra.stockbridge.feature.stock.ui.IntakeIssue
import com.teamterra.stockbridge.feature.stock.ui.VoiceDraftRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Focused tests for multi-row editable voice-note stock intake drafts (p78). */
class StockVoiceDraftTest {
    private val lays = CatalogueItemOut("lays_10", "Lay's", "₹10 pack", "snacks", 1000, 90, emptyList(), emptyMap(), true)
    private val goodday10 = CatalogueItemOut("goodday_10", "Good Day", "₹10 pack", "biscuits", 1000, 180, emptyList(), emptyMap(), true)
    private val goodday20 = CatalogueItemOut("goodday_20", "Good Day", "₹20 pack", "biscuits", 2000, 180, emptyList(), emptyMap(), true)
    private val catalogue = listOf(lays, goodday10, goodday20)

    @Test
    fun casesStayBlockedUntilUnitsPerCaseEnteredThenComputeTotal() {
        val apiRow = VoiceStockRowOut(
            itemId = "lays_10",
            candidates = listOf("lays_10"),
            cases = 2,
            unitsPerCase = null,
            unitKind = "cases",
            mrpPaise = 1000,
            purchaseCostPaise = 800,
            batchCode = "B24",
            expiryOn = "2027-03-15"
        )
        val draft = VoiceDraftRow.fromApi(apiRow, catalogue)
        assertNull(draft.toRequest())
        assertTrue(IntakeIssue.UnitsPerCase in draft.issues())

        val edited = draft.copy(unitsPerCase = "24")
        val req = edited.toRequest()
        assertNotNull(req)
        assertEquals(48, req?.qty)
        assertEquals(800, req?.purchaseCostPaise)
        assertEquals("2027-03-15", req?.expiryOn)
    }

    @Test
    fun partialExpiryHintKeepsRowBlockedUntilOwnerEntersExactDate() {
        val apiRow = VoiceStockRowOut(
            itemId = "lays_10",
            candidates = listOf("lays_10"),
            qty = 12,
            mrpPaise = 1000,
            purchaseCostPaise = 850,
            batchCode = "B9",
            expiryOn = null,
            expiryHint = "2027-03"
        )
        val draft = VoiceDraftRow.fromApi(apiRow, catalogue)
        assertEquals("2027-03", draft.expiryHint)
        assertEquals("", draft.draft.expiry)
        assertNull(draft.toRequest())
        assertTrue(IntakeIssue.Expiry in draft.issues())

        val fixed = draft.copy(draft = draft.draft.copy(expiry = "2027-03-20"))
        assertEquals("2027-03-20", fixed.toRequest()?.expiryOn)
    }

    @Test
    fun ambiguousPackKeepsCandidatesAndBlocksUntilOwnerSelectsPack() {
        val apiRow = VoiceStockRowOut(
            itemId = null,
            candidates = listOf("goodday_10", "goodday_20"),
            qty = 6,
            batchCode = "G1",
            expiryOn = "2027-05-01"
        )
        val draft = VoiceDraftRow.fromApi(apiRow, catalogue)
        assertNull(draft.draft.pack)
        assertEquals(listOf("goodday_10", "goodday_20"), draft.candidates)
        assertNull(draft.toRequest())
        assertTrue(IntakeIssue.Pack in draft.issues())

        val picked = draft.copy(draft = draft.draft.copy(pack = goodday20, mrp = "20", cost = "16.50"))
        val req = picked.toRequest()
        assertNotNull(req)
        assertEquals("goodday_20", req?.itemId)
        assertEquals(2000, req?.mrpPaise)
        assertEquals(1650, req?.purchaseCostPaise)
    }
}
