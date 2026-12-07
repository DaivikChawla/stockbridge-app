package com.teamterra.stockbridge.core.data.consent

import com.teamterra.stockbridge.core.data.realtime.EventApplier
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.ConsentOut
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.model.api.EventType
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.network.auth.StoredSession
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
data class ConsentState(
    val shopId: String? = null,
    val loaded: Boolean = false,
    val live: Map<ConsentKind, ConsentRecord> = emptyMap(),
    /**
     * Kinds the owner turned off whose withdrawal the server has not confirmed yet. They count as off on this phone
     * (capture stays stopped); Settings shows "Turning off, not confirmed" with a Try again.
     */
    val withdrawing: Set<ConsentKind> = emptySet()
) {
    fun isLive(kind: ConsentKind): Boolean = loaded && kind in live && kind !in withdrawing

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
     * Asks the server now whether [kind] is live for [shopId], from this read's own answer (never the state held on
     * the phone). True only if the server says live and no withdrawal is pending here; null if the read was overtaken
     * by a change made on this phone meanwhile (the caller treats that as no answer). The read is also published, as
     * [refresh] does.
     */
    suspend fun confirmLive(shopId: String, kind: ConsentKind): ApiResult<Boolean?> =
        refresh(shopId).map { it.shopId == shopId && it.isLive(kind) }

    /**
     * As [confirmLive], with the read sent as [session] (its own token, to its own server), so the answer is for the
     * login the caller captured, not for one that signed in meanwhile (ADR-035).
     */
    suspend fun confirmLiveAs(session: StoredSession, shopId: String, kind: ConsentKind): ApiResult<Boolean?> = confirmLive(shopId, kind)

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

    /** A withdrawal not yet confirmed: the grant it withdraws and the one idempotency key every retry reuses. */
    private class Pending(val record: ConsentRecord, val key: String)

    /**
     * Unconfirmed withdrawals. Every read is masked with them until the revoke settles (succeeds), whatever the
     * server said at the time of the read: a read that started before the server committed must not switch it on.
     */
    private val pending = mutableMapOf<ConsentKind, Pending>()

    /** Bumped by every change made on this phone; a read that started before a change is dropped. */
    private var version = 0L

    /** Bumped only by [clear]: a grant answered after a sign-out is not applied to the next session. */
    private var sessionMark = 0L

    @Volatile private var statusView = false

    /** Publishes [next] with the unconfirmed withdrawals masked off. Call under [lock]. */
    private fun publish(next: ConsentState) {
        current.value = next.copy(live = next.live - pending.keys, withdrawing = pending.keys.toSet())
    }

    override suspend fun refresh(shopId: String): ApiResult<ConsentState> {
        val since = synchronized(lock) { version }
        statusView = false
        return api.consents(shopId).map { rows -> read(since, shopId, rows.liveByKind()) }
    }

    override suspend fun confirmLive(shopId: String, kind: ConsentKind): ApiResult<Boolean?> = confirm(shopId, kind, null)

    override suspend fun confirmLiveAs(session: StoredSession, shopId: String, kind: ConsentKind): ApiResult<Boolean?> =
        confirm(shopId, kind, session)

    private suspend fun confirm(shopId: String, kind: ConsentKind, session: StoredSession?): ApiResult<Boolean?> {
        val since = synchronized(lock) { version }
        statusView = false
        val read = if (session != null) api.consentsAs(session, shopId) else api.consents(shopId)
        return read.map { rows ->
            val live = rows.liveByKind()
            read(since, shopId, live)
            synchronized(lock) { if (version != since) null else kind in live && kind !in pending }
        }
    }

    override suspend fun refreshStatus(shopId: String): ApiResult<ConsentState> {
        val since = synchronized(lock) { version }
        statusView = true
        return api.consentStatus(shopId).map { rows ->
            read(since, shopId, rows.filter { it.live }.associate { it.kind to ConsentRecord(it.kind, "", it.since.orEmpty(), null) })
        }
    }

    private fun read(since: Long, shopId: String, live: Map<ConsentKind, ConsentRecord>): ConsentState = synchronized(lock) {
        if (version == since) publish(ConsentState(shopId, loaded = true, live = live))
        current.value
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
                    if (sessionMark == session && current.value.shopId == shopId) {
                        version++
                        // A new grant supersedes an unconfirmed withdrawal of the old one.
                        pending.remove(kind)
                        publish(current.value.copy(live = current.value.live + (kind to record)))
                    }
                }
            }
        }
    }

    /**
     * Withdraws [kind]: off on this phone at once, then the server. If the answer fails or is lost, the kind stays
     * off and marked withdrawing; calling this again retries the same grant with the same idempotency key.
     */
    override suspend fun revoke(kind: ConsentKind): ApiResult<Unit> {
        val session: Long
        val job =
            synchronized(lock) {
                session = sessionMark
                val p =
                    pending[kind] ?: current.value.live[kind]?.let { Pending(it, UUID.randomUUID().toString()) }
                        ?: return ApiResult.Ok(Unit)
                pending[kind] = p
                version++
                publish(current.value)
                p
            }
        val r = api.revokeConsent(job.record.id, job.key)
        synchronized(lock) {
            if (sessionMark != session) return r.mapUnit()
            version++
            if (r is ApiResult.Ok && pending[kind] === job) {
                pending.remove(kind)
                // Confirmed: gone from this phone too, whatever an earlier read said.
                publish(current.value.copy(live = current.value.live - kind))
            } else {
                publish(current.value)
            }
        }
        return r.mapUnit()
    }

    override fun clear() {
        synchronized(lock) {
            sessionMark++
            version++
            pending.clear()
            publish(ConsentState())
        }
    }
}

private fun <T> ApiResult<T>.mapUnit(): ApiResult<Unit> = map { }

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
