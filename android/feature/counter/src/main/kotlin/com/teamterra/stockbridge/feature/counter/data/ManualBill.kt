package com.teamterra.stockbridge.feature.counter.data

import com.teamterra.stockbridge.core.model.api.ParsedLineOut
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.feature.counter.upi.UpiApp

/** Where the money for a Manual bill comes from (task 21). Cash is chosen at Save, not held here. */
sealed interface ManualPayment {
    val amountPaise: Long

    /**
     * A payment the server holds, waiting for its bill (Auto heard nothing for it). Save sends [paymentId], so the server
     * ties it to this bill and it never gets a second, Auto bill.
     */
    data class Waiting(val paymentId: String, override val amountPaise: Long, val app: String, val simulated: Boolean) :
        ManualPayment

    /**
     * A late alert the owner said yes to (held while the server couldn't confirm consent). It is **not** on the server:
     * posting it as a payment would let the server match it on arrival against whatever words are in the pool, maybe
     * the next customer's. It goes with this bill only, online only, under the [ticket] it was read under.
     */
    data class Late(override val amountPaise: Long, val app: UpiApp, val hash: String, val postedAtMillis: Long, val ticket: AlertTicket) :
        ManualPayment

    /** The owner typed what the customer paid by UPI. */
    data class Typed(override val amountPaise: Long) : ManualPayment
}

/** One line of the bill being made: an item and how many. */
data class DraftLine(val itemId: String, val qty: Int)

/**
 * The bill being made in Manual mode. Pure: every change is a function here, tested in `ManualBillTest`.
 * [asking]: spoken lines whose pack is unclear, asked one at a time with the shared one-tap chips before they join.
 * [id] keys the bill's idempotency, so a retry after a lost answer never makes a second bill.
 */
data class ManualDraft(
    val id: String,
    val lines: List<DraftLine> = emptyList(),
    val asking: List<ParsedLineOut> = emptyList(),
    val payment: ManualPayment? = null,
    /** The bill's time, fixed at the first Save, so a retry sends the very same request. */
    val stampedAt: Long? = null
) {
    val isEmpty: Boolean get() = lines.isEmpty() && asking.isEmpty()

    fun qtyOf(itemId: String): Int = lines.firstOrNull { it.itemId == itemId }?.qty ?: 0

    /** The items' total, or null if a price is unknown (the catalogue hasn't loaded). */
    fun totalPaise(price: (String) -> Long?): Long? {
        var sum = 0L
        for (line in lines) sum += (price(line.itemId) ?: return null) * line.qty
        return sum
    }

    /** A tap on a tile: one more. */
    fun add(itemId: String, by: Int = 1): ManualDraft {
        if (by <= 0) return this
        val at = lines.indexOfFirst { it.itemId == itemId }
        val next =
            if (at < 0) {
                lines + DraftLine(itemId, by.coerceAtMost(MAX_QTY))
            } else {
                lines.mapIndexed { i, l -> if (i == at) l.copy(qty = (l.qty + by).coerceAtMost(MAX_QTY)) else l }
            }
        return copy(lines = next.take(MAX_LINES))
    }

    /** Long-press on a tile or the stepper's minus: one fewer; the line goes at zero. */
    fun remove(itemId: String): ManualDraft = setQty(itemId, qtyOf(itemId) - 1)

    fun setQty(itemId: String, qty: Int): ManualDraft = when {
        qty <= 0 -> copy(lines = lines.filterNot { it.itemId == itemId })

        lines.any { it.itemId == itemId } -> copy(
            lines = lines.map {
                if (it.itemId ==
                    itemId
                ) {
                    it.copy(qty = qty.coerceAtMost(MAX_QTY))
                } else {
                    it
                }
            }
        )

        else -> add(itemId, qty)
    }

    /** Lines read back from the spoken words: a sure line joins now; an unclear pack waits for the owner's tap. */
    fun addSpoken(parsed: List<ParsedLineOut>): ManualDraft {
        var d = this
        val unclear = mutableListOf<ParsedLineOut>()
        for (line in parsed) {
            val ids = line.candidates.distinct()
            when (ids.size) {
                0 -> Unit
                1 -> d = d.add(ids[0], line.qty)
                else -> unclear += line.copy(candidates = ids)
            }
        }
        return d.copy(asking = d.asking + unclear)
    }

    /** The owner picked [itemId] for the first unclear line. */
    fun answer(itemId: String): ManualDraft {
        val q = asking.firstOrNull() ?: return this
        if (itemId !in q.candidates) return this
        return add(itemId, q.qty).copy(asking = asking.drop(1))
    }

    /** "Leave it out": the unclear line is dropped, never guessed. */
    fun skipAsk(): ManualDraft = copy(asking = asking.drop(1))

    fun clear(): ManualDraft = copy(lines = emptyList(), asking = emptyList())

    /** What the owner sees before Save: the amount paid and whether the items add up to it. */
    fun check(price: (String) -> Long?): Check {
        val total = totalPaise(price)
        val paid = payment?.amountPaise
        return when {
            lines.isEmpty() -> Check.Empty
            asking.isNotEmpty() -> Check.Asking
            total == null -> Check.Unknown
            paid == null -> Check.NoPayment(total)
            paid == total -> Check.AddsUp(total)
            else -> Check.DoesNotAddUp(total, paid)
        }
    }

    sealed interface Check {
        data object Empty : Check

        data object Asking : Check

        data object Unknown : Check

        data class NoPayment(val totalPaise: Long) : Check

        data class AddsUp(val totalPaise: Long) : Check

        data class DoesNotAddUp(val totalPaise: Long, val paidPaise: Long) : Check
    }

    companion object {
        const val MAX_QTY = 50
        const val MAX_LINES = 30
    }
}

/** What saving a Manual bill came to. */
sealed interface ManualSave {
    data class Saved(val sale: SaleOut) : ManualSave

    /** No network: the bill waits in the outbox (never for a late alert, see [NeedsNetwork]). */
    data object Queued : ManualSave

    /** A late alert's bill is sent online only, under its own ticket: the draft stays until the network is back. */
    data object NeedsNetwork : ManualSave

    /** The alert's session or consent is gone: the payment is dropped, the items stay for a typed amount or cash. */
    data object PaymentDropped : ManualSave

    /** Auto billed this payment first (it was still open to words for 30 s): show that bill. */
    data class PaymentTaken(val saleId: String?) : ManualSave

    /** The total changed between what the owner confirmed and the server's prices: show the bill again. */
    data object TotalChanged : ManualSave

    data class Failed(val problem: CounterProblem) : ManualSave
}

/** How the owner closes the bill. */
sealed interface ManualClose {
    /** By UPI, with the bill's [ManualDraft.payment]. */
    data object Upi : ManualClose

    /** Cash at [confirmedPaise], the big number the owner saw; [khataLabel] when the customer takes it on credit. */
    data class Cash(val confirmedPaise: Long, val khataLabel: String? = null) : ManualClose
}
