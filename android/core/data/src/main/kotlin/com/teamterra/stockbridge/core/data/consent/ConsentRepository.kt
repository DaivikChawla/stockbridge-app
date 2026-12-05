package com.teamterra.stockbridge.core.data.consent

import com.teamterra.stockbridge.core.data.realtime.EventApplier
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.ConsentOut
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.model.api.EventType
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.map
import com.teamterra.stockbridge.core.network.shop.ShopApi
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** One live grant: when, and whether a JanAI Café helper recorded it with the owner present. */
data class ConsentRecord(val kind: ConsentKind, val id: String, val grantedAt: String, val assistedByUserId: String?)

/**
 * The shop's consents as the server last said. Nothing is cached on disk: until [loaded] is true every kind
 * counts as off, so a withdrawal on another phone can never be overridden by a stale copy here.
 */
data class ConsentState(val shopId: String? = null, val loaded: Boolean = false, val live: Map<ConsentKind, ConsentRecord> = emptyMap()) {
    fun isLive(kind: ConsentKind): Boolean = loaded && kind in live

    /** The counter may listen only with the owner's live microphone consent (and Android's permission, checked by the caller). */
    val micAllowed: Boolean get() = isLive(ConsentKind.MICROPHONE)

    /** Payment alerts may be read only with the owner's live notification consent (and Android's listener access). */
    val alertsAllowed: Boolean get() = isLive(ConsentKind.NOTIFICATION_ACCESS)

    val anyAssisted: Boolean get() = live.values.any { it.assistedByUserId != null }
}

/** The text each consent was given against: bump the version when the words on the page change. */
fun ConsentKind.textVersion(): String = when (this) {
    ConsentKind.MICROPHONE -> "mic-v1"
    ConsentKind.NOTIFICATION_ACCESS -> "notif-v1"
    ConsentKind.DATA_USE -> "data-v1"
}

/** Consent for the signed-in shop: read, grant and withdraw, each through the API with its timestamp. */
interface ConsentRepository {
    val state: StateFlow<ConsentState>

    suspend fun refresh(shopId: String): ApiResult<ConsentState>

    /**
     * Live or not per kind, from `consent-status`: for a JanAI Café helper, whose history view shows only the grants
     * they witnessed. Records carry no id (helpers can't withdraw) and no helper attribution.
     */
    suspend fun refreshStatus(shopId: String): ApiResult<ConsentState>

    /** Reads the current shop again the same way it was last read (history or status); null when nothing is loaded. */
    suspend fun reload(): ApiResult<ConsentState>?

    suspend fun grant(shopId: String, kind: ConsentKind, locale: Locale): ApiResult<ConsentRecord>

    /** Withdraws at once on this phone (capture stops), then tells the server. */
    suspend fun revoke(kind: ConsentKind): ApiResult<Unit>

    /** On sign-out and hand-off: the next person starts from nothing. */
    fun clear()
}

class ApiConsentRepository(private val api: ShopApi) : ConsentRepository {
    private val current = MutableStateFlow(ConsentState())
    override val state: StateFlow<ConsentState> = current.asStateFlow()
    private val lock = Any()

    /**
     * Bumped by every change made on this phone (a grant saved, a withdrawal started or answered, a sign-out). A read
     * that started before a change is superseded and dropped, so an old answer can never switch a consent back on.
     */
    private var version = 0L

    /** Kinds whose withdrawal has not been confirmed by the server: off on this phone, whatever an older read said. */
    private val withdrawing = mutableSetOf<ConsentKind>()

    @Volatile private var statusView = false

    private fun mark(): Long = synchronized(lock) { version }

    /** Applies [change] only if nothing changed since [since]; returns whether it was applied. */
    private fun applyIf(since: Long, change: (ConsentState) -> ConsentState): Boolean = synchronized(lock) {
        if (version != since) return false
        current.value = change(current.value)
        true
    }

    private fun bump(change: (ConsentState) -> ConsentState) = synchronized(lock) {
        version++
        current.value = change(current.value)
    }

    override suspend fun refresh(shopId: String): ApiResult<ConsentState> {
        val since = mark()
        statusView = false
        return api.consents(shopId).map { rows -> read(since, shopId, rows.liveByKind()) }
    }

    override suspend fun refreshStatus(shopId: String): ApiResult<ConsentState> {
        val since = mark()
        statusView = true
        return api.consentStatus(shopId).map { rows ->
            read(since, shopId, rows.filter { it.live }.associate { it.kind to ConsentRecord(it.kind, "", it.since.orEmpty(), null) })
        }
    }

    private fun read(since: Long, shopId: String, live: Map<ConsentKind, ConsentRecord>): ConsentState {
        val next = ConsentState(shopId, loaded = true, live = live)
        synchronized(lock) {
            // A fresh read that finished after every change settles any withdrawal it covers.
            if (version == since) withdrawing.clear()
        }
        applyIf(since) { next }
        return current.value.takeIf { it.shopId == shopId } ?: next
    }

    override suspend fun reload(): ApiResult<ConsentState>? {
        val shopId = current.value.shopId ?: return null
        return if (statusView) refreshStatus(shopId) else refresh(shopId)
    }

    override suspend fun grant(shopId: String, kind: ConsentKind, locale: Locale): ApiResult<ConsentRecord> {
        val session = synchronized(lock) { sessionMark }
        return api.grantConsent(shopId, kind, kind.textVersion(), locale, UUID.randomUUID().toString()).map { out ->
            out.toRecord().also { record ->
                synchronized(lock) {
                    if (sessionMark == session) {
                        withdrawing.remove(kind)
                        bump { s -> if (s.shopId == shopId) s.copy(live = s.live + (kind to record)) else s }
                    }
                }
            }
        }
    }

    override suspend fun revoke(kind: ConsentKind): ApiResult<Unit> {
        val record = current.value.live[kind] ?: return ApiResult.Ok(Unit)
        // Off on this phone at once, so capture stops before the server answers.
        synchronized(lock) {
            withdrawing += kind
            bump { it.copy(live = it.live - kind) }
        }
        val r = api.revokeConsent(record.id, UUID.randomUUID().toString())
        synchronized(lock) {
            if (r is ApiResult.Ok) withdrawing.remove(kind)
            // Either way, reads that started before this answer are now out of date.
            bump { s -> s.copy(live = s.live - withdrawing) }
        }
        if (r is ApiResult.Failure) {
            // Unknown whether the server withdrew it (the answer may have been lost). It stays off here until a
            // fresh read of the server says otherwise.
            reload()
            return r
        }
        return ApiResult.Ok(Unit)
    }

    /** Bumped only by [clear]: a grant answered after a sign-out is not applied to the next session. */
    private var sessionMark = 0L

    override fun clear() {
        synchronized(lock) {
            sessionMark++
            withdrawing.clear()
            bump { ConsentState() }
        }
    }
}

internal fun List<ConsentOut>.liveByKind(): Map<ConsentKind, ConsentRecord> =
    filter { it.live }.sortedBy { it.grantedAt }.associate { it.kind to it.toRecord() }

private fun ConsentOut.toRecord() = ConsentRecord(kind, id, grantedAt, assistedByUserId)

/** A consent changed elsewhere (the owner's other phone, the dashboard): read the shop's consents again. */
class ConsentEventApplier(private val consents: ConsentRepository) : EventApplier {
    override suspend fun apply(event: EventOut) {
        if (event.type != EventType.CONSENT_CHANGED) return
        val state = consents.state.value
        val result = consents.reload() ?: return
        // A refresh that fails leaves nothing stale switched on: unknown means off.
        if (result !is ApiResult.Ok && consents.state.value === state) consents.clear()
    }
}
