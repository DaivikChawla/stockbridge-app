package com.teamterra.stockbridge.shop.push

import com.teamterra.stockbridge.core.model.api.MessageOut
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.feature.counter.data.AlertTicket
import com.teamterra.stockbridge.feature.requests.data.AnswerResult
import com.teamterra.stockbridge.feature.requests.data.Offer
import com.teamterra.stockbridge.feature.requests.data.OfferKind
import com.teamterra.stockbridge.feature.requests.data.OfferStatus
import com.teamterra.stockbridge.feature.requests.data.RequestsRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

/** What a push can make the phone show. Kept apart from Android so the rules are unit-tested. */
sealed interface PushOutcome {
    /** Not for this login's shop (or nobody is signed in): nothing is shown. */
    data object Dropped : PushOutcome

    /** An offer with its summary; [ticket] null means tap only (a helper, or the actions aren't safe here). */
    data class Offer(val requestId: String, val shopId: String, val title: String, val body: String, val ticket: OfferTicket?) : PushOutcome

    /** The details could not be read in time: a plain note with the tap only. */
    data class GenericOffer(val requestId: String, val shopId: String) : PushOutcome

    data class Bill(val saleId: String, val shopId: String) : PushOutcome

    /** The driver counted stock here: the owner's yes is asked for (task 26). The stop id opens the count. */
    data class Count(val stopId: String, val shopId: String) : PushOutcome

    /** Route changes and the rest: the live stream shows them in the app. */
    data object Silent : PushOutcome
}

/**
 * Turns an FCM data message (ids and a deep link only, never prices or names) into a notification. FCM is a hint:
 * the details are read again from the server with the signed-in login before anything is shown.
 */
class PushHandler(
    private val tokens: TokenStore,
    private val offerOf: suspend (String) -> ApiResult<Offer>,
    private val textOf: suspend (String) -> ApiResult<MessageOut>,
    private val timeoutMs: Long = DETAILS_TIMEOUT_MS
) {
    suspend fun handle(data: Map<String, String>): PushOutcome {
        val session = tokens.current() ?: return PushOutcome.Dropped
        val shop = data["shop_id"] ?: return PushOutcome.Dropped
        // Addressed to one login (the server sends each user's push with its user_id): a push for another login
        // that shares this phone, or for the one signed out, shows nothing.
        if (data["user_id"] != session.userId || shop !in session.shopIds) return PushOutcome.Dropped
        val id = data["entity_id"] ?: return PushOutcome.Dropped
        return when (data["type"]) {
            "request.created" -> {
                val details =
                    withTimeoutOrNull(timeoutMs) {
                        coroutineScope {
                            val offer = async { (offerOf(id) as? ApiResult.Ok)?.value }
                            val text = async { (textOf(id) as? ApiResult.Ok)?.value?.text }
                            offer.await()?.let { o -> text.await()?.let { o to it } }
                        }
                    }
                when {
                    details == null -> PushOutcome.GenericOffer(id, shop)

                    // The payload's shop must be the offer's own: never bind a notification to another shop.
                    details.first.shopId != shop -> PushOutcome.Dropped

                    details.first.status != OfferStatus.Waiting -> PushOutcome.Silent

                    else -> {
                        val (offer, text) = details
                        // The reads took time: if the login changed meanwhile, show nothing of the old shop's offer.
                        if (!sameLogin(session)) return PushOutcome.Dropped
                        val owner = RequestsRepository.isOwner(session)
                        val ticket = AlertTicket.of(session)?.takeIf { owner && it.shopId == shop }?.let { OfferTicket(it, id, offer.qty) }
                        PushOutcome.Offer(id, shop, offer.item, text, ticket)
                    }
                }
            }

            "sale.needs_answer" -> PushOutcome.Bill(id, shop)

            // Only the owner says yes to stock moving; the server pushes this to owners only, and the app checks too.
            "delivery.updated" -> if (RequestsRepository.isOwner(session)) PushOutcome.Count(id, shop) else PushOutcome.Silent

            else -> PushOutcome.Silent
        }
    }

    /** Still signed in as exactly [session] (server, user, token, shop)? Checked again right before posting. */
    suspend fun sameLogin(session: StoredSession): Boolean = tokens.current()?.let { AlertTicket.of(it) } == AlertTicket.of(session)

    /** The login a push was handled for, so the service can check it again just before the notification goes up. */
    suspend fun current(): StoredSession? = tokens.current()

    companion object {
        /** High-priority FCM gives the handler about 10 s; the rest is margin. */
        const val DETAILS_TIMEOUT_MS = 5_000L
    }
}

/** Who is signed in, for notifications: server, user, shops and the login itself (a new sign-in is a new login, ADR-035). */
internal fun identity(s: StoredSession) = listOf(s.baseUrl, s.userId, s.shopIds.joinToString(","), s.loginId)

/**
 * Runs [clear] at every login change after the first value (sign-out, another user, another server or shop). Nothing
 * slow sits in this path, so the old login's notifications go as part of the transition itself.
 */
suspend fun clearOnLoginChange(sessions: Flow<StoredSession?>, clear: suspend () -> Unit) {
    sessions.map { it?.let(::identity) }.distinctUntilChanged().drop(1).collect { clear() }
}

/** What an Approve or Decline from the notification shade did. */
enum class ActionOutcome { SavedYes, SavedNo, Already, Changed, OpenApp }

/**
 * Approve or Decline from the shade. Answers only when the phone is still signed in as exactly the login the
 * notification was shown to (same server, user, token and shop) and that login is the owner; anything else opens
 * the app instead. The answer goes through the same outbox path as a tap in the app.
 */
class OfferActionHandler(private val tokens: TokenStore, private val answer: suspend (StoredSession, Offer, Int) -> AnswerResult) {
    /** The login the button was issued to is still the one signed in (owner or not). */
    suspend fun stillSignedIn(ticket: OfferTicket): Boolean = tokens.current()?.let { AlertTicket.of(it) } == ticket.alert

    suspend fun act(ticket: OfferTicket, approve: Boolean): ActionOutcome {
        val session = tokens.current() ?: return ActionOutcome.OpenApp
        if (AlertTicket.of(session) != ticket.alert || !RequestsRepository.isOwner(session)) return ActionOutcome.OpenApp
        val offer =
            Offer(
                id = ticket.requestId,
                shopId = ticket.alert.shopId,
                kind = OfferKind.Take,
                qty = ticket.qty,
                item = "",
                itemId = null,
                batch = null,
                expiryOn = null,
                vanOn = null,
                unitPricePaise = 0
            )
        return when (answer(session, offer, if (approve) ticket.qty else 0)) {
            AnswerResult.Saved -> if (approve) ActionOutcome.SavedYes else ActionOutcome.SavedNo
            AnswerResult.AlreadySaved -> ActionOutcome.Already
            AnswerResult.Closed -> ActionOutcome.Changed
            AnswerResult.Refused -> ActionOutcome.OpenApp
        }
    }
}
