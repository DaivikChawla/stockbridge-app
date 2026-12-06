package com.teamterra.stockbridge.feature.books.reorder

import com.teamterra.stockbridge.core.model.api.ReorderLine
import com.teamterra.stockbridge.core.model.api.ReorderOut
import com.teamterra.stockbridge.core.model.api.ReorderSend
import com.teamterra.stockbridge.core.model.api.ReorderSendLine

/**
 * One item in the order: one stepper, whatever its lines. [lines] keep the server's order (take-back first, then
 * fresh), which is how the server fills the quantity when the order is sent.
 */
data class OrderItem(val itemId: String, val name: String, val lines: List<ReorderLine>) {
    val suggested: Int get() = lines.sumOf { it.qty }

    /** Units from stock a nearby shop is returning (never which shop). */
    val takeBack: Int get() = lines.filter { it.source == "take_back" }.sumOf { it.qty }

    val unitPricePaise: Long get() = (lines.lastOrNull()?.unitPricePaise ?: 0).toLong()

    val daysOfCover: Double? get() = lines.firstNotNullOfOrNull { it.daysOfCover }

    /** What [qty] costs, filled as the server fills it: each line up to its size, the rest at the last line's price. */
    fun amountFor(qty: Int): Long {
        var left = qty
        var total = 0L
        lines.forEachIndexed { i, ln ->
            val last = i == lines.lastIndex
            val take = if (last && ln.source == "fresh") left else minOf(left, ln.qty)
            total += take.toLong() * ln.unitPricePaise
            left -= take
        }
        if (left > 0) total += left.toLong() * unitPricePaise
        return total
    }
}

/** The order on screen: the items, the owner's quantities, and the budget left right now. */
data class Order(val items: List<OrderItem>, val qty: Map<String, Int>, val budgetLeftPaise: Long) {
    fun qtyOf(itemId: String): Int = qty[itemId] ?: items.firstOrNull { it.itemId == itemId }?.suggested ?: 0

    val totalPaise: Long get() = items.sumOf { it.amountFor(qtyOf(it.itemId)) }

    val overPaise: Long get() = (totalPaise - budgetLeftPaise).coerceAtLeast(0)

    val leftAfterPaise: Long get() = (budgetLeftPaise - totalPaise).coerceAtLeast(0)

    /** Send is for an order inside the budget; over it, only "Send anyway" after the owner's explicit yes. */
    val canSend: Boolean get() = totalPaise > 0 && overPaise == 0L

    val canSendAnyway: Boolean get() = totalPaise > 0 && overPaise > 0

    fun change(itemId: String, delta: Int): Order = copy(qty = qty + (itemId to (qtyOf(itemId) + delta).coerceIn(0, MAX_QTY)))

    /** Every item with the owner's quantity (0 drops it), and the overage the owner accepted (0 inside the budget). */
    fun body(acceptedOverPaise: Long = 0): ReorderSend =
        ReorderSend(items.map { ReorderSendLine(it.itemId, qtyOf(it.itemId)) }, acceptedOverPaise.toInt())

    companion object {
        /** The server's per-line cap. */
        const val MAX_QTY = 500

        fun of(suggestion: ReorderOut, budgetLeftPaise: Long): Order {
            val items = suggestion.lines.groupBy { it.itemId }.map { (id, lines) -> OrderItem(id, lines.first().name, lines) }
            return Order(items, emptyMap(), budgetLeftPaise)
        }
    }
}
