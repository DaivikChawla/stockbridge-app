package com.teamterra.stockbridge.feature.counter

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.feature.counter.data.ManualDraft
import com.teamterra.stockbridge.feature.counter.data.ManualPayment
import com.teamterra.stockbridge.feature.counter.ui.ManualActions
import com.teamterra.stockbridge.feature.counter.ui.ManualContent
import com.teamterra.stockbridge.feature.counter.ui.ManualStep
import com.teamterra.stockbridge.feature.counter.ui.ManualUi
import com.teamterra.stockbridge.feature.counter.ui.OneTapOption
import com.teamterra.stockbridge.feature.counter.ui.OneTapQuestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Manual mode on screen (task 21): the three-tap sale, cash confirmation with khata, and the one-tap undo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ManualScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun string(id: Int, vararg args: Any) =
        ApplicationProvider.getApplicationContext<android.content.Context>().getString(id, *args)

    private val catalogue =
        listOf(
            CatalogueItemOut("maggi_14", "Maggi", "70 g", "noodles", 1400, 270, emptyList(), emptyMap(), true),
            CatalogueItemOut("lays_10", "Lay's", "₹10", "chips", 1000, 120, emptyList(), emptyMap(), true),
            CatalogueItemOut("tata_salt_1kg", "Tata Salt", "1 kg", "staples", 2800, 720, emptyList(), emptyMap(), true)
        ).associateBy { it.id }

    /** Applies each tap to the draft, like the view model, and counts what would be sent. */
    private class Fake(initial: ManualUi) : ManualActions {
        var ui by mutableStateOf(initial)
        var taps = 0
        var savedUpi = 0
        var cash: Pair<Boolean, String?>? = null

        private fun edit(f: (ManualDraft) -> ManualDraft) {
            ui = ui.copy(draft = f(ui.draft))
        }

        override fun tap(itemId: String) {
            taps++
            edit { it.add(itemId) }
        }

        override fun takeOne(itemId: String) = edit { it.remove(itemId) }

        override fun setQty(itemId: String, qty: Int) = edit { it.setQty(itemId, qty) }

        override fun clear() = edit { it.clear() }

        override fun answer(itemId: String) = edit { it.answer(itemId) }

        override fun skipAsk() = edit { it.skipAsk() }

        override fun undoAnswer() = Unit

        override fun typeAmount(paise: Long) = Unit

        override fun saveUpi() {
            taps++
            savedUpi++
        }

        override fun askCash() {
            ui = ui.copy(step = ManualStep.CashConfirm)
        }

        override fun confirmCash(khataLabel: String?) {
            cash = true to khataLabel
        }

        override fun backToItems() {
            ui = ui.copy(step = ManualStep.Building)
        }

        override fun next() = Unit

        override fun holdStart(hasPermission: Boolean) = Unit

        override fun holdEnd() = Unit
    }

    private fun show(fake: Fake) {
        compose.setContent { StockbridgeTheme { ManualContent(fake.ui, fake, onBack = null, openBill = {}) } }
    }

    @Test
    fun aTwoItemSaleWithThePaymentOnTheCounterIsThreeTaps() {
        val fake =
            Fake(
                ManualUi(
                    draft = ManualDraft(id = "d", payment = ManualPayment.Waiting("pay-1", 2400, "gpay", simulated = false)),
                    tiles = listOf("maggi_14", "lays_10", "tata_salt_1kg"),
                    catalogue = catalogue,
                    micConsent = true
                )
            )
        show(fake)
        compose.onNodeWithTag("tile-maggi_14").performClick()
        compose.onNodeWithTag("tile-lays_10").performClick()
        compose.onNodeWithText(string(R.string.manual_adds_up)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("save").performScrollTo().performClick()
        assertEquals(3, fake.taps)
        assertEquals(1, fake.savedUpi)
        assertEquals(listOf("maggi_14" to 1, "lays_10" to 1), fake.ui.draft.lines.map { it.itemId to it.qty })
    }

    @Test
    fun clearBillIsAButtonBelowTheBillThatEmptiesIt() {
        val fake =
            Fake(
                ManualUi(
                    draft = ManualDraft(id = "d").add("maggi_14", 2).add("lays_10"),
                    tiles = listOf("maggi_14", "lays_10"),
                    catalogue = catalogue
                )
            )
        show(fake)
        compose.onNodeWithTag("clear-bill").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(string(R.string.manual_clear)).performScrollTo().performClick()
        assertTrue(fake.ui.draft.lines.isEmpty())
        compose.onNodeWithTag("clear-bill").assertDoesNotExist()
    }

    @Test
    fun clearBillIsOffWhileTheBillIsBeingSaved() {
        val fake =
            Fake(
                ManualUi(
                    draft = ManualDraft(id = "d").add("maggi_14"),
                    tiles = listOf("maggi_14"),
                    catalogue = catalogue,
                    step = ManualStep.Saving
                )
            )
        show(fake)
        compose.onNodeWithTag("clear-bill").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun cashShowsTheBigTotalAndConfirmsItOrPutsItOnKhata() {
        val fake =
            Fake(ManualUi(draft = ManualDraft(id = "d").add("tata_salt_1kg"), tiles = listOf("tata_salt_1kg"), catalogue = catalogue))
        show(fake)
        compose.onNodeWithTag("cash").performScrollTo().performClick()
        compose.onNodeWithText(string(R.string.cash_title)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.cash_yes, formatRupees(2800))).performScrollTo().performClick()
        assertEquals(true to null, fake.cash)
        fake.cash = null
        compose.onNodeWithTag("cash-khata").performScrollTo().performClick()
        compose.onNodeWithTag("khata-name").performTextInput("Ramesh")
        compose.onNodeWithTag("khata-save").performScrollTo().performClick()
        assertEquals(true to "Ramesh", fake.cash)
    }

    @Test
    fun theOneTapAnswerCanBeUndoneWhileTheWindowRuns() {
        var chosen by mutableStateOf<String?>(null)
        var undone = 0
        compose.setContent {
            StockbridgeTheme {
                OneTapQuestion(
                    question = "Surf ₹10 or ₹20?",
                    options = listOf(OneTapOption("surf_10", "Surf Excel", 1000), OneTapOption("surf_20", "Surf Excel", 2000)),
                    chosen = chosen,
                    onPick = { chosen = it },
                    onUndo = {
                        undone++
                        chosen = null
                    }
                )
            }
        }
        compose.onNodeWithTag("option-surf_20").performClick()
        assertEquals("surf_20", chosen)
        compose.onNodeWithTag("undo", useUnmergedTree = true).performClick()
        assertEquals(1, undone)
        assertNull(chosen)
    }
}
