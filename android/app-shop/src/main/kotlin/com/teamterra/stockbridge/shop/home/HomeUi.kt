package com.teamterra.stockbridge.shop.home

import com.teamterra.stockbridge.feature.bills.BillsUi
import com.teamterra.stockbridge.feature.bills.Load
import com.teamterra.stockbridge.feature.requests.data.InboxLoad
import com.teamterra.stockbridge.feature.requests.ui.InboxUi

/** How one Home card's data is doing. Data already held (from the cache or a last good read) counts as Ready. */
enum class CardLoad { Loading, Ready, Failed }

/** The offers card: how many stock offers wait for the owner's answer. */
data class HomeOffers(val load: CardLoad = CardLoad.Loading, val waiting: Int = 0)

/** The bills card: today's settled bills, their total, and how many need the owner. Same numbers as the Bills tab. */
data class HomeBills(val load: CardLoad = CardLoad.Loading, val count: Int = 0, val totalPaise: Long = 0, val needYou: Int = 0) {
    val empty: Boolean get() = count == 0 && needYou == 0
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
        return HomeOffers(load, inbox.waiting.size)
    }

    fun bills(ui: BillsUi): HomeBills {
        val s = ui.summary
        val load =
            when {
                ui.load == Load.Loading && s.days.isEmpty() -> CardLoad.Loading
                ui.load == Load.Failed && s.days.isEmpty() -> CardLoad.Failed
                else -> CardLoad.Ready
            }
        return HomeBills(load, s.count, s.settledPaise, s.needYou)
    }
}
