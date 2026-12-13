package com.teamterra.stockbridge.shop.home

import com.teamterra.stockbridge.feature.bills.BillDay
import com.teamterra.stockbridge.feature.bills.BillRow
import com.teamterra.stockbridge.feature.bills.BillStatus
import com.teamterra.stockbridge.feature.bills.BillSummary
import com.teamterra.stockbridge.feature.bills.BillsUi
import com.teamterra.stockbridge.feature.bills.Load
import com.teamterra.stockbridge.feature.requests.data.InboxLoad
import com.teamterra.stockbridge.feature.requests.data.InboxState
import com.teamterra.stockbridge.feature.requests.data.Offer
import com.teamterra.stockbridge.feature.requests.data.OfferKind
import com.teamterra.stockbridge.feature.requests.data.OfferStatus
import com.teamterra.stockbridge.feature.requests.ui.InboxUi
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeCardsTest {
    private fun offer(id: String, status: OfferStatus = OfferStatus.Waiting) = Offer(
        id = id,
        shopId = "shop-1",
        kind = OfferKind.TakeClearance,
        qty = 6,
        item = "Horlicks 500 g",
        itemId = null,
        batch = "B2611",
        expiryOn = null,
        vanOn = null,
        unitPricePaise = 24_500,
        status = status
    )

    private fun inbox(load: InboxLoad, vararg offers: Offer) = InboxUi(InboxState(load = load, offers = offers.associateBy { it.id }))

    @Test
    fun offersCountOnlyThoseWaitingForAnAnswer() {
        val ui = inbox(InboxLoad.Ready, offer("r1"), offer("r2"), offer("r3", OfferStatus.Accepted))
        assertEquals(HomeOffers(CardLoad.Ready, waiting = 2, answered = 1), HomeCards.offers(ui))
    }

    @Test
    fun offersLoadingAndFailedOnlyWithNothingHeld() {
        assertEquals(CardLoad.Loading, HomeCards.offers(inbox(InboxLoad.Loading)).load)
        assertEquals(CardLoad.Failed, HomeCards.offers(inbox(InboxLoad.Failed)).load)
        // A failed refresh over a cached list still shows the cached count.
        assertEquals(HomeOffers(CardLoad.Ready, waiting = 1), HomeCards.offers(inbox(InboxLoad.Failed, offer("r1"))))
    }

    @Test
    fun billsUseTheSameNumbersAsTheBillsTab() {
        val today = LocalDate.of(2026, 12, 12)
        val summary = BillSummary(listOf(BillDay(today, emptyList(), 186_000, 1)), count = 14, settledPaise = 186_000, needYou = 1)
        val home = HomeCards.bills(BillsUi(load = Load.Ready, summary = summary, today = today))
        assertEquals(HomeBills(CardLoad.Ready, count = 14, totalPaise = 186_000, needYou = 1), home)
    }

    @Test
    fun aBillStillSendingIsNotAnEmptyDay() {
        val today = LocalDate.of(2026, 12, 12)
        val queued = BillRow("q1", today, Instant.parse("2026-12-12T05:00:00Z"), emptyList(), 4_500, BillStatus.Waiting, "upi", false)
        val summary = BillSummary(listOf(BillDay(today, listOf(queued), 0, 1)), count = 0, settledPaise = 0, needYou = 0)
        val home = HomeCards.bills(BillsUi(load = Load.Ready, summary = summary, today = today))
        assertEquals(1, home.sending)
        assertFalse(home.empty)
    }

    @Test
    fun billsEmptyLoadingAndFailed() {
        assertTrue(HomeCards.bills(BillsUi(load = Load.Ready)).empty)
        assertEquals(CardLoad.Loading, HomeCards.bills(BillsUi(load = Load.Loading)).load)
        assertEquals(CardLoad.Failed, HomeCards.bills(BillsUi(load = Load.Failed)).load)
    }
}
