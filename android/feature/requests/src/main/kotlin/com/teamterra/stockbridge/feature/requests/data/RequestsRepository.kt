package com.teamterra.stockbridge.feature.requests.data

import com.teamterra.stockbridge.core.data.cache.CacheDao
import com.teamterra.stockbridge.core.data.cache.CacheEntry
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.outbox.OutboxEntity
import com.teamterra.stockbridge.core.data.outbox.OutboxKind
import com.teamterra.stockbridge.core.data.outbox.OutboxScope
import com.teamterra.stockbridge.core.data.outbox.OutboxState
import com.teamterra.stockbridge.core.data.realtime.EventApplier
import com.teamterra.stockbridge.core.data.realtime.SnapshotLoader
import com.teamterra.stockbridge.core.model.api.AnswerCreate
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.model.api.EventType
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.MessageOut
import com.teamterra.stockbridge.core.model.api.RequestOut
import com.teamterra.stockbridge.core.model.api.Role
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.realtime.StreamTarget
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** How the inbox's list was loaded. */
enum class InboxLoad { Loading, Ready, Failed }

/** What happened to an answer made on this phone, before the server's own state arrives. */
enum class LocalAnswerState {
    /** Saved on the phone; the outbox is sending it. */
    Sending,

    /** The server has it. */
    Sent,

    /** The offer was withdrawn or closed meanwhile ("This offer changed"). */
    Changed,

    /** The server refused it for another reason. */
    Failed
}

data class LocalAnswer(val acceptedQty: Int, val reason: DeclineReason?, val state: LocalAnswerState = LocalAnswerState.Sending)

/** A line the inbox shows once when the agent changes its plan ("The plan changed: …"). */
data class PlanNote(val item: String, val kind: Kind, val qty: Int? = null, val at: Long = System.currentTimeMillis()) {
    enum class Kind { Withdrawn, Smaller, Expired }
}

/** The inbox: what the server holds for this shop, with this phone's own answers laid over it. */
data class InboxState(
    val shopId: String? = null,
    val load: InboxLoad = InboxLoad.Loading,
    val offers: Map<String, Offer> = emptyMap(),
    val local: Map<String, LocalAnswer> = emptyMap(),
    val savedAt: Long? = null,
    val note: PlanNote? = null,
    val canAnswer: Boolean = true
) {
    /** Waiting offers, newest first; an offer answered on this phone stays until the server confirms it. */
    val waiting: List<Offer>
        get() = offers.values.filter { it.status == OfferStatus.Waiting && local[it.id] == null }.sortedByDescending { it.createdAt }

    /** Offers with an answer on the server (yes, part or no), from this phone or another. Recent offers lists them. */
    val answered: Int
        get() = offers.values.count { it.status in ANSWERED }

    /** Offers answered on this phone in this session, as one-line notes. */
    val answeredHere: List<Offer>
        get() = offers.values.filter { local[it.id] != null }.sortedByDescending { it.createdAt }
}

private val ANSWERED = setOf(OfferStatus.Accepted, OfferStatus.Partial, OfferStatus.Declined)

/** Why an answer was not saved. */
sealed interface AnswerResult {
    data object Saved : AnswerResult

    /** A tap on an offer already answered on this phone: the first answer stands. */
    data object AlreadySaved : AnswerResult

    /** The offer is no longer waiting. */
    data object Closed : AnswerResult

    /** Not this login's shop, or not the owner. */
    data object Refused : AnswerResult
}

/**
 * The shop's offers from the agent: one copy for the inbox, the offer screen, the notification actions and the live
 * stream (task 22).
 *
 * - **Start-up:** the last list from the cache, then the server. The cache key carries the server, user and shop.
 * - **Live:** `request.*` events are merged by version into the held offer (an older version is ignored, so a late
 *   REST answer can't bring back a withdrawn card); a new or answered request is read again from the server.
 * - **Answer:** saved in the outbox first (one row per offer, key and tap time fixed), then sent at once by the outbox.
 *   No network: it waits and goes on reconnect. 409 `request_closed`: "This offer changed".
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RequestsRepository(
    private val api: RequestsApi,
    private val tokens: TokenStore,
    private val outbox: Outbox,
    private val cache: CacheDao,
    private val scope: CoroutineScope,
    private val locale: () -> Locale,
    private val clock: () -> Long = System::currentTimeMillis
) : EventApplier,
    SnapshotLoader {
    private val held = MutableStateFlow(Held())
    private val local = MutableStateFlow<Map<String, LocalAnswer>>(emptyMap())
    private val note = MutableStateFlow<PlanNote?>(null)
    private val answerLock = Mutex()
    private val closedIds = MutableSharedFlow<String>(extraBufferCapacity = CLOSED_BUFFER)

    /** Offers that stopped waiting (answered here or elsewhere, withdrawn, expired): their notifications go. */
    val closed: SharedFlow<String> = closedIds.asSharedFlow()

    private data class Held(
        val key: String? = null,
        val shopId: String? = null,
        val load: InboxLoad = InboxLoad.Loading,
        val offers: Map<String, RequestOut> = emptyMap(),
        val savedAt: Long? = null
    )

    private val sessionShop: Flow<Pair<StoredSession, String>?> =
        tokens.session.map { s -> s?.shopIds?.firstOrNull()?.let { s to it } }.distinctUntilChanged()

    private val answerRows: Flow<List<OutboxEntity>> =
        sessionShop.flatMapLatest { p -> if (p == null) flowOf(emptyList()) else outbox.observe(OutboxScope.shop(p.second)) }

    val inbox: Flow<InboxState> =
        combine(held, local, answerRows, note, tokens.session) { h, mine, rows, n, s ->
            InboxState(
                shopId = h.shopId,
                load = h.load,
                offers = h.offers.mapValues { OfferRules.fromRequest(it.value) },
                local = overlay(mine, rows),
                savedAt = h.savedAt,
                note = n,
                canAnswer = isOwner(s)
            )
        }

    init {
        scope.launch {
            // collectLatest: a sign-out or another account cancels a refresh still waiting on the old login.
            sessionShop.collectLatest { p ->
                local.value = emptyMap()
                note.value = null
                if (p == null) {
                    held.value = Held(load = InboxLoad.Ready)
                    return@collectLatest
                }
                val key = cacheKey(p.first, p.second)
                val entry = cache.observe(key).first()
                val cached = entry?.let { decodeList(it.json) }
                held.value =
                    Held(
                        key = key,
                        shopId = p.second,
                        load = if (cached == null) InboxLoad.Loading else InboxLoad.Ready,
                        offers = cached?.associateBy { it.id } ?: emptyMap(),
                        savedAt = entry?.updatedAt
                    )
                refresh()
            }
        }
    }

    /**
     * Reads the waiting offers again. A held offer with a newer version (closed meanwhile) is kept as it is, so a
     * just-answered offer stays under "Answered just now". With [full] (the stream resynced: the server's state is
     * the truth, for example after a demo reset) only what the server lists is kept, plus answers still in the outbox.
     */
    suspend fun refresh(full: Boolean = false): Boolean {
        val shop = held.value.shopId ?: return false
        return when (val r = api.list(shop)) {
            is ApiResult.Ok -> {
                held.update { h ->
                    if (h.shopId != shop) return@update h
                    val fresh = r.value.items.associateBy { it.id }
                    val kept =
                        h.offers.filter { (id, old) ->
                            fresh[id]?.let { old.version > it.version } ?: (!full && old.status != "pending")
                        }
                    h.copy(load = InboxLoad.Ready, offers = fresh + kept, savedAt = clock())
                }
                if (full) {
                    val ids = held.value.offers.keys
                    val session = tokens.current()
                    val waiting =
                        local.value.keys
                            .filter { it !in ids && session != null && outbox.pendingFor(session, RequestsApi.answerPath(it)) != null }
                            .toSet()
                    local.update { m -> m.filterKeys { it in ids || it in waiting } }
                }
                persist()
                true
            }

            is ApiResult.Failure -> {
                held.update { if (it.shopId == shop && it.load == InboxLoad.Loading) it.copy(load = InboxLoad.Failed) else it }
                false
            }
        }
    }

    /** One offer by id (a deep link or a notification): held if known, else read from the server. */
    suspend fun offer(id: String): ApiResult<Offer> {
        held.value.offers[id]?.let { return ApiResult.Ok(OfferRules.fromRequest(it)) }
        return when (val r = api.one(id)) {
            is ApiResult.Ok -> {
                if (r.value.shopId == held.value.shopId) put(r.value)
                ApiResult.Ok(OfferRules.fromRequest(r.value))
            }

            is ApiResult.Failure -> r
        }
    }

    /** Watch one offer as it changes. */
    fun watch(id: String): Flow<Offer?> = inbox.map { it.offers[id] }.distinctUntilChanged()

    /** The offer in words, in the app's language (Listen). */
    suspend fun message(id: String): ApiResult<MessageOut> = api.message(id, locale())

    /**
     * Answers [offer] for [session]: the login that saw it (the app's own, or the one a notification was shown to).
     * Saved in the outbox first; the outbox sends it at once and again on reconnect.
     */
    suspend fun answer(session: StoredSession, offer: Offer, acceptedQty: Int, reason: DeclineReason? = null): AnswerResult =
        answerLock.withLock {
            if (offer.shopId !in session.shopIds || !isOwner(session)) return@withLock AnswerResult.Refused
            val path = RequestsApi.answerPath(offer.id)
            if (local.value[offer.id] != null || outbox.pendingFor(session, path) != null) return@withLock AnswerResult.AlreadySaved
            val current = held.value.offers[offer.id]
            // Closed, or cut down since it was shown (a notification shows the count at push time): never answer it.
            if (current != null && (current.status != "pending" || current.qty != offer.qty)) return@withLock AnswerResult.Closed
            // Past its deadline: closed, even if the server hasn't said so yet (task 24, #68).
            if (offer.pastDeadline(Instant.ofEpochMilli(clock()))) return@withLock AnswerResult.Closed
            val qty = acceptedQty.coerceIn(0, offer.qty)
            // A new van day is yes (all of it) or no: the server takes nothing in between (ADR-030).
            val reschedule = offer.kind == OfferKind.Reschedule || current?.kind == "reschedule"
            if (reschedule && qty != 0 && qty != offer.qty) return@withLock AnswerResult.Refused
            val body =
                AnswerCreate(
                    acceptedQty = qty,
                    reason = reason?.wire.takeIf { qty == 0 },
                    answeredAt = Instant.ofEpochMilli(clock()).toString()
                )
            outbox.enqueueFor(
                session = session,
                kind = OutboxKind.Answer,
                path = path,
                bodyJson = StockbridgeJson.encodeToString(AnswerCreate.serializer(), body),
                scope = OutboxScope.shop(offer.shopId)
            )
            local.update { it + (offer.id to LocalAnswer(qty, reason.takeIf { qty == 0 })) }
            closedIds.tryEmit(offer.id)
            AnswerResult.Saved
        }

    /** Clears the "plan changed" line once it has been shown. */
    fun noteSeen() {
        note.value = null
    }

    // ---------------------------------------------------------------- live stream

    override suspend fun load(target: StreamTarget, headSeq: Int) {
        // A failed read must fail the snapshot, so the stream keeps its old cursor and retries (no missed offers).
        if (target is StreamTarget.Shop && target.shopId == held.value.shopId && !refresh(full = true)) {
            throw java.io.IOException("requests snapshot failed")
        }
    }

    override suspend fun apply(event: EventOut) {
        if (event.type != EventType.REQUEST_CREATED && event.type != EventType.REQUEST_ANSWERED &&
            event.type != EventType.REQUEST_UPDATED
        ) {
            return
        }
        val data = event.data
        val id = data.text("request_id") ?: event.entityId
        val shop = held.value.shopId ?: return
        if (data.text("shop_id") != shop) return
        val version = event.version ?: data.int("version") ?: 0
        val old = held.value.offers[id]
        if (old != null && old.version >= version) return
        val status = data.text("status") ?: old?.status ?: "pending"
        val wasWaiting = old?.status == "pending"
        if (event.type == EventType.REQUEST_UPDATED && old != null) {
            // Merge only what the event says; never drop the answer details the server gave earlier.
            put(old.copy(status = status, qty = data.int("qty") ?: old.qty, cancelReason = data.text("cancel_reason"), version = version))
        } else {
            // Created or answered: read the authoritative row (answer, Simulated flag, drafts).
            when (val r = api.one(id)) {
                is ApiResult.Ok -> put(r.value)
                is ApiResult.Failure -> if (old != null) put(old.copy(status = status, version = version)) else scope.launch { refresh() }
            }
        }
        if (status != "pending" && (wasWaiting || old == null)) {
            closedIds.tryEmit(id)
            if (local.value[id] == null && wasWaiting) note.value = noteFor(old, status, data.text("reason") ?: data.text("cancel_reason"))
        }
        val params = data["message_params"] as? JsonObject
        if (event.type == EventType.REQUEST_CREATED && params?.bool("reduced") == true) {
            note.value = PlanNote(params.text("item").orEmpty(), PlanNote.Kind.Smaller, data.int("qty"), clock())
        }
        persist()
    }

    private fun noteFor(old: RequestOut?, status: String, reason: String?): PlanNote? {
        val item = old?.let { OfferRules.fromRequest(it).item } ?: return null
        return when {
            status == "expired" -> PlanNote(item, PlanNote.Kind.Expired, at = clock())

            status == "cancelled" && reason == "superseded" -> null

            // the smaller offer that follows says it
            status == "cancelled" -> PlanNote(item, PlanNote.Kind.Withdrawn, at = clock())

            else -> null
        }
    }

    /** Holds [r] unless a newer version is held already (a slow read must not roll an offer back). */
    private fun put(r: RequestOut) {
        held.update { h ->
            val held = h.offers[r.id]
            if (h.shopId != r.shopId ||
                (held != null && held.version > r.version)
            ) {
                h
            } else {
                h.copy(offers = h.offers + (r.id to r), load = InboxLoad.Ready)
            }
        }
        if (r.status != "pending") local.update { m -> m[r.id]?.let { m + (r.id to it.copy(state = LocalAnswerState.Sent)) } ?: m }
    }

    private suspend fun persist() {
        val h = held.value
        val key = h.key ?: return
        val list = h.offers.values.toList()
        cache.put(CacheEntry(key, StockbridgeJson.encodeToString(ListSerializer(RequestOut.serializer()), list), null, clock()))
    }

    /**
     * This phone's answers, with what the outbox did with each. Rows come newest first, so the newest row for an
     * offer wins. An answer from an earlier run that is not sent yet (the app was closed offline) is read back from
     * its row, so the offer does not look unanswered; a sent one is left to the server's state.
     */
    private fun overlay(mine: Map<String, LocalAnswer>, rows: List<OutboxEntity>): Map<String, LocalAnswer> {
        val byRequest = rows.filter { it.kind == OutboxKind.Answer }.distinctBy { RequestsApi.requestOf(it.path) }
        val out = mine.toMutableMap()
        for (row in byRequest) {
            val id = RequestsApi.requestOf(row.path) ?: continue
            val base = out[id] ?: (if (row.state == OutboxState.Sent) null else fromRow(row)) ?: continue
            out[id] =
                when (row.state) {
                    OutboxState.Pending -> base.copy(
                        state = if (base.state ==
                            LocalAnswerState.Sent
                        ) {
                            base.state
                        } else {
                            LocalAnswerState.Sending
                        }
                    )

                    OutboxState.Sent -> base.copy(state = LocalAnswerState.Sent)

                    OutboxState.Rejected -> base.copy(state = LocalAnswerState.Changed)

                    OutboxState.Failed -> base.copy(state = LocalAnswerState.Failed)
                }
        }
        return out
    }

    private fun fromRow(row: OutboxEntity): LocalAnswer? = runCatching {
        val body = StockbridgeJson.decodeFromString(AnswerCreate.serializer(), row.bodyJson)
        LocalAnswer(body.acceptedQty, DeclineReason.of(body.reason))
    }.getOrNull()

    private fun decodeList(json: String): List<RequestOut>? =
        runCatching { StockbridgeJson.decodeFromString(ListSerializer(RequestOut.serializer()), json) }.getOrNull()

    private fun cacheKey(s: StoredSession, shop: String) = "requests:${s.baseUrl}:${s.userId}:$shop"

    private fun Map<String, kotlinx.serialization.json.JsonElement>.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull

    private fun Map<String, kotlinx.serialization.json.JsonElement>.int(k: String) = (this[k] as? JsonPrimitive)?.intOrNull

    private fun Map<String, kotlinx.serialization.json.JsonElement>.bool(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull == "true"

    companion object {
        /** Only the owner answers offers; a helper sees them. The login keeps the role's enum name. */
        fun isOwner(s: StoredSession?): Boolean = s != null && s.role.equals(Role.SHOP_OWNER.name, ignoreCase = true)

        private const val CLOSED_BUFFER = 16
    }
}
