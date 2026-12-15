package com.teamterra.stockbridge.feature.counter.data

import com.teamterra.stockbridge.core.model.api.CounterOut
import com.teamterra.stockbridge.core.model.api.HeardOut
import com.teamterra.stockbridge.core.model.api.PaymentOut
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.feature.counter.upi.UpiApp

/** One final result from the speech engine. Kept in memory only, for at most [CounterRules.POOL_MS]. */
data class HeardWords(val text: String, val atMillis: Long, val utteranceId: String, val delivery: Delivery = Delivery.InFlight) {
    val sent: Boolean get() = delivery == Delivery.Sent
}

/**
 * Where one final result is. Only [NotDelivered] words (the request never reached the server) may be paired with a
 * payment on the phone; [InFlight] and [Uncertain] (a timeout: it may have landed) never are, so speech the server
 * already holds is never billed twice. [Paired] words are on a queued bill already.
 */
enum class Delivery { InFlight, Sent, NotDelivered, Uncertain, Paired }

/** A UPI payment as the counter shows it. [paymentId] is null while it is held on the phone (offline). */
data class PaymentView(
    val amountPaise: Long,
    val app: String,
    val simulated: Boolean,
    val atMillis: Long,
    val hash: String,
    val paymentId: String? = null
)

/**
 * A credit the owner confirms first: from an app whose alert shape is not yet checked on a device, or one held unread
 * while the server couldn't confirm consent ([late]). [ticket] is the session it was read under; the Yes acts under it
 * only. A late one's Yes hands it to Manual instead of posting it (task 21): the server would match it on arrival. An
 * alert still unanswered once the next customer has paid or spoken is late too (task 32b, see [overtook]).
 */
data class UnverifiedPayment(
    val amountPaise: Long,
    val app: UpiApp,
    val postedAtMillis: Long,
    val hash: String,
    val ticket: AlertTicket? = null,
    val late: Boolean = false
)

/**
 * A bill made on the phone with no network: words and payment paired here, sent by the outbox later. [createdAt] is
 * the bill's `client_created_at`, so the sale the server makes from it can be told apart from any other.
 */
data class QueuedSale(val amountPaise: Long?, val words: String, val cash: Boolean, val createdAt: String = "")

/** The owner's tap on a basket, held for the undo window before it is sent. */
data class Chosen(
    val saleId: String,
    val line: Int?,
    val itemId: String?,
    val confirm: Boolean?,
    val atMillis: Long,
    /** The bill's version when the question was shown: a newer question is never answered by this tap. */
    val version: Int? = null
)

/**
 * Why the counter can't do its job right now, in the terms the screen needs. [AlertUnchecked]: a payment alert came but
 * the server could not confirm the owner's consent in time, so it was not read; the owner adds that bill in Manual.
 */
enum class CounterProblem { ConsentOff, SignedOut, NotAllowed, ServerError, PaymentUsed, AlertUnchecked, LateDropped }

/** What the counter is showing: one main job at a time. */
sealed interface Outcome {
    /** Nothing heard and nothing paid. */
    data object Idle : Outcome

    /** Words heard, no payment yet. */
    data object Listening : Outcome

    /** The bill is saved (UPI matched, an answer, or cash). */
    data class Saved(val sale: SaleOut) : Outcome

    /** One tap decides. */
    data class Ask(val sale: SaleOut, val question: Question) : Outcome

    /** Heard and paid don't add up; the owner fixes it in Bills. */
    data class Mismatch(val sale: SaleOut) : Outcome

    /** Paid, nothing heard yet: words in the next 30 s still close it. */
    data class WaitingForWords(val payment: PaymentView) : Outcome

    /** Paid, and 30 s passed with no words: Manual, with this payment. */
    data class NothingHeard(val payment: PaymentView) : Outcome

    /** A payment from an app whose alert shape is not yet verified: Yes or No. */
    data class ConfirmPayment(val payment: UnverifiedPayment) : Outcome

    /** No network: the bill waits in the outbox. */
    data class Queued(val sale: QueuedSale) : Outcome
}

/** One payment/bill kept in the Auto counter swipe deck (newest first) so arriving payments never hide earlier ones. */
data class CounterCard(
    val id: String,
    val payment: PaymentView? = null,
    val sale: SaleOut? = null,
    val queued: QueuedSale? = null,
    val waitingExpired: Boolean = false
) {
    val outcome: Outcome
        get() {
            val s = sale
            val q = s?.question?.let(::parseQuestion)
            return when {
                queued != null -> Outcome.Queued(queued)
                s != null && s.status == CounterState.STATUS_ASK && q != null -> Outcome.Ask(s, q)
                s != null && s.status == CounterState.STATUS_FLAGGED -> Outcome.Mismatch(s)
                s != null -> Outcome.Saved(s)
                payment != null && waitingExpired -> Outcome.NothingHeard(payment)
                payment != null -> Outcome.WaitingForWords(payment)
                else -> Outcome.Idle
            }
        }
}

/** The counter's state. The server decides every bill; the phone only shows it and pairs words with a payment offline. */
data class CounterState(
    val shopId: String? = null,
    /** The login this counter belongs to (ADR-035): a new sign-in starts a fresh counter (task 24b). */
    val loginId: String? = null,
    val words: List<HeardWords> = emptyList(),
    val partial: String? = null,
    val counter: CounterOut? = null,
    val payment: PaymentView? = null,
    val sale: SaleOut? = null,
    val waitingExpired: Boolean = false,
    /** Alerts waiting for the owner's Yes or No, oldest first: only an answer or a new login removes one (task 32b). */
    val toConfirm: List<UnverifiedPayment> = emptyList(),
    val queued: QueuedSale? = null,
    val chosen: Chosen? = null,
    val problem: CounterProblem? = null,
    /** The demo's Simulated sale waiting for its answer; only that answer may be shown. */
    val simulation: String? = null,
    /**
     * Payments waiting for their items in Manual, oldest first (task 21, 32b): late alerts the owner said yes to, and
     * payments held offline that heard nothing. Shown as their own card beside the bill, never in place of it. Each
     * stays until Manual saves it, the owner drops it (and is told), or another login signs in.
     */
    val handoffs: List<ManualPayment.Late> = emptyList(),
    /** The one Manual draft the first of [handoffs] is bound to, once a draft took it; no other draft ever gets it. */
    val handoffDraft: String? = null,
    /**
     * Counter lines a cash close has claimed and not yet released (task 24, #63): a counter read that started before
     * the close can't bring them back, so a second cash tap has nothing to close.
     */
    val claimed: Set<String> = emptySet(),
    /** Lines explicitly cleared by the owner's Clear bill tap: never restored by a stale counter read or BasketReleased. */
    val cleared: Set<String> = emptySet(),
    /** Recent/previous payment cards in this shift (newest first), browsable in the swipe deck without losing older bills. */
    val recentCards: List<CounterCard> = emptyList(),
    /** Owner's live +/- quantity tweaks on open counter lines before billing, keyed by CounterLineOut.id. */
    val qtyOverrides: Map<String, Int> = emptyMap()
) {
    /** Earlier payment/bill cards not currently duplicating the live slot, newest first. */
    val deckCards: List<CounterCard>
        get() {
            val activeSaleId = sale?.id
            val activeHash = payment?.hash
            val activeQueued = queued?.createdAt
            return recentCards.filterNot { c ->
                (activeSaleId != null && c.sale?.id == activeSaleId) ||
                    (activeHash != null && c.payment?.hash == activeHash) ||
                    (activeQueued != null && c.queued?.createdAt == activeQueued)
            }
        }

    /** The one alert the screen asks about now. */
    val unverified: UnverifiedPayment? get() = toConfirm.firstOrNull()

    /** The payment Manual takes next. */
    val handoff: ManualPayment.Late? get() = handoffs.firstOrNull()

    /** The bill on screen and what it needs. Payments waiting for Manual are a card of their own, never this. */
    val outcome: Outcome
        get() {
            val s = sale
            val q = s?.question?.let(::parseQuestion)
            val confirm = unverified
            return when {
                queued != null -> Outcome.Queued(queued)
                confirm != null -> Outcome.ConfirmPayment(confirm)
                s != null && s.status == STATUS_ASK && q != null -> Outcome.Ask(s, q)
                s != null && s.status == STATUS_FLAGGED -> Outcome.Mismatch(s)
                s != null -> Outcome.Saved(s)
                payment != null && waitingExpired -> Outcome.NothingHeard(payment)
                payment != null -> Outcome.WaitingForWords(payment)
                words.isNotEmpty() || !counter?.lines.isNullOrEmpty() -> Outcome.Listening
                else -> Outcome.Idle
            }
        }

    /** Words heard on the phone and not yet on the server, newer than [now] minus the pool window. */
    fun unsentWords(now: Long): List<HeardWords> = words.filter {
        it.delivery == Delivery.NotDelivered &&
            now - it.atMillis <= CounterRules.POOL_MS
    }

    companion object {
        const val STATUS_ASK = "needs_answer"
        const val STATUS_FLAGGED = "flagged"
    }
}

/** The server's matching windows (backend capture_flow): words up to 120 s before a payment, and 30 s after. */
object CounterRules {
    const val POOL_MS = 120_000L
    const val WORDS_AFTER_PAYMENT_MS = 30_000L

    /** The one-tap answer's undo window (task 21: 5 s). */
    const val UNDO_MS = 5_000L

    /** Alerts older than this (a re-post after the listener reconnects) are not a payment at the counter now. */
    const val STALE_ALERT_MS = 120_000L
}

/** What happened at the counter. [reduce] folds these into the state; it has no side effects. */
sealed interface CounterEvent {
    data class ShopChanged(val shopId: String?, val loginId: String? = null) : CounterEvent

    data class Partial(val text: String?) : CounterEvent

    data class WordsHeard(val words: HeardWords) : CounterEvent

    data class HeardApplied(val utteranceId: String?, val out: HeardOut) : CounterEvent

    data class CounterLoaded(val counter: CounterOut) : CounterEvent

    data class PaymentPosted(val view: PaymentView, val out: PaymentOut) : CounterEvent

    data class PaymentHeld(val view: PaymentView) : CounterEvent

    data class SaleQueued(val sale: QueuedSale) : CounterEvent

    data class SaleChanged(val sale: SaleOut) : CounterEvent

    /** A bill made from the counter (cash close): show it. */
    data class SaleShown(val sale: SaleOut) : CounterEvent

    /** The outbox delivered the queued bill; the server's answer replaces "will send when online". */
    data class QueuedDelivered(val sale: SaleOut) : CounterEvent

    data class UnverifiedArrived(val payment: UnverifiedPayment) : CounterEvent

    /** The owner answered the alert with this hash (Yes or No). */
    data class UnverifiedAnswered(val hash: String) : CounterEvent

    /** The Yes couldn't be acted on (the server didn't answer): the question comes back, first. */
    data class UnverifiedReturned(val payment: UnverifiedPayment) : CounterEvent

    /** The owner said yes to a late alert: Manual takes it. */
    data class HandedToManual(val payment: ManualPayment.Late) : CounterEvent

    /** Manual took (or dropped) the late alert with this hash. */
    data class HandoffDone(val hash: String) : CounterEvent

    /** The draft [draftId] took the late alert with this hash. */
    data class HandoffClaimed(val hash: String, val draftId: String) : CounterEvent

    /** Manual went off screen with the late alert still on its draft [draftId]: any Manual may take it again. */
    data class HandoffReleased(val hash: String, val draftId: String) : CounterEvent

    data class WaitExpired(val hash: String) : CounterEvent

    data class Chose(val chosen: Chosen?) : CounterEvent

    data class Problem(val problem: CounterProblem?) : CounterEvent

    /** The owner starts the next customer (or the bill on screen is finished). */
    data object NextCustomer : CounterEvent

    /** The result of sending one final result (or of pairing it onto a queued bill). */
    data class Delivered(val utteranceIds: Set<String>, val delivery: Delivery) : CounterEvent

    /** Demo mode: typed words and a Simulated amount made one Simulated bill on the server, outside the live pool. */
    data class SimulationRequested(val request: String) : CounterEvent

    data class SimulatedSale(val request: String, val view: PaymentView, val sale: SaleOut) : CounterEvent

    /** A cash close is on its way for these lines: they are no longer open on the counter. */
    data class BasketClaimed(val lineIds: Set<String>) : CounterEvent

    data class BasketReleased(val lineIds: Set<String>) : CounterEvent

    data class BasketClosed(val lineIds: Set<String>) : CounterEvent

    /** The owner cleared the ongoing Auto bill and heard history on this counter. */
    data object Cleared : CounterEvent

    /** Lines from an utterance spoken before Clear arrived late from the server: keep them hidden. */
    data class LinesCleared(val lineIds: Set<String>) : CounterEvent

    /** Owner adjusted an open counter line's quantity via + / - in Auto Listening mode. */
    data class LineQtyChanged(val lineId: String, val delta: Int) : CounterEvent

    /** Owner removed a single open counter line via X in Auto Listening mode. */
    data class LineRemoved(val lineId: String) : CounterEvent

    /** Words are kept on the phone for the pool window only (privacy and the server's matching window). */
    data class Prune(val now: Long) : CounterEvent
}

fun reduce(state: CounterState, event: CounterEvent): CounterState = when (event) {
    is CounterEvent.ShopChanged ->
        if (event.shopId == state.shopId &&
            event.loginId == state.loginId
        ) {
            state
        } else {
            CounterState(shopId = event.shopId, loginId = event.loginId)
        }

    is CounterEvent.Partial -> state.copy(partial = event.text?.takeIf { it.isNotBlank() })

    is CounterEvent.WordsHeard -> {
        // Words after a finished bill belong to the next customer.
        val base = if (state.finished()) state.forNextCustomer() else state
        base.copy(words = base.words + event.words, partial = null).withOvertaken()
    }

    is CounterEvent.HeardApplied -> {
        val words = state.words.map { if (it.utteranceId == event.utteranceId) it.copy(delivery = Delivery.Sent) else it }
        val sale = event.out.sale
        state.copy(
            words = words,
            counter = event.out.counter.withoutClaimed(state.hidden(), state.qtyOverrides),
            sale = sale ?: state.sale,
            chosen = if (sale != null) null else state.chosen,
            problem = null
        )
    }

    is CounterEvent.CounterLoaded -> state.copy(counter = event.counter.withoutClaimed(state.hidden(), state.qtyOverrides))

    is CounterEvent.PaymentPosted ->
        if (event.out.status == "ignored") {
            state
        } else {
            val view = event.view.copy(paymentId = event.out.paymentId, simulated = event.view.simulated || event.out.simulated)
            val postedSale = event.out.sale
            val replacing =
                (state.payment != null && state.payment.hash != view.hash) ||
                    (state.sale != null && state.sale.id != postedSale?.id)
            val base =
                when {
                    state.finished() && state.payment?.hash != view.hash -> state.forNextCustomer()
                    replacing -> state.copy(recentCards = state.withArchivedCurrent(), qtyOverrides = emptyMap())
                    else -> state
                }
            val deduped =
                base.recentCards.filterNot {
                    it.payment?.hash == view.hash || (postedSale != null && it.sale?.id == postedSale.id)
                }
            base.copy(
                payment = view,
                sale = postedSale,
                waitingExpired = false,
                chosen = null,
                problem = null,
                recentCards = deduped
            ).withOvertaken()
        }

    is CounterEvent.PaymentHeld -> {
        // As online: after a finished bill (one waiting to send included) this is the next customer's payment.
        // When another open payment is on screen, archive it into the swipe deck instead of dropping it.
        val replacing = state.payment != null && state.payment.hash != event.view.hash
        val base =
            when {
                state.finished() && replacing -> state.forNextCustomer()
                replacing -> state.copy(recentCards = state.withArchivedCurrent(), qtyOverrides = emptyMap())
                else -> state
            }
        val deduped = base.recentCards.filterNot { it.payment?.hash == event.view.hash }
        base.copy(payment = event.view, sale = null, waitingExpired = false, recentCards = deduped).withOvertaken()
    }

    is CounterEvent.SaleQueued -> state.copy(queued = event.sale, partial = null)

    is CounterEvent.SaleChanged -> {
        val updatedDeck = state.recentCards.map { if (it.sale?.id == event.sale.id) it.copy(sale = event.sale) else it }
        val nextChosen = if (state.chosen?.saleId == event.sale.id) null else state.chosen
        if (state.sale?.id == event.sale.id) {
            state.copy(sale = event.sale, chosen = nextChosen, recentCards = updatedDeck)
        } else if (updatedDeck != state.recentCards) {
            state.copy(chosen = nextChosen, recentCards = updatedDeck)
        } else {
            state
        }
    }

    is CounterEvent.SaleShown -> state.copy(sale = event.sale, chosen = null, problem = null)

    is CounterEvent.QueuedDelivered ->
        if (state.queued != null && sameInstant(state.queued.createdAt, event.sale.clientCreatedAt)) {
            state.copy(queued = null, sale = event.sale, chosen = null)
        } else {
            state
        }

    is CounterEvent.Delivered ->
        state.copy(
            words = state.words.map {
                if (it.utteranceId in event.utteranceIds &&
                    it.delivery != Delivery.Sent
                ) {
                    it.copy(delivery = event.delivery)
                } else {
                    it
                }
            }
        )

    is CounterEvent.SimulationRequested -> state.copy(simulation = event.request)

    // Shown only if it is the latest request and the live counter is not in the middle of a customer: a late
    // Simulated answer never clears a real payment or the words heard for it (the bill is in Bills either way).
    is CounterEvent.SimulatedSale ->
        // A bill still queued on this phone stays on screen: a late Simulated answer never erases it (task 24, #63).
        if (event.request == state.simulation && state.queued == null && (state.outcome == Outcome.Idle || state.finished())) {
            state.forNextCustomer().copy(payment = event.view, sale = event.sale)
        } else {
            state.copy(simulation = if (event.request == state.simulation) null else state.simulation)
        }

    is CounterEvent.BasketClaimed ->
        state.copy(
            claimed = state.claimed + event.lineIds,
            counter = state.counter?.withoutClaimed(state.hidden() + event.lineIds, state.qtyOverrides)
        )

    // The close failed for good: the lines are the owner's to close again (the next counter read shows them).
    is CounterEvent.BasketReleased -> state.copy(claimed = state.claimed - event.lineIds)

    // The close is done (a bill, or queued with its key): its lines never come back.
    is CounterEvent.BasketClosed -> state.copy(claimed = state.claimed - event.lineIds)

    CounterEvent.Cleared -> {
        val nextCleared = state.cleared + state.claimed + state.counter?.lines.orEmpty().map { it.id }
        CounterState(
            shopId = state.shopId,
            loginId = state.loginId,
            counter = state.counter?.withoutClaimed(state.claimed + nextCleared),
            claimed = state.claimed,
            cleared = nextCleared,
            toConfirm = state.toConfirm,
            handoffs = state.handoffs,
            handoffDraft = state.handoffDraft,
            recentCards = state.recentCards
        )
    }

    is CounterEvent.LinesCleared -> {
        val nextCleared = state.cleared + event.lineIds
        state.copy(
            cleared = nextCleared,
            qtyOverrides = state.qtyOverrides - event.lineIds,
            counter = state.counter?.withoutClaimed(state.claimed + nextCleared, state.qtyOverrides - event.lineIds)
        )
    }

    is CounterEvent.LineQtyChanged -> {
        val line = state.counter?.lines?.firstOrNull { it.id == event.lineId } ?: return state
        val nextQty = (line.qty + event.delta).coerceAtMost(50)
        if (nextQty <= 0) {
            val nextCleared = state.cleared + event.lineId
            val nextOverrides = state.qtyOverrides - event.lineId
            state.copy(
                cleared = nextCleared,
                qtyOverrides = nextOverrides,
                counter = state.counter.withoutClaimed(state.claimed + nextCleared, nextOverrides)
            )
        } else {
            val nextOverrides = state.qtyOverrides + (event.lineId to nextQty)
            state.copy(
                qtyOverrides = nextOverrides,
                counter = state.counter.withoutClaimed(state.hidden(), nextOverrides)
            )
        }
    }

    is CounterEvent.LineRemoved -> {
        val nextCleared = state.cleared + event.lineId
        val nextOverrides = state.qtyOverrides - event.lineId
        state.copy(
            cleared = nextCleared,
            qtyOverrides = nextOverrides,
            counter = state.counter?.withoutClaimed(state.claimed + nextCleared, nextOverrides)
        )
    }

    is CounterEvent.Prune -> {
        val kept = state.words.filter { event.now - it.atMillis <= CounterRules.POOL_MS }
        if (kept.size == state.words.size) state else state.copy(words = kept)
    }

    is CounterEvent.UnverifiedArrived ->
        if (state.toConfirm.any { it.hash == event.payment.hash }) state else state.copy(toConfirm = state.toConfirm + event.payment)

    is CounterEvent.UnverifiedAnswered -> state.copy(toConfirm = state.toConfirm.filter { it.hash != event.hash })

    // It was off the list while the server was asked: what happened meanwhile counts too.
    is CounterEvent.UnverifiedReturned -> state.copy(toConfirm = state.toConfirm.withFirst(event.payment)).withOvertaken()

    // Manual takes them one at a time, oldest first; a second one waits its turn on the card.
    is CounterEvent.HandedToManual ->
        if (state.handoffs.any { it.hash == event.payment.hash }) state else state.copy(handoffs = state.handoffs + event.payment)

    is CounterEvent.HandoffDone ->
        state.copy(
            handoffs = state.handoffs.filter { it.hash != event.hash },
            handoffDraft = if (state.handoff?.hash == event.hash) null else state.handoffDraft
        )

    is CounterEvent.HandoffClaimed ->
        if (state.handoff?.hash == event.hash && state.handoffDraft == null) state.copy(handoffDraft = event.draftId) else state

    is CounterEvent.HandoffReleased ->
        if (state.handoff?.hash == event.hash && state.handoffDraft == event.draftId) state.copy(handoffDraft = null) else state

    is CounterEvent.WaitExpired -> {
        val updatedDeck =
            state.recentCards.map { if (it.payment?.hash == event.hash && it.sale == null) it.copy(waitingExpired = true) else it }
        if (state.payment?.hash == event.hash && state.sale == null) {
            state.copy(waitingExpired = true, recentCards = updatedDeck)
        } else if (updatedDeck != state.recentCards) {
            state.copy(recentCards = updatedDeck)
        } else {
            state
        }
    }

    is CounterEvent.Chose -> state.copy(chosen = event.chosen)

    is CounterEvent.Problem -> state.copy(problem = event.problem)

    CounterEvent.NextCustomer -> state.nextCustomer()
}

/** Two ISO times for the same instant ("…Z" from the phone, "…+00:00" or with microseconds from the server). */
internal fun sameInstant(a: String, b: String): Boolean {
    val x = runCatching { java.time.OffsetDateTime.parse(a).toInstant().toEpochMilli() }.getOrNull() ?: return false
    val y = runCatching { java.time.OffsetDateTime.parse(b).toInstant().toEpochMilli() }.getOrNull() ?: return false
    return x == y
}

/**
 * A bill on screen is done: saved, flagged, queued, or paid with nothing heard past the window. An alert still waiting
 * for the owner doesn't keep the last customer's bill open: the question goes on to the next customer's screen.
 */
private fun CounterState.finished(): Boolean = when (copy(toConfirm = emptyList()).outcome) {
    is Outcome.Saved, is Outcome.Mismatch, is Outcome.Queued, is Outcome.NothingHeard -> true
    else -> false
}

/** Words or a payment for someone else after a finished bill. Alerts the owner has not dealt with go along. */
private fun CounterState.hidden(): Set<String> = claimed + cleared

private fun CounterState.currentCard(): CounterCard? {
    val id = sale?.id ?: payment?.hash ?: queued?.createdAt ?: return null
    return CounterCard(id = id, payment = payment, sale = sale, queued = queued, waitingExpired = waitingExpired)
}

private fun CounterState.withArchivedCurrent(): List<CounterCard> {
    val cur = currentCard() ?: return recentCards
    return (
        listOf(cur) +
            recentCards.filterNot {
                it.id == cur.id ||
                    (cur.sale != null && it.sale?.id == cur.sale.id) ||
                    (cur.payment != null && it.payment?.hash == cur.payment.hash)
            }
        ).take(MAX_DECK_CARDS)
}

private const val MAX_DECK_CARDS = 8

private fun CounterState.forNextCustomer() = CounterState(
    shopId = shopId,
    loginId = loginId,
    counter = counter,
    claimed = claimed,
    cleared = cleared,
    toConfirm = toConfirm,
    handoffs = handoffs,
    handoffDraft = handoffDraft,
    recentCards = withArchivedCurrent()
)

// The owner's own Next abandons a late alert that a Manual bill took and didn't save: it is dropped, never offered to
// the next draft, and the owner is told (the payment came in, but its items were not added). The ones no bill took yet
// stay on their card, as do the alerts still waiting for an answer (task 32b).
private fun CounterState.nextCustomer() = if (handoff != null && handoffDraft != null) {
    forNextCustomer().copy(handoffs = handoffs.drop(1), handoffDraft = null, problem = CounterProblem.LateDropped)
} else {
    forNextCustomer()
}

/**
 * The next customer is at the counter: another payment came after this alert, or words were heard past the window in
 * which they could still be its own. Its Yes then goes to Manual: the server would match it with the words heard now.
 */
internal fun CounterState.overtook(alert: UnverifiedPayment): Boolean =
    (payment != null && payment.hash != alert.hash && payment.atMillis >= alert.postedAtMillis) ||
        words.any { it.atMillis - alert.postedAtMillis > CounterRules.WORDS_AFTER_PAYMENT_MS }

/** Marks the open alerts that were overtaken; one whose payment is on screen now needs no answer any more. */
private fun CounterState.withOvertaken() =
    copy(toConfirm = toConfirm.filter { it.hash != payment?.hash }.map { if (overtook(it)) it.copy(late = true) else it })

private fun List<UnverifiedPayment>.withFirst(payment: UnverifiedPayment) = listOf(payment) + filter { it.hash != payment.hash }

/** The counter without claimed/cleared lines and with live +/- quantity tweaks applied. */
private fun CounterOut.withoutClaimed(claimed: Set<String>, qtyOverrides: Map<String, Int> = emptyMap()): CounterOut {
    val removed = claimed.isNotEmpty() && lines.any { it.id in claimed }
    val kept = if (removed) lines.filter { it.id !in claimed } else lines
    val adjusted =
        if (qtyOverrides.isEmpty()) {
            kept
        } else {
            kept.map { ln -> qtyOverrides[ln.id]?.let { q -> if (q != ln.qty) ln.copy(qty = q) else ln } ?: ln }
        }
    val dirty = removed || (adjusted !== kept && adjusted != kept)
    return if (!dirty) this else copy(lines = adjusted, cashTotalPaise = null)
}
