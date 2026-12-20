package com.teamterra.stockbridge.shop.navigation

import androidx.annotation.StringRes
import com.teamterra.stockbridge.shop.R
import kotlinx.serialization.Serializable

/** Type-safe destinations: every shop screen in design/screens/shop/DESIGN.md, plus settings, catalogue and debug. */
@Serializable data object Home

@Serializable data object Counter

@Serializable data object Requests

@Serializable data object Stock

@Serializable data object Bills

@Serializable data object Manual

@Serializable data object Khata

@Serializable data object Reorder

@Serializable data object Report

/** Who the shop buys from: orders sent, returns and what they sell (p115). */
@Serializable data object Distributors

@Serializable data object Settings

@Serializable data object Catalogue

@Serializable data object Debug

@Serializable data object About

/** One bill in Bills: its detail and its editor (task 21). */
@Serializable data class BillDetail(val saleId: String)

/** One offer from the agent: the stock chit and the answer (task 22). */
@Serializable data class OfferDetail(val requestId: String)

/** Past offers, their answers and drafts (task 22). */
@Serializable data object RecentOffers

/** One item on the shelf: its batches and what Stockbridge is doing about it (task 23). */
@Serializable data class StockItem(val itemId: String)

/** The weekly stock check, for a JanAI Café helper or the owner (task 23). */
@Serializable data object StockCheck

@Serializable data object StockIntake

/** One customer's khata page (task 23). */
@Serializable data class KhataCustomer(val label: String)

/** The driver's count at this shop, for the owner's yes (task 26). */
@Serializable data object Counts

/** One draft's PDF (task 22). */
@Serializable data class DocumentView(val documentId: String)

/**
 * Where a push or a link opens: `stockbridge://shop/{shop}/requests/{id}`, `.../sales/{id}` or `.../deliveries/{stop}` (backend
 * app/realtime/push.py), or `.../stock/expiring` (the daily expiry alert, task 23). The shop is checked against the
 * signed-in login before anything opens.
 */
data class DeepLink(val shopId: String, val kind: Kind, val id: String) {
    enum class Kind { Offer, Bill, Stock, Count }

    companion object {
        fun parse(uri: android.net.Uri?): DeepLink? = uri?.let { parse(it.scheme, it.host, it.pathSegments) }

        fun parse(scheme: String?, host: String?, parts: List<String>): DeepLink? {
            if (scheme != "stockbridge" || host != "shop") return null
            if (parts.size != PARTS || parts.any { it.isBlank() }) return null
            val kind =
                when (parts[1]) {
                    "requests" -> Kind.Offer
                    "sales" -> Kind.Bill
                    "deliveries" -> Kind.Count
                    "stock" -> if (parts[2] == EXPIRING) Kind.Stock else return null
                    else -> return null
                }
            return DeepLink(parts[0], kind, parts[2])
        }

        private const val PARTS = 3
        private const val EXPIRING = "expiring"
    }
}

/** Settings: turn one consent back on, on its full page. [kind] is a ConsentKind name. */
@Serializable data class ConsentAgain(val kind: String)

/** A screen that is still a placeholder: its name, what it is for, and the prompt that builds it. */
data class Placeholder(val route: Any, @StringRes val title: Int, @StringRes val purpose: Int, val prompt: Int)

val ShopPlaceholders: List<Placeholder> =
    listOf(
        Placeholder(Counter, R.string.dest_counter, R.string.purpose_counter, 20),
        Placeholder(Requests, R.string.dest_requests, R.string.purpose_requests, 22),
        Placeholder(Stock, R.string.dest_stock, R.string.purpose_stock, 23),
        Placeholder(Bills, R.string.dest_bills, R.string.purpose_bills, 21),
        Placeholder(Manual, R.string.dest_manual, R.string.purpose_manual, 21),
        Placeholder(Khata, R.string.dest_khata, R.string.purpose_khata, 23),
        Placeholder(Reorder, R.string.dest_reorder, R.string.purpose_reorder, 23),
        Placeholder(Report, R.string.dest_report, R.string.purpose_report, 23)
    )
