package com.teamterra.stockbridge.feature.books.khata

import com.teamterra.stockbridge.core.model.api.KhataBook
import com.teamterra.stockbridge.core.model.api.KhataEntryOut
import java.time.Instant
import java.util.Locale

/** One customer who owes the shop, with the day the current due started. */
data class Customer(val label: String, val duePaise: Long, val since: Instant?)

/** One dated line in a customer's ledger. */
data class LedgerLine(val id: String, val at: Instant, val amountPaise: Long, val fromBill: Boolean, val byVoice: Boolean) {
    /** A bill edited down after it went on khata: less owed, but no money came in. */
    val isBillCorrection: Boolean get() = fromBill && amountPaise < 0

    /** Money back from the customer (shown in stamp green with "Paid"). */
    val isPayment: Boolean get() = amountPaise < 0 && !fromBill
}

/** Which way an entry goes: udhar given (the customer owes more) or got paid (owes less). */
enum class Direction { Udhar, Paid }

/** The khata's arithmetic, kept apart from the screen so it is tested on its own. The server's balances are the truth. */
object KhataMath {
    /** Customers who owe something, most first. */
    fun customers(book: KhataBook): List<Customer> = book.balances
        .filter { it.balancePaise > 0 }
        .sortedWith(
            compareByDescending<com.teamterra.stockbridge.core.model.api.KhataBalance> {
                it.balancePaise
            }.thenBy { it.customerLabel }
        )
        .map { Customer(it.customerLabel, it.balancePaise.toLong(), it.since?.let(Instant::parse)) }

    /** Every name in the book, most owed first, for the chips in the new-entry sheet. */
    fun names(book: KhataBook): List<String> = book.balances.sortedWith(
        compareByDescending<com.teamterra.stockbridge.core.model.api.KhataBalance> {
            it.balancePaise
        }.thenBy { it.customerLabel }
    )
        .map { it.customerLabel }
        .distinct()

    fun dueOf(book: KhataBook, label: String): Long = book.balances.firstOrNull { it.customerLabel == label }?.balancePaise?.toLong() ?: 0L

    /** One customer's lines, newest first. */
    fun ledger(entries: List<KhataEntryOut>, label: String): List<LedgerLine> = entries
        .filter { it.customerLabel == label }
        .map { LedgerLine(it.id, Instant.parse(it.notedAt), it.amountPaise.toLong(), it.saleId != null, it.source == "voice") }
        .sortedByDescending { it.at }

    /** "Got paid" opens with the full due; nothing when nothing is due. */
    fun settlePrefill(duePaise: Long): Long = duePaise.coerceAtLeast(0)

    /** The signed amount the server takes: udhar is positive, a payment negative. 0 or less typed: nothing to save. */
    fun signed(paise: Long, direction: Direction): Long? = when {
        paise <= 0 -> null
        direction == Direction.Udhar -> paise
        else -> -paise
    }

    /**
     * Rupees typed by the owner as paise: up to 6 digits of rupees and at most 2 of paise ("120", "28.50"). Null when
     * empty, not a number or zero, so nothing can be saved for ₹0.
     */
    fun typedPaise(text: String): Long? {
        val t = text.trim()
        val m = TYPED.matchEntire(t) ?: return null
        val rupees = m.groupValues[1].toLong()
        val paise = m.groupValues[2].padEnd(2, '0').ifEmpty { "00" }.toLong()
        return (rupees * PAISE + paise).takeIf { it > 0 }
    }

    /** A balance as the owner would type it: "28" for whole rupees, "28.50" otherwise. */
    fun typedOf(paise: Long): String = if (paise % PAISE ==
        0L
    ) {
        (paise / PAISE).toString()
    } else {
        "%d.%02d".format(paise / PAISE, paise % PAISE)
    }

    private val TYPED = Regex("""(\d{1,6})(?:\.(\d{0,2}))?""")

    private const val PAISE = 100L
}
