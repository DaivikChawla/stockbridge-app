package com.teamterra.stockbridge.feature.bills

import com.teamterra.stockbridge.core.data.outbox.OutboxEntity
import com.teamterra.stockbridge.core.data.outbox.OutboxKind
import com.teamterra.stockbridge.core.data.outbox.OutboxState
import com.teamterra.stockbridge.core.model.api.CounterClose
import com.teamterra.stockbridge.core.model.api.ManualSaleIn
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.feature.counter.ui.ShopZone
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

/** Today, Yesterday or This week (the last 7 shop days, today included). */
enum class BillRange { Today, Yesterday, Week }

/** A bill's state in words (always with an icon on screen). */
enum class BillStatus { Saved, NeedsAnswer, Check, Cash, Waiting, CouldNotSend }

/** One row of the list: a bill from the server, or one still in the outbox. */
data class BillRow(
    val id: String,
    val day: LocalDate,
    val at: Instant,
    val itemIds: List<Pair<String, Int>>,
    val amountPaise: Long?,
    val status: BillStatus,
    val source: String,
    val simulated: Boolean,
    val sale: SaleOut? = null,
    /** Set for a bill the server refused for good: it stays on this phone until the owner has seen why. */
    val refused: RefusedBill? = null
)

/** Why a bill made offline was not saved. [paymentUsed]: another bill already has its payment (task 32b). */
data class RefusedBill(val outboxId: Long, val paymentUsed: Boolean)

/** One day of bills: its rows, newest first, and the total of the bills that are settled. */
data class BillDay(val day: LocalDate, val rows: List<BillRow>, val settledPaise: Long, val open: Int)

/** What the list shows for a range: the days, the count and total of settled bills, and how many need the owner. */
data class BillSummary(val days: List<BillDay>, val count: Int, val settledPaise: Long, val needYou: Int)

fun statusOf(sale: SaleOut): BillStatus = when (sale.status) {
    "needs_answer" -> BillStatus.NeedsAnswer
    "flagged" -> BillStatus.Check
    "cash_confirmed" -> BillStatus.Cash
    else -> BillStatus.Saved
}

/** Settled bills count in the totals; a bill that needs an answer or a check is shown but not added up. */
private val SETTLED = setOf(BillStatus.Saved, BillStatus.Cash)

/** Bills only the owner can settle. A refused one counts too: it is not on the server, so nobody else will see it. */
private val NEEDS_OWNER = setOf(BillStatus.NeedsAnswer, BillStatus.Check, BillStatus.CouldNotSend)

fun rowOf(sale: SaleOut): BillRow? {
    val at = parseInstant(sale.clientCreatedAt) ?: return null
    val status = statusOf(sale)
    val amount = sale.paidPaise?.toLong() ?: sale.totalPaise.toLong()
    return BillRow(
        id = sale.id,
        day = at.atZone(ShopZone).toLocalDate(),
        at = at,
        itemIds = sale.lines.groupBy { it.itemId }.map { (id, l) -> id to l.sumOf { it.qty } },
        amountPaise = amount,
        status = status,
        source = sale.paymentSource,
        simulated = sale.paymentSource == "simulated_upi",
        sale = sale
    )
}

/** A Manual bill still on the phone: shown at once as Waiting to send (or Couldn't send, with its items and amount). */
fun rowOf(entry: OutboxEntity): BillRow? {
    if (entry.kind != OutboxKind.Sale || entry.state == OutboxState.Sent) return null
    val body = runCatching { StockbridgeJson.decodeFromString(ManualSaleIn.serializer(), entry.bodyJson) }.getOrNull()
    // An Auto cash close queued offline has another shape: its total is the amount.
    val close = if (body ==
        null
    ) {
        runCatching { StockbridgeJson.decodeFromString(CounterClose.serializer(), entry.bodyJson) }.getOrNull()
    } else {
        null
    }
    val at = body?.clientCreatedAt?.let(::parseInstant) ?: Instant.ofEpochMilli(entry.createdAt)
    return BillRow(
        id = "outbox-${entry.id}",
        day = at.atZone(ShopZone).toLocalDate(),
        at = at,
        itemIds = body?.items.orEmpty().map { it.itemId to it.qty },
        amountPaise = body?.paidPaise?.toLong() ?: body?.confirmedTotalPaise?.toLong() ?: close?.totalPaise?.toLong(),
        status = if (entry.state == OutboxState.Pending) BillStatus.Waiting else BillStatus.CouldNotSend,
        source = body?.paymentSource ?: "cash",
        simulated = body?.paymentSource == "simulated_upi",
        refused = RefusedBill(entry.id, entry.lastErrorCode == "payment_used").takeIf {
            entry.state != OutboxState.Pending &&
                entry.bodyJson.isNotBlank()
        }
    )
}

/** The rows of [range] around [today], grouped by shop day, newest first. Refused bills are always there. */
fun summarize(rows: List<BillRow>, range: BillRange, today: LocalDate): BillSummary {
    val from =
        when (range) {
            BillRange.Today -> today
            BillRange.Yesterday -> today.minusDays(1)
            BillRange.Week -> today.minusDays(WEEK_DAYS - 1)
        }
    val to = if (range == BillRange.Yesterday) today.minusDays(1) else today
    // A refused bill is in every range: the owner is sent here to see it, whenever it was made.
    val kept = rows.filter { it.refused != null || (!it.day.isBefore(from) && !it.day.isAfter(to)) }.sortedByDescending { it.at }
    val days =
        kept.groupBy { it.day }.toSortedMap(compareByDescending { it }).map { (day, r) ->
            BillDay(day, r, r.filter { it.status in SETTLED }.sumOf { it.amountPaise ?: 0 }, r.count { it.status !in SETTLED })
        }
    val settled = kept.filter { it.status in SETTLED }
    return BillSummary(
        days,
        settled.size,
        settled.sumOf { it.amountPaise ?: 0 },
        kept.count { it.status in NEEDS_OWNER }
    )
}

internal fun parseInstant(iso: String): Instant? = runCatching { OffsetDateTime.parse(iso).toInstant() }.getOrNull()

const val WEEK_DAYS = 7L
