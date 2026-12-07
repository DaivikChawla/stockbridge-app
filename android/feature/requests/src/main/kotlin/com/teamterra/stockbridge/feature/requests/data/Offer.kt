package com.teamterra.stockbridge.feature.requests.data

import com.teamterra.stockbridge.core.model.api.RequestOut
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** What the agent asks this shop to do. */
enum class OfferKind {
    /** Give back to the distributor for a credit note (`request.give.take_back`). */
    Return,

    /** Sell to a nearby shop at a clearance price (`request.give.clearance`). */
    SellClearance,

    /** Take stock from the distributor at the usual price (`request.take.take_back`). */
    Take,

    /** Take stock from a nearby shop at a clearance price (`request.take.clearance`). */
    TakeClearance,

    /**
     * A failed stop's new van day for a move both owners already agreed (`request.reschedule`, ADR-030). Yes or No
     * only: no money, no partial answer. The van day changes only after both owners say yes.
     */
    Reschedule;

    val gives: Boolean get() = this == Return || this == SellClearance

    /** An offer of stock and money (everything but a reschedule question). */
    val isOffer: Boolean get() = this != Reschedule

    companion object {
        fun of(kind: String, messageKey: String): OfferKind {
            val clearance = messageKey.endsWith(".clearance")
            return when {
                kind == "reschedule" -> Reschedule
                kind == "give" && clearance -> SellClearance
                kind == "give" -> Return
                clearance -> TakeClearance
                else -> Take
            }
        }
    }
}

/** Where an offer stands, as the owner reads it. */
enum class OfferStatus { Waiting, Accepted, Partial, Declined, Expired, Withdrawn }

/** The owner's optional reason for a No (the server's `DeclineReason`). */
enum class DeclineReason(val wire: String) {
    NoSpace("no_space"),
    NotSelling("not_selling"),
    Price("price"),
    HaveEnough("have_enough");

    companion object {
        fun of(wire: String?): DeclineReason? = entries.firstOrNull { it.wire == wire }
    }
}

/**
 * One offer as the shop's screens show it. Built from a **whitelist** of the request's params: a receiving shop's
 * offer can only ever hold its own numbers (its weekly sales, its price), never the giving shop's name or sales,
 * whatever else the server sends ([OfferRules.fromRequest]).
 */
data class Offer(
    val id: String,
    val shopId: String,
    val kind: OfferKind,
    val qty: Int,
    val item: String,
    val itemId: String?,
    val batch: String?,
    val expiryOn: LocalDate?,
    val vanOn: LocalDate?,
    val unitPricePaise: Long,
    /** A reschedule question: the van day the move missed. */
    val fromOn: LocalDate? = null,
    /** Clearance to a receiver: what the distributor would charge, for "₹10 each instead of ₹17". */
    val distributorPricePaise: Long? = null,
    /** A return: the credit note for all [qty]. */
    val creditPaise: Long? = null,
    /** This shop's own selling rate, for a receiver. */
    val weeklySales: Int? = null,
    /** The agent cut this offer down after another shop's answer ("now 4, not 7"). */
    val reduced: Boolean = false,
    val status: OfferStatus = OfferStatus.Waiting,
    val acceptedQty: Int? = null,
    val declineReason: DeclineReason? = null,
    val simulated: Boolean = false,
    val documentIds: List<String> = emptyList(),
    val expiresAt: Instant? = null,
    val createdAt: Instant? = null,
    val version: Int = 1
) {
    /** Money for [n] packs: the credit note for a return, what the shop pays for a take, what it gets for a sale. */
    fun moneyFor(n: Int): Long = when (kind) {
        OfferKind.Return -> creditPaise?.let { if (qty > 0) it * n / qty else 0 } ?: 0
        OfferKind.Reschedule -> 0
        else -> unitPricePaise * n
    }

    /** The answer's deadline has passed (task 24): Approve is not offered, whatever the cached status says. */
    fun pastDeadline(now: Instant = Instant.now()): Boolean = expiresAt?.let { !now.isBefore(it) } == true

    /** Packs this shop will sell before the expiry at its own pace (a receiver only), or null when not known. */
    fun sellsBeforeExpiry(today: LocalDate): Int? {
        val rate = weeklySales ?: return null
        val until = expiryOn ?: return null
        val days = java.time.temporal.ChronoUnit.DAYS.between(today, until).coerceAtLeast(0)
        return (rate * days / DAYS_PER_WEEK).toInt()
    }

    private companion object {
        const val DAYS_PER_WEEK = 7L
    }
}

object OfferRules {
    /** The only params an offer reads. Anything else (a stray giver field) is ignored. */
    val SHOWN_PARAMS =
        setOf(
            "qty",
            "item",
            "batch",
            "expiry_on",
            "van_on",
            "unit_price_paise",
            "distributor_price_paise",
            "credit_paise",
            "weekly_sales",
            "item_id",
            "reduced",
            "from_on"
        )

    /** Params a receiving shop's offer may use: never a credit note (that is the giver's). */
    private val TAKE_ONLY = SHOWN_PARAMS - "credit_paise"

    fun fromRequest(r: RequestOut): Offer {
        val kind = OfferKind.of(r.kind, r.messageKey)
        val allowed = if (kind.gives) SHOWN_PARAMS else TAKE_ONLY
        val p = r.messageParams.filterKeys { it in allowed }
        return Offer(
            id = r.id,
            shopId = r.shopId,
            kind = kind,
            qty = r.qty,
            item = p.text("item") ?: "",
            itemId = p.text("item_id"),
            batch = p.text("batch"),
            expiryOn = p.text("expiry_on")?.let(::dateOrNull),
            vanOn = p.text("van_on")?.let(::dateOrNull),
            fromOn = if (kind == OfferKind.Reschedule) p.text("from_on")?.let(::dateOrNull) else null,
            unitPricePaise = r.unitPricePaise.toLong(),
            distributorPricePaise = if (kind == OfferKind.TakeClearance) p.long("distributor_price_paise") else null,
            creditPaise = if (kind == OfferKind.Return) p.long("credit_paise") else null,
            weeklySales = if (kind.gives || !kind.isOffer) null else p.long("weekly_sales")?.toInt(),
            reduced = p.bool("reduced") == true,
            status = statusOf(r.status),
            acceptedQty = r.acceptedQty,
            declineReason = DeclineReason.of(r.declineReason),
            simulated = r.simulated,
            documentIds = r.documentIds.orEmpty(),
            expiresAt = instantOrNull(r.expiresAt),
            createdAt = instantOrNull(r.createdAt),
            version = r.version
        )
    }

    fun statusOf(status: String): OfferStatus = when (status) {
        "pending" -> OfferStatus.Waiting
        "accepted" -> OfferStatus.Accepted
        "partial" -> OfferStatus.Partial
        "declined" -> OfferStatus.Declined
        "expired" -> OfferStatus.Expired
        else -> OfferStatus.Withdrawn
    }

    private fun Map<String, kotlinx.serialization.json.JsonElement>.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull

    private fun Map<String, kotlinx.serialization.json.JsonElement>.long(k: String) =
        (this[k] as? JsonPrimitive)?.let { it.longOrNull ?: it.intOrNull?.toLong() }

    private fun Map<String, kotlinx.serialization.json.JsonElement>.bool(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull

    private fun dateOrNull(s: String): LocalDate? = runCatching { LocalDate.parse(s.take(DATE_CHARS)) }.getOrNull()

    private fun instantOrNull(s: String?): Instant? = s?.let { runCatching { Instant.parse(it) }.getOrNull() }

    private const val DATE_CHARS = 10
}
