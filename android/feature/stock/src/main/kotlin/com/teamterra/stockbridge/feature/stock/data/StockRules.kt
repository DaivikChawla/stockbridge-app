package com.teamterra.stockbridge.feature.stock.data

import com.teamterra.stockbridge.core.designsystem.component.Fate
import com.teamterra.stockbridge.core.model.api.Policy
import com.teamterra.stockbridge.core.model.api.ShopStockOut
import com.teamterra.stockbridge.core.model.api.StockItemOut
import com.teamterra.stockbridge.core.model.api.StockLotOut

/** The three views of the shelf (DESIGN.md 07). */
enum class StockFilter { All, Expiring, Low }

/** What Stockbridge is doing about one item, in the owner's terms. */
sealed interface Doing {
    /** An offer about this item is waiting for the owner's answer. */
    data class Offer(val requestId: String, val take: Boolean) : Doing

    /** No shop can sell it in time: a claim to the brand is drafted for the accountant. */
    data class Claim(val documentId: String) : Doing

    /** At risk, and the agent will look at it on its next run. */
    data object Watching : Doing

    /** Nothing needs doing. */
    data object Nothing : Doing
}

/** Pure rules for the Stock tab and the daily alert, so they are tested without Android. */
object StockRules {
    /** Days ahead the daily alert looks: stock that will expire or needs a claim within a week. */
    const val ALERT_DAYS = 7

    /** Items for [filter], in the server's order (most urgent first). */
    fun filter(items: List<StockItemOut>, filter: StockFilter): List<StockItemOut> = when (filter) {
        StockFilter.All -> items
        StockFilter.Expiring -> items.filter(::isExpiring)
        StockFilter.Low -> items.filter { it.runningLow || it.onShelf == 0 }
    }

    /** At risk now: a lot will expire here or needs a claim, or it is cutting close. */
    fun isExpiring(item: StockItemOut): Boolean = item.lots.any { fateOf(it.fate) != null && fateOf(it.fate) != Fate.SellsInTime }

    fun fateOf(raw: String?): Fate? = when (raw) {
        "sells_in_time" -> Fate.SellsInTime
        "cutting_close" -> Fate.CuttingClose
        "will_expire" -> Fate.WillExpire
        "claim" -> Fate.Claim
        else -> null
    }

    /** The lot that decides the row's fate and date: the worst fate, then the soonest expiry. */
    fun keyLot(item: StockItemOut): StockLotOut? = item.lots.minWithOrNull(
        compareByDescending<StockLotOut> { rank(fateOf(it.fate)) }.thenBy { it.daysToExpiry }
    )

    fun canOffer(lot: StockLotOut, stock: ShopStockOut): Boolean {
        val minimum = stock.offerMinDays ?: (stock.leadDays + Policy().minSellDays)
        return lot.qty > lot.reservedQty && lot.daysToExpiry > 0 && lot.daysToExpiry >= minimum
    }

    private fun rank(f: Fate?): Int = when (f) {
        Fate.Claim -> 3
        Fate.WillExpire -> 2
        Fate.CuttingClose -> 1
        Fate.SellsInTime -> 0
        null -> -1
    }

    fun doing(item: StockItemOut): Doing = when {
        item.waitingRequestId != null -> Doing.Offer(item.waitingRequestId!!, item.waitingRequestKind == "take")
        item.claimDocumentId != null -> Doing.Claim(item.claimDocumentId!!)
        fateOf(item.fate) == Fate.WillExpire || fateOf(item.fate) == Fate.Claim -> Doing.Watching
        else -> Doing.Nothing
    }

    /** The one card at the top: the most urgent item that has an offer waiting (board shop-stock). */
    fun needsYou(items: List<StockItemOut>): StockItemOut? = items.firstOrNull { it.waitingRequestId != null }

    /**
     * Items for the daily alert: will expire here or need a claim within [ALERT_DAYS] days. A lot with no fate (a new
     * shop with no sales yet, so no pace to judge by) still alerts when it expires within [ALERT_DAYS] days: the
     * date alone is certain (task 24b).
     */
    fun alertItems(items: List<StockItemOut>): List<StockItemOut> = items.filter { item ->
        item.lots.any { lot ->
            val f = fateOf(lot.fate)
            (f == Fate.WillExpire || f == Fate.Claim || f == null) && lot.daysToExpiry <= ALERT_DAYS
        }
    }

    /** "Lasts about N days", rounded down to whole days (never shows more than it has). */
    fun coverDays(item: StockItemOut): Int? = item.daysOfCover?.toInt()

    /** The bar's fill for days of cover, against two weeks (a full bar). */
    fun coverFraction(item: StockItemOut): Float = item.daysOfCover?.let { (it / COVER_FULL_DAYS).toFloat().coerceIn(0f, 1f) } ?: 0f

    /** Difference between what was counted and what the app expected: negative = fewer on the shelf. */
    fun difference(counted: Int, expected: Int): Int = counted - expected

    private const val COVER_FULL_DAYS = 14.0
}
