package com.teamterra.stockbridge.shop.home

import com.teamterra.stockbridge.feature.bills.BillStatus
import com.teamterra.stockbridge.feature.bills.BillsUi
import com.teamterra.stockbridge.feature.bills.Load
import com.teamterra.stockbridge.feature.requests.data.InboxLoad
import com.teamterra.stockbridge.feature.requests.data.OfferStatus
import com.teamterra.stockbridge.feature.requests.ui.InboxUi

/** How one Home card's data is doing. Data already held (from the cache or a last good read) counts as Ready. */
enum class CardLoad { Loading, Ready, Failed }

/** The offers card: how many stock offers wait for the owner's answer. */
data class HomeOffers(val load: CardLoad = CardLoad.Loading, val waiting: Int = 0, val answered: Int = 0)

/**
 * The bills card: today's settled bills and their total (the same numbers as the Bills tab), how many need the
 * owner, and how many are still waiting to send from this phone.
 */
data class HomeBills(
    val load: CardLoad = CardLoad.Loading,
    val count: Int = 0,
    val totalPaise: Long = 0,
    val needYou: Int = 0,
    val sending: Int = 0
) {
    val empty: Boolean get() = count == 0 && needYou == 0 && sending == 0
}

/** Home's cards, read from the Requests and Bills view models: no new endpoints. */
object HomeCards {
    fun offers(ui: InboxUi): HomeOffers {
        val inbox = ui.inbox
        val load =
            when {
                inbox.load == InboxLoad.Loading && inbox.offers.isEmpty() -> CardLoad.Loading
                inbox.load == InboxLoad.Failed && inbox.offers.isEmpty() -> CardLoad.Failed
                else -> CardLoad.Ready
            }
        val answered = inbox.offers.values.count {
            it.status == OfferStatus.Accepted || it.status == OfferStatus.Partial || it.status == OfferStatus.Declined
        }
        return HomeOffers(load, inbox.waiting.size, answered)
    }

    fun bills(ui: BillsUi): HomeBills {
        val s = ui.summary
        val load =
            when {
                ui.load == Load.Loading && s.days.isEmpty() -> CardLoad.Loading
                ui.load == Load.Failed && s.days.isEmpty() -> CardLoad.Failed
                else -> CardLoad.Ready
            }
        val sending = s.days.sumOf { d -> d.rows.count { it.status == BillStatus.Waiting } }
        return HomeBills(load, s.count, s.settledPaise, s.needYou, sending)
    }
}
