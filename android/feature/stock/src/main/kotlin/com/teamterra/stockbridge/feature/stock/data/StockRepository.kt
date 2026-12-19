package com.teamterra.stockbridge.feature.stock.data

import com.teamterra.stockbridge.core.data.cache.CacheDao
import com.teamterra.stockbridge.core.data.cache.CacheEntry
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.outbox.OutboxKind
import com.teamterra.stockbridge.core.data.outbox.OutboxScope
import com.teamterra.stockbridge.core.data.realtime.EventApplier
import com.teamterra.stockbridge.core.data.realtime.SnapshotLoader
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.model.api.EventType
import com.teamterra.stockbridge.core.model.api.ShopStockOut
import com.teamterra.stockbridge.core.model.api.StockCountCreate
import com.teamterra.stockbridge.core.model.api.StockCountOut
import com.teamterra.stockbridge.core.model.api.StockCountStatus
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.realtime.StreamTarget
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How the shelf was loaded. */
enum class StockLoad { Loading, Ready, Failed }

/** The shelf for the signed-in shop: the server's view, with the time it was last read. */
data class StockState(
    val shopId: String? = null,
    val role: String? = null,
    val load: StockLoad = StockLoad.Loading,
    val stock: ShopStockOut? = null,
    val savedAt: Long? = null,
    /** The last read failed and [stock] is the copy saved on this phone. */
    val stale: Boolean = false,
    /** The login this state belongs to ([StoredSession.loginId]); a read lands only on its own login's state. */
    val login: String? = null
) {
    val isOwner: Boolean get() = role.equals(OWNER, ignoreCase = true)

    private companion object {
        const val OWNER = "SHOP_OWNER"
    }
}

/** What happened to one count. */
sealed interface CountResult {
    /** The server applied it: the shelf now holds the counted number. */
    data class Applied(val count: StockCountOut) : CountResult

    /** Kept for a person to decide (the shelf changed after the count, or units promised to a move are missing). */
    data class Flagged(val count: StockCountOut) : CountResult

    /** No network: saved on this phone; the outbox sends it on reconnect. */
    data object Saved : CountResult

    /** Refused (not this shop's lot, or the role can't count). */
    data object Refused : CountResult
}

/**
 * The shop's shelf (task 23): one copy for the Stock tab, the item detail, the stock count and the daily expiry alert.
 *
 * - **Start-up:** the last list from the cache (key carries server, user and shop), then the server.
 * - **Live:** `stock.changed` and `request.*` events on the shop's stream read the list again (debounced), so a
 *   sale, a count, a move or a new offer shows at once.
 * - **Count:** posted straight away when online (the screen shows Applied or Flagged from the answer); with no
 *   network it is saved in the outbox with its key and `observed_at` fixed at the moment of the count.
 */
class StockRepository(
    private val api: StockApi,
    private val tokens: TokenStore,
    private val outbox: Outbox,
    private val cache: CacheDao,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis
) : EventApplier,
    SnapshotLoader {
    private val held = MutableStateFlow(StockState())
    private var pending: Job? = null

    val state: StateFlow<StockState> = held.asStateFlow()

    private val chosen = MutableStateFlow(StockFilter.All)

    /**
     * The filter on the Stock tab. It lives here, not in a screen, so the daily alert's link can open Stock on Expiring
     * whichever Stock screen is showing or about to show.
     */
    val filter: StateFlow<StockFilter> = chosen.asStateFlow()

    fun setFilter(f: StockFilter) {
        chosen.value = f
    }

    private val sessionShop: Flow<Pair<StoredSession, String>?> =
        tokens.session.map { s -> s?.shopIds?.firstOrNull()?.let { s to it } }.distinctUntilChanged()

    init {
        scope.launch {
            sessionShop.collectLatest { p ->
                if (p == null) {
                    held.value = StockState(load = StockLoad.Ready)
                    return@collectLatest
                }
                val entry = cache.observe(key(p.first, p.second)).first()
                val cached = entry?.let { decode(it.json) }
                held.value =
                    StockState(
                        shopId = p.second,
                        role = p.first.role,
                        login = p.first.loginId,
                        load = if (cached == null) StockLoad.Loading else StockLoad.Ready,
                        stock = cached,
                        savedAt = entry?.updatedAt
                    )
                refresh()
            }
        }
    }

    /** Reads the shelf again. False when it failed (the saved copy stays on screen, marked as such). */
    suspend fun refresh(): Boolean {
        val shop = held.value.shopId ?: return false
        val session = tokens.current() ?: return false
        return when (val r = api.stock(shop)) {
            is ApiResult.Ok -> {
                // Bound to the session that asked: after a sign-out and a new sign-in (an owner's read landing in a
                // café helper's count-only view, say) the late answer is dropped, even for the same shop.
                if (!sameSession(tokens.current(), session)) return false
                val now = clock()
                // The check sits inside the atomic update (task 24): a sign-in between a check and a write can't
                // receive this login's read.
                var applied = false
                held.update {
                    if (it.login != session.loginId || it.shopId != shop) {
                        it
                    } else {
                        applied = true
                        it.copy(load = StockLoad.Ready, stock = r.value, savedAt = now, stale = false)
                    }
                }
                if (!applied) return false
                cache.put(CacheEntry(key(session, shop), StockbridgeJson.encodeToString(ShopStockOut.serializer(), r.value), null, now))
                true
            }

            is ApiResult.Failure -> {
                if (!sameSession(tokens.current(), session)) return false
                held.update {
                    if (it.login != session.loginId || it.shopId != shop) {
                        it
                    } else {
                        it.copy(load = if (it.stock == null) StockLoad.Failed else StockLoad.Ready, stale = it.stock != null)
                    }
                }
                false
            }
        }
    }

    private fun sameSession(now: StoredSession?, asked: StoredSession): Boolean =
        now != null && now.loginId == asked.loginId && now.token == asked.token && now.userId == asked.userId && now.role == asked.role

    /** The helper's (or the owner's) count of one lot, made now. */
    suspend fun count(lotId: String, counted: Int, observedAt: Instant = Instant.ofEpochMilli(clock())): CountResult {
        val shop = held.value.shopId ?: return CountResult.Refused
        val body = StockCountCreate(lotId = lotId, countedQty = counted, observedAt = observedAt.toString())
        val key = UUID.randomUUID().toString()
        return when (val r = api.count(body, key)) {
            is ApiResult.Ok -> {
                scope.launch { refresh() }
                if (r.value.status == StockCountStatus.APPLIED) CountResult.Applied(r.value) else CountResult.Flagged(r.value)
            }

            is ApiResult.Failure ->
                when (r.error) {
                    // Maybe sent, maybe not: the same key goes in the outbox, so a replay can't count twice.
                    ApiError.Offline, ApiError.Timeout -> {
                        val json = StockbridgeJson.encodeToString(StockCountCreate.serializer(), body)
                        outbox.enqueue(
                            OutboxKind.StockCount,
                            StockApi.OUTBOX_COUNT_PATH,
                            json,
                            OutboxScope.shop(shop),
                            idempotencyKey = key
                        )
                            ?.let { CountResult.Saved } ?: CountResult.Refused
                    }

                    else -> CountResult.Refused
                }
        }
    }

    /**
     * p68: the owner offers [qty] of a lot to other shops (0 withdraws). True when the server took it; then the shelf
     * is read again so the lot shows the offer. Nothing is queued offline: the owner sees it failed and can retry.
     */
    suspend fun offer(lotId: String, qty: Int): Boolean {
        val shop = held.value.shopId ?: return false
        return when (api.offer(shop, lotId, qty, UUID.randomUUID().toString())) {
            is ApiResult.Ok -> {
                scope.launch { refresh() }
                true
            }

            is ApiResult.Failure -> false
        }
    }

    /** The shop's recent counts with the server's verdict (Applied or Flagged), newest first. */
    suspend fun recentCounts(): List<StockCountOut> {
        val shop = held.value.shopId ?: return emptyList()
        return (api.counts(shop) as? ApiResult.Ok)?.value?.items.orEmpty()
    }

    override suspend fun load(target: StreamTarget, headSeq: Int) {
        if (held.value.shopId != null) refresh()
    }

    override suspend fun apply(event: EventOut) {
        if (held.value.shopId == null) return
        if (event.type in WATCHED) {
            // Debounced and off the stream's thread: a burst of events reads the shelf once.
            pending?.cancel()
            pending =
                scope.launch {
                    delay(DEBOUNCE_MS)
                    refresh()
                }
        }
    }

    private fun key(s: StoredSession, shop: String) = "stock:${s.baseUrl}:${s.userId}:$shop"

    private fun decode(json: String): ShopStockOut? = runCatching {
        StockbridgeJson.decodeFromString(ShopStockOut.serializer(), json)
    }.getOrNull()

    private companion object {
        const val DEBOUNCE_MS = 400L
        val WATCHED =
            setOf(
                EventType.STOCK_CHANGED,
                EventType.REQUEST_CREATED,
                EventType.REQUEST_ANSWERED,
                EventType.REQUEST_UPDATED,
                EventType.CONSENT_CHANGED
            )
    }
}
