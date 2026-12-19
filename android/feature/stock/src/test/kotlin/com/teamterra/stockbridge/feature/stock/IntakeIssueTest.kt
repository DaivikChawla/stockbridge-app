package com.teamterra.stockbridge.feature.stock

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.Problem
import com.teamterra.stockbridge.core.model.api.VoiceStockRowOut
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.feature.stock.ui.BillPhotoDraftRow
import com.teamterra.stockbridge.feature.stock.ui.IntakeDraft
import com.teamterra.stockbridge.feature.stock.ui.IntakeError
import com.teamterra.stockbridge.feature.stock.ui.IntakeIssue
import com.teamterra.stockbridge.feature.stock.ui.VoiceDraftRow
import com.teamterra.stockbridge.feature.stock.ui.intakeErrorFor
import com.teamterra.stockbridge.feature.stock.ui.intakeIssueText
import com.teamterra.stockbridge.feature.stock.ui.moneyPaise
import com.teamterra.stockbridge.feature.stock.ui.mrp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** p86: a stock row says in plain words what is wrong with each field, never an API field name like mrp_paise. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class IntakeIssueTest {
    @get:Rule val compose = createComposeRule()

    private val bread = CatalogueItemOut("bread_400", "Bread", "400 g", "bakery", 4000, 3, emptyList(), emptyMap(), true)

    @Test
    fun aWrongPrintedMrpIsAMismatchNotAMissingField() {
        val row = VoiceDraftRow.fromApi(
            VoiceStockRowOut(
                itemId = "bread_400",
                qty = 4,
                mrpPaise = 2200,
                purchaseCostPaise = 2000,
                batchCode = "123",
                expiryOn = "2026-12-25"
            ),
            listOf(bread)
        )
        assertEquals(listOf<IntakeIssue>(IntakeIssue.MrpMismatch(2200, bread)), row.issues())
    }

    @Test
    fun anMrpTheNoteDidNotSayIsFilledFromThePack() {
        val voice = VoiceDraftRow.fromApi(
            VoiceStockRowOut(itemId = "bread_400", qty = 4, purchaseCostPaise = 3200, batchCode = "B1", expiryOn = "2026-12-25"),
            listOf(bread)
        )
        assertEquals("40", voice.draft.mrp)
        assertNotNull(voice.toRequest())
        assertTrue(voice.issues().isEmpty())
    }

    @Test
    fun billAndTypedRowsUseTheSameChecks() {
        val bill = BillPhotoDraftRow(pack = bread, receivedQty = "4", mrp = "22", grossCost = "20", batch = "B1", expiry = "2026-12-25")
        assertEquals(IntakeIssue.MrpMismatch(2200, bread), bill.issues(duplicateInvoice = false, duplicateReviewed = false).mrp())
        val typed = IntakeDraft(bread, "4", "", "", " ", "25/12/2026")
        assertEquals(
            listOf(IntakeIssue.MrpMissing, IntakeIssue.Cost, IntakeIssue.Batch, IntakeIssue.Expiry),
            typed.issues()
        )
    }

    @Test
    fun theMismatchReadsAsAPlainSentence() {
        compose.setContent { StockbridgeTheme { Text(intakeIssueText(IntakeIssue.MrpMismatch(2200, bread))) } }
        compose.onNodeWithText("doesn't match Bread 400 g", substring = true).assertExists()
        compose.onNodeWithText("pick the right pack size", substring = true).assertExists()
        compose.onNodeWithText("mrp_paise", substring = true).assertDoesNotExist()
    }

    @Test
    fun everyProblemHasItsOwnSentence() {
        val all = listOf(
            IntakeIssue.DuplicateReview, IntakeIssue.Pack, IntakeIssue.UnitsPerCase, IntakeIssue.Qty, IntakeIssue.MrpMissing,
            IntakeIssue.MrpMismatch(2200, bread), IntakeIssue.Cost, IntakeIssue.Batch, IntakeIssue.Expiry
        )
        val texts = mutableListOf<String>()
        compose.setContent { StockbridgeTheme { all.forEach { texts += intakeIssueText(it) } } }
        compose.waitForIdle()
        assertEquals(all.size, texts.toSet().size)
        assertTrue(texts.none { it.contains('_') })
    }

    @Test
    fun onlyValidThousandsGroupsCanContainCommas() {
        assertEquals(120000, moneyPaise("1,200"))
        assertEquals(12000000, moneyPaise("1,20,000"))
        assertEquals(1200050, moneyPaise("12,000.50"))
        assertEquals(820, moneyPaise("8.20"))
        assertNull(moneyPaise("8,20"))
        assertNull(moneyPaise("1,00"))
        assertEquals(4000, moneyPaise(" 40 "))
        assertNull(moneyPaise("1,2345"))
        assertNull(moneyPaise("forty"))
    }

    @Test
    fun aRefusedSendLeavesTheRowEditableAndOnlyAMaybeSentOneLocksIt() {
        fun http(status: Int, code: String? = null) = ApiError.Http(status, code?.let { Problem(title = it, status = status, code = it) })
        assertEquals(IntakeError.Fields, intakeErrorFor(http(422, "validation_error")))
        assertEquals(IntakeError.Fields, intakeErrorFor(http(403)))
        assertEquals(IntakeError.Fields, intakeErrorFor(ApiError.Unauthorized(null)))
        assertEquals(IntakeError.Fields, intakeErrorFor(http(404)))
        assertEquals(IntakeError.Changed, intakeErrorFor(http(409, "route_changed")))
        assertEquals(IntakeError.Changed, intakeErrorFor(http(409, "conflict")))
        assertEquals(IntakeError.Pack, intakeErrorFor(http(422, "intake_mrp_mismatch")))
        assertEquals(IntakeError.Retry, intakeErrorFor(http(503)))
        assertEquals(IntakeError.Retry, intakeErrorFor(http(409, "idempotency_in_progress")))
        assertEquals(IntakeError.Retry, intakeErrorFor(ApiError.Timeout))
    }
}
