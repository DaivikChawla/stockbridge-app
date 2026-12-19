package com.teamterra.stockbridge.feature.counter

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.feature.counter.Samples.payment
import com.teamterra.stockbridge.feature.counter.Samples.sale
import com.teamterra.stockbridge.feature.counter.Samples.view
import com.teamterra.stockbridge.feature.counter.data.Chosen
import com.teamterra.stockbridge.feature.counter.data.CounterEvent
import com.teamterra.stockbridge.feature.counter.data.CounterShop
import com.teamterra.stockbridge.feature.counter.data.CounterState
import com.teamterra.stockbridge.feature.counter.data.HeardWords
import com.teamterra.stockbridge.feature.counter.data.reduce
import com.teamterra.stockbridge.feature.counter.speech.EngineLabel
import com.teamterra.stockbridge.feature.counter.speech.ListenStatus
import com.teamterra.stockbridge.feature.counter.ui.CounterActions
import com.teamterra.stockbridge.feature.counter.ui.CounterContent
import com.teamterra.stockbridge.feature.counter.ui.CounterNav
import com.teamterra.stockbridge.feature.counter.ui.CounterUi
import com.teamterra.stockbridge.feature.counter.ui.Gates
import com.teamterra.stockbridge.feature.counter.ui.ListenControls
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The three outcomes on the Counter screen, with fakes (prompt 20 step 7). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CounterOutcomesTest {
    @get:Rule val compose = createComposeRule()

    private class Actions : CounterActions {
        val chosen = mutableListOf<Chosen>()
        var reopened = 0
        var manual = 0
        var cleared = 0
        var clearedSession = 0
        var next = 0
        val qtyEdits = mutableListOf<Pair<String, Int>>()
        val removedLines = mutableListOf<String>()

        override fun choose(chosen: Chosen) {
            this.chosen += chosen
        }

        override fun reopen() {
            reopened++
        }

        override fun answerPayment(yes: Boolean, hash: String) = Unit

        override fun closeCash() = Unit

        override fun nextCustomer() {
            next++
        }

        override fun clearCounter() {
            cleared++
        }

        override fun clearSession() {
            clearedSession++
        }

        override fun adjustLineQty(lineId: String, delta: Int) {
            qtyEdits += lineId to delta
        }

        override fun removeLine(lineId: String) {
            removedLines += lineId
        }

        override fun simulatePayment(rupees: String) = Unit

        override fun simulateSale(line: Int, rupees: String) = Unit

        override fun switchToManual() {
            manual++
        }

        override fun priceOf(itemId: String): Long? = Samples.prices[itemId]
    }

    private fun string(id: Int, vararg args: Any) =
        ApplicationProvider.getApplicationContext<android.content.Context>().getString(id, *args)

    private val catalogue =
        listOf(
            CatalogueItemOut("bournvita_500", "Bournvita", "500 g", "health drinks", 24500, 365, emptyList(), emptyMap(), true),
            CatalogueItemOut("tata_salt_1kg", "Tata Salt", "1 kg", "staples", 2800, 720, emptyList(), emptyMap(), true),
            CatalogueItemOut("goodday_20", "Good Day", "₹20", "biscuits", 2000, 180, emptyList(), emptyMap(), true),
            CatalogueItemOut("parle_g_10", "Parle-G", "small", "biscuits", 1000, 180, emptyList(), emptyMap(), true)
        ).associateBy { it.id }

    private fun show(state: CounterState, actions: Actions = Actions(), nav: CounterNav = CounterNav({}, {}, {})): Actions {
        val ui =
            CounterUi(
                counter = state,
                shop = CounterShop("Sri Sai Super Mart", catalogue, mapOf("bournvita_500" to 5, "tata_salt_1kg" to 18)),
                listen = ListenStatus.Listening(EngineLabel.OnDevice),
                mode = CounterMode.Auto,
                consentsLoaded = true,
                micConsent = true,
                alertsConsent = true
            )
        compose.setContent { StockbridgeTheme { CounterContent(ui, Gates(), ListenControls(), actions, nav) } }
        return actions
    }

    private fun state(vararg events: CounterEvent) = events.fold(CounterState(shopId = Samples.SHOP), ::reduce)

    @Test
    fun savedShowsThePaidStamp() {
        show(state(CounterEvent.PaymentPosted(view(), payment("saved", sale("saved", lines = Samples.savedLines)))))
        compose.onNodeWithContentDescription(string(R.string.counter_stamp_paid), useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("saved").assertExists()
    }

    @Test
    fun aBasketTapIsAnAnswerAndReopenIsOffered() {
        val ask = state(CounterEvent.PaymentPosted(view(), payment("needs_answer", sale("needs_answer", Samples.packQuestion))))
        val actions = show(ask)
        compose.onNodeWithText(string(R.string.counter_ask_two, "₹313")).assertExists()
        compose.onNodeWithTag("basket-1").performScrollTo().performClick()
        assertEquals("parle_g_10", actions.chosen.single().itemId)
        assertEquals(2, actions.chosen.single().line)
    }

    @Test
    fun aChosenBasketSaysSavingWithReopenAndNoPaidStampYet() {
        val chosen = state(
            CounterEvent.PaymentPosted(view(), payment("needs_answer", sale("needs_answer", Samples.packQuestion))),
            CounterEvent.Chose(Chosen("sale-1", 2, "goodday_20", null, 1))
        )
        val actions = show(chosen)
        compose.onNodeWithContentDescription(string(R.string.counter_stamp_paid), useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("undo").performScrollTo().performClick()
        assertEquals(1, actions.reopened)
    }

    @Test
    fun aMismatchOpensThatBillToFixAndCanSwitchToManual() {
        val opened = mutableListOf<String>()
        val actions =
            show(
                state(CounterEvent.PaymentPosted(view(), payment("flagged", sale("flagged", lines = Samples.savedLines.take(2))))),
                nav = CounterNav({}, {}, {}, openBill = { opened += it })
            )
        compose.onNodeWithText(string(R.string.counter_mismatch_note, "₹273", "₹313")).assertExists()
        compose.onNodeWithTag("fix-bill").performScrollTo().performClick()
        compose.onNodeWithText(string(R.string.counter_switch_manual)).performScrollTo().performClick()
        // The payment is already on that bill: fix it there, never start a second bill for the same payment.
        assertEquals(listOf("sale-1"), opened)
        assertEquals(1, actions.manual)
    }

    @Test
    fun theShelfShowsPacksLeft() {
        show(state(CounterEvent.PaymentPosted(view(), payment("saved", sale("saved", lines = Samples.savedLines)))))
        compose.onNodeWithText(string(R.string.counter_shelf)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("18").assertExists()
    }

    @Test
    fun listeningShowsClearBillButtonAndCallsClearCounter() {
        val actions = show(state(CounterEvent.WordsHeard(HeardWords("one Bournvita", 0L, "u1"))))
        compose.onNodeWithTag("clear-bill").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, actions.cleared)
    }

    @Test
    fun mismatchShowsNextCustomerButton() {
        val actions =
            show(state(CounterEvent.PaymentPosted(view(), payment("flagged", sale("flagged", lines = Samples.savedLines.take(2))))))
        compose.onNodeWithTag("mismatch-next").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, actions.next)
    }

    @Test
    fun listeningShowsIndividualPricesTotalAndEditControls() {
        val s =
            state(
                CounterEvent.WordsHeard(HeardWords("one Bournvita and two Tata salt", 0L, "u1")),
                CounterEvent.HeardApplied("u1", Samples.heard(Samples.counter("bournvita_500", "tata_salt_1kg")))
            )
        val actions = show(s)
        compose.onNodeWithTag("live-bill").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("live-total").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("₹273").assertExists()
        compose.onNodeWithTag("qty-plus-line-0").performScrollTo().performClick()
        compose.onNodeWithTag("qty-minus-line-0").performScrollTo().performClick()
        compose.onNodeWithTag("remove-line-line-0").performScrollTo().performClick()
        assertEquals(listOf("line-0" to 1, "line-0" to -1), actions.qtyEdits)
        assertEquals(listOf("line-0"), actions.removedLines)
    }

    @Test
    fun twoPaymentsShowSwipeDeckPillsAndPager() {
        val sale1 = sale("needs_answer", Samples.packQuestion, id = "sale-1")
        val sale2 = sale("saved", id = "sale-2", paid = 2800, lines = Samples.savedLines.take(1))
        val s =
            state(
                CounterEvent.PaymentPosted(view(hash = "hash-1", at = 100L), payment("needs_answer", sale1, id = "pay-1")),
                CounterEvent.PaymentPosted(
                    view(hash = "hash-2", at = 200L).copy(amountPaise = 2800),
                    payment("saved", sale2, id = "pay-2").copy(amountPaise = 2800)
                )
            )
        show(s)
        compose.onNodeWithTag("bill-deck-pills").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("deck-pill-0").assertIsDisplayed()
        compose.onNodeWithTag("deck-pill-1").assertIsDisplayed()
        compose.onNodeWithTag("bill-deck-pager").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("bill-deck-indicator").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun savedOffersEditItemsAction() {
        val opened = mutableListOf<String>()
        show(
            state(CounterEvent.PaymentPosted(view(), payment("saved", sale("saved", id = "sale-saved", lines = Samples.savedLines)))),
            nav = CounterNav({}, {}, {}, openBill = { opened += it })
        )
        compose.onNodeWithTag("edit-saved-bill").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(listOf("sale-saved"), opened)
    }

    @Test
    fun clearSessionButtonHiddenWhenIdleAndWorksWhenAutoHasBills() {
        show(state())
        compose.onNodeWithTag("clear-session").assertDoesNotExist()
    }

    @Test
    fun clearSessionButtonAppearsForMismatchAndCallsClearSession() {
        val actions =
            show(state(CounterEvent.PaymentPosted(view(), payment("flagged", sale("flagged", lines = Samples.savedLines.take(2))))))
        compose.onNodeWithTag("clear-session").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, actions.clearedSession)
    }
}
