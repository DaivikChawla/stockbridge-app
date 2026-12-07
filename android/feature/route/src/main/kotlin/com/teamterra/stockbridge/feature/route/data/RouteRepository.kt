package com.teamterra.stockbridge.feature.route.data

import com.teamterra.stockbridge.core.data.cache.CacheDao
import com.teamterra.stockbridge.core.data.cache.CacheEntry
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.outbox.OutboxEntity
import com.teamterra.stockbridge.core.data.outbox.OutboxKind
import com.teamterra.stockbridge.core.data.outbox.OutboxScope
import com.teamterra.stockbridge.core.data.realtime.EventApplier
import com.teamterra.stockbridge.core.data.realtime.SnapshotLoader
import com.teamterra.stockbridge.core.model.api.CountLine
import com.teamterra.stockbridge.core.model.api.DeliveryPlanOut
import com.teamterra.stockbridge.core.model.api.DeliveryStop
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.model.api.EventType
import com.teamterra.stockbridge.core.model.api.Role
import com.teamterra.stockbridge.core.model.api.StopCount
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.realtime.StreamTarget
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What became of a hand-over action at a stop. */
sealed interface HandOver {
    data object Sent : HandOver

    /** Saved in the outbox; it sends when the phone is back online. */
    data object Saved : HandOver

    /** No network, and this action is not queued (the owner's code, a failed stop). */
    data object Offline : HandOver

    /** The route changed under the driver: read the new day first. */
    data object Stale : HandOver

    /** The stop failed; [awaitingOwners] when both owners are asked about [nextVisitOn]. */
    data class Failed(val awaitingOwners: Boolean, val nextVisitOn: String) : HandOver

    /** The server said no; [code] is its reason (`wrong_code`, `too_many_codes`, `not_waiting`...). */
    data class Refused(val code: String?) : HandOver
}

/** How the day was loaded. */
enum class RouteLoad { Loading, Ready, Failed }

/**
 * Whether the held day is still the route. A `route.updated` makes it [Updating] at once; a read that started after
 * that event makes it [Fresh] again; a failed read leaves it [OutOfDate] until a read succeeds. Route actions
 * (Navigate, Start) wait for [Fresh].
 */
enum class RouteFreshness { Fresh, Updating, OutOfDate }

/** Who is signed in, as far as the route is concerned. */
enum class RouteAccess {
    /** The stored session is not read yet (the first frames after start). */
    Checking,

    /** No session: sign in. */
    SignedOut,

    /** Signed in with a role that is not delivery partner: this app is not for them. */
    WrongRole,

    /** A delivery partner with no route assigned. */
    NoRoute,

    Ok
}

/**
 * The driver's day as held on the phone. [plan] null with [RouteLoad.Ready] means there is no plan yet.
 * [savedAt] is when the held plan was read; [fromCache] says it came from the phone, not the server, this run.
 * [newVersion] is set when a newer plan for the same day arrived while the app was open ("Route v3 is in").
 */
data class RouteState(
    val access: RouteAccess = RouteAccess.Checking,
    val routeId: String? = null,
    val load: RouteLoad = RouteLoad.Loading,
    val plan: DeliveryPlanOut? = null,
    val changes: Map<String, StopChange> = emptyMap(),
    val savedAt: Long? = null,
    val fromCache: Boolean = false,
    val newVersion: Int? = null,
    val freshness: RouteFreshness = RouteFreshness.Fresh,
    /** What the last re-plan changed, in plain words ("New Hira Stores: Horlicks now 3, was 6"). */
    val replanNotes: List<ReplanNote> = emptyList()
) {
    /** The driver may act on this day: it is not known to be replaced. */
    val actionable: Boolean get() = freshness == RouteFreshness.Fresh

    /** Worked out once per state, not on every read. */
    val day: RouteDay? by lazy { plan?.let { RouteOrder.day(it, changes) } }
}

/**
 * The delivery partner's day (task 25): one copy for Today, the map and list, and each stop.
 *
 * - **Start-up:** the last plan from the cache (key: server, user, route), then the server.
 * - **Live:** any `route.updated`, `delivery.updated` or `stop.confirmed` reads the plan again. No version test on
 *   events: versions restart for each van day and a stop's status changes within a version. Each read takes a number
 *   when it starts; an answer is applied only if no later-started read was applied first, so a slow start-up read
 *   never replaces a newer plan.
 * - **Snapshot** (first connect, resync after a reconnect, demo reset): read again; a 404 is a valid "no plan yet",
 *   any other failure fails the snapshot so the stream keeps its cursor and retries.
 * - **Changes:** a newer plan for the same day is compared with the held one by visit, for the Changed and New tags.
 */
class RouteRepository(
    private val api: RouteApi,
    private val tokens: TokenStore,
    private val cache: CacheDao,
    private val scope: CoroutineScope,
    private val outbox: Outbox? = null,
    private val clock: () -> Long = System::currentTimeMillis
) : EventApplier,
    SnapshotLoader {
    private data class Login(val session: StoredSession?, val access: RouteAccess, val routeId: String?)

    private val held = MutableStateFlow(Held())
    private val applyLock = Mutex()

    /** Read tickets. Taken without the lock, so a `route.updated` can mark the day stale while a read holds it. */
    private val started = AtomicLong(0)
    private var applied = 0L

    /** The read counter when the last `route.updated` arrived; only a read started after it is the new route. */
    private val staleAfter = AtomicLong(0)

    /** Each sign-in, even the same driver again, is a new generation: a read from an earlier one never lands. */
    private val generation = AtomicLong(0)

    private data class Held(val key: String? = null, val gen: Long = 0, val state: RouteState = RouteState())

    /** The day for every screen. */
    val state: Flow<RouteState> = held.map { it.state }.distinctUntilChanged()

    private val login: Flow<Login> =
        tokens.session.map { s ->
            when {
                s == null -> Login(null, RouteAccess.SignedOut, null)
                !isDriver(s) -> Login(s, RouteAccess.WrongRole, null)
                s.routeIds.isEmpty() -> Login(s, RouteAccess.NoRoute, null)
                else -> Login(s, RouteAccess.Ok, s.routeIds.first())
            }
        }.distinctUntilChanged()

    init {
        scope.launch {
            // collectLatest: a sign-out or another account cancels a read still waiting on the old login.
            login.collectLatest { l ->
                // The login changes under the lock, so a read still in flight for the old login can never land in
                // (or be saved under) the new one, even when it is the same driver signing in again.
                val gen = generation.incrementAndGet()
                if (l.access != RouteAccess.Ok || l.session == null || l.routeId == null) {
                    applyLock.withLock { held.value = Held(gen = gen, state = RouteState(access = l.access, load = RouteLoad.Ready)) }
                    return@collectLatest
                }
                val key = cacheKey(l.session, l.routeId)
                val entry = cache.observe(key).first()
                val cached = entry?.let { decode(it.json) }
                applyLock.withLock {
                    held.value =
                        Held(
                            key = key,
                            gen = gen,
                            state =
                                RouteState(
                                    access = RouteAccess.Ok,
                                    routeId = l.routeId,
                                    load = if (cached == null) RouteLoad.Loading else RouteLoad.Ready,
                                    plan = cached,
                                    savedAt = entry?.updatedAt,
                                    fromCache = cached != null
                                )
                        )
                }
                refresh()
            }
        }
    }

    /** Reads the plan again. False when the server could not be reached (the held day stays). */
    suspend fun refresh(): Boolean {
        val h = held.value
        val key = h.key ?: return false
        val gen = h.gen
        val routeId = h.state.routeId ?: return false
        val ticket = started.incrementAndGet()
        val r = api.deliveryPlan(routeId)
        return applyLock.withLock {
            if (held.value.key != key || held.value.gen != gen) return@withLock false
            // A newer read has already been applied: this answer is old news, not a failure.
            if (ticket < applied) return@withLock true
            when {
                // A "no plan" from before the last route.updated says nothing about the new route: it never clears
                // the day. The read after the event decides (and if it fails, the slip offers Try again).
                r is ApiResult.Failure && r.error.isNoPlan() && ticket <= staleAfter.get() -> true

                r is ApiResult.Ok -> {
                    applied = ticket
                    accept(key, r.value)
                    markRead(ticket)
                    true
                }

                r is ApiResult.Failure && r.error.isNoPlan() -> {
                    applied = ticket
                    held.update {
                        it.copy(
                            state = it.state.copy(
                                load = RouteLoad.Ready,
                                plan = null,
                                changes = emptyMap(),
                                fromCache = false,
                                newVersion = null,
                                replanNotes = emptyList(),
                                savedAt = clock()
                            )
                        )
                    }
                    persist(key, null)
                    markRead(ticket)
                    true
                }

                else -> {
                    held.update {
                        val load = if (it.state.load == RouteLoad.Loading) RouteLoad.Failed else it.state.load
                        val fresh = if (it.state.freshness == RouteFreshness.Updating) RouteFreshness.OutOfDate else it.state.freshness
                        it.copy(state = it.state.copy(load = load, freshness = fresh))
                    }
                    false
                }
            }
        }
    }

    /**
     * The server shut this login out of the route: drop the day on screen and on the phone at once, and void any read
     * still in flight. A read afterwards brings it back only if the server still allows it.
     */
    suspend fun forgetDay() {
        applyLock.withLock {
            val key = held.value.key ?: return
            applied = started.incrementAndGet()
            held.update {
                it.copy(
                    state = it.state.copy(load = RouteLoad.Ready, plan = null, changes = emptyMap(), fromCache = false, newVersion = null)
                        .copy(freshness = RouteFreshness.Fresh)
                )
            }
            persist(key, null)
        }
    }

    /** The "Route v3 is in" line was read. The Changed tags stay until the stop is done. */
    fun changeSeen() {
        held.update { it.copy(state = it.state.copy(newVersion = null, replanNotes = emptyList())) }
    }

    private suspend fun accept(key: String, plan: DeliveryPlanOut) {
        held.update { h ->
            val old = h.state.plan
            // Changes are worked out only against a plan read from the server this run: the cached plan may be hours
            // old, and a cold start should not light every row.
            val base = old.takeIf { !h.state.fromCache }
            val changes = RouteOrder.changes(base, plan, if (old?.runOn == plan.runOn) h.state.changes else emptyMap())
            val newer = base != null && base.runOn == plan.runOn && plan.version > base.version && changes.isNotEmpty()
            val notes = if (newer &&
                base != null
            ) {
                ReplanNotes.between(base, plan)
            } else {
                h.state.replanNotes.takeIf { old?.runOn == plan.runOn }.orEmpty()
            }
            h.copy(
                state =
                    h.state.copy(
                        load = RouteLoad.Ready,
                        plan = plan,
                        changes = changes.filterKeys { it in openKeys(plan) },
                        savedAt = clock(),
                        fromCache = false,
                        newVersion = if (newer) plan.version else h.state.newVersion.takeIf { old?.runOn == plan.runOn },
                        replanNotes = notes
                    )
            )
        }
        persist(key, plan)
    }

    /** A read that started after the last `route.updated` is the new route. Called under [applyLock]. */
    private fun markRead(ticket: Long) {
        if (ticket > staleAfter.get()) held.update { it.copy(state = it.state.copy(freshness = RouteFreshness.Fresh)) }
    }

    /** Keys of the stops not done yet: a Changed tag stays until its stop is done. */
    private fun openKeys(plan: DeliveryPlanOut): Set<String> {
        val sorted = plan.stops.sortedWith(compareBy<DeliveryStop> { it.seq }.thenBy { it.id })
        return RouteOrder.keys(sorted).zip(sorted).filter { (_, s) -> s.status != "done" }.map { it.first }.toSet()
    }

    private suspend fun persist(key: String, plan: DeliveryPlanOut?) {
        val json = plan?.let { StockbridgeJson.encodeToString(DeliveryPlanOut.serializer(), it) } ?: NO_PLAN
        cache.put(CacheEntry(key, json, null, clock()))
    }

    // ---------------------------------------------------------------- the hand-over (task 26)

    /** The day may be acted on right now: re-checked when a button is pressed, not only when it was drawn. */
    fun actionable(): Boolean = held.value.state.let { it.access == RouteAccess.Ok && it.actionable }

    /** This route's writes still waiting in the outbox (sent on reconnect), and those the server refused. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun outboxRows(): Flow<List<OutboxEntity>> = held.map { it.state.routeId }.distinctUntilChanged().flatMapLatest { id ->
        if (id == null || outbox == null) flowOf(emptyList()) else outbox.observe(OutboxScope.route(id))
    }

    /**
     * Sends the count at [visit]. Offline (or a timeout: maybe sent), it goes in the outbox with the same key, so a
     * replay can't count twice; the stop then says "Saved, sends when online".
     */
    suspend fun count(visit: Visit, counts: Map<String, Int>, papers: List<String>): HandOver {
        val plan = held.value.state.plan ?: return HandOver.Refused(null)
        if (!actionable()) return HandOver.Stale
        val body =
            StopCount(
                planVersion = plan.version,
                lines = visit.items.map { CountLine(moveId = it.moveId, countedQty = counts[it.moveId] ?: it.qty) },
                batchChecked = true,
                handedOverDocumentIds = papers
            )
        val key = UUID.randomUUID().toString()
        return when (val r = api.count(visit.stopId, body, key)) {
            is ApiResult.Ok -> {
                refresh() // before the answer, so the screen never shows the old phase with its button on
                HandOver.Sent
            }

            is ApiResult.Failure ->
                when (r.error) {
                    ApiError.Offline, ApiError.Timeout -> {
                        val json = StockbridgeJson.encodeToString(StopCount.serializer(), body)
                        val routeId = held.value.state.routeId ?: return HandOver.Refused(null)
                        outbox?.enqueue(
                            OutboxKind.DeliveryCount,
                            RouteApi.outboxCountPath(visit.stopId),
                            json,
                            OutboxScope.route(routeId),
                            idempotencyKey = key
                        )
                            ?.let { HandOver.Saved } ?: HandOver.Refused(null)
                    }

                    else -> refused(r.error)
                }
        }
    }

    /** The four digits the owner read out. Never queued: the owner is standing there, and a wrong code must say so. */
    suspend fun ownerCode(visit: Visit, code: String): HandOver {
        if (!actionable()) return HandOver.Stale
        // The count this code answers: the one the day shows waiting here. None yet (a count still in the outbox):
        // read the day again first.
        val submission = visit.submissionId ?: return HandOver.Stale.also { scope.launch { refresh() } }
        // The same code for the same count keeps its key until the server answers (task 24): a retry after a lost
        // answer replays the stored result and spends no second try. A new code gets a new key.
        val attempt = "${visit.stopId}|$submission|$code"
        val key = synchronized(codeKeys) { codeKeys.getOrPut(attempt) { UUID.randomUUID().toString() } }
        val r = api.ownerCode(visit.stopId, submission, code, key)
        val lost = r is ApiResult.Failure && (r.error == ApiError.Offline || r.error == ApiError.Timeout)
        if (!lost) synchronized(codeKeys) { codeKeys.remove(attempt) }
        return when (r) {
            is ApiResult.Ok -> {
                refresh() // before the answer, so the screen never shows the old phase with its button on
                HandOver.Sent
            }

            is ApiResult.Failure -> refused(r.error)
        }
    }

    /** Keys of code answers sent but not answered (network lost), by stop, count and code. */
    private val codeKeys = HashMap<String, String>()

    /** The van could not finish the stop. Never queued: what happens next depends on the server's answer. */
    suspend fun fail(visit: Visit, reason: String): HandOver {
        if (!actionable()) return HandOver.Stale
        return when (val r = api.fail(visit.stopId, reason, UUID.randomUUID().toString())) {
            is ApiResult.Ok -> {
                refresh() // before the answer, so the screen never shows the old phase with its button on
                HandOver.Failed(r.value.awaitingOwners, r.value.nextVisitOn)
            }

            is ApiResult.Failure -> refused(r.error)
        }
    }

    private fun refused(e: ApiError): HandOver = when {
        e == ApiError.Offline || e == ApiError.Timeout -> HandOver.Offline

        e is ApiError.Http && (e.code == "plan_changed" || e.code == "count_changed") -> {
            scope.launch { refresh() }
            HandOver.Stale
        }

        else -> HandOver.Refused((e as? ApiError.Http)?.code)
    }

    // ---------------------------------------------------------------- live stream

    override suspend fun load(target: StreamTarget, headSeq: Int) {
        val routeId = held.value.state.routeId ?: return
        if (target is StreamTarget.Route && target.routeId == routeId && !refresh()) throw IOException("route snapshot failed")
    }

    override suspend fun apply(event: EventOut) {
        if (event.type !in LIVE) return
        if (held.value.state.access != RouteAccess.Ok) return
        if (event.type == EventType.ROUTE_UPDATED) {
            // The held day is replaced as of now: say so, and hold route actions, before the new one is read. Not
            // behind the lock: a read saving to Room may hold it, and the old plan must stop being actionable at once.
            staleAfter.set(started.get())
            held.update { it.copy(state = it.state.copy(freshness = RouteFreshness.Updating)) }
        }
        // A failed read throws, so the stream does not move its cursor and replays this event after reconnecting.
        if (!refresh() && held.value.state.access == RouteAccess.Ok) throw IOException("route read failed for ${event.type}")
    }

    private fun decode(json: String): DeliveryPlanOut? =
        if (json == NO_PLAN) null else runCatching { StockbridgeJson.decodeFromString(DeliveryPlanOut.serializer(), json) }.getOrNull()

    private fun ApiError.isNoPlan() = this is ApiError.Http && status == HTTP_NOT_FOUND

    private fun cacheKey(s: StoredSession, routeId: String) = "route:${s.baseUrl}:${s.userId}:$routeId"

    companion object {
        /** The delivery app is for delivery partners. The login keeps the role's enum name. */
        fun isDriver(s: StoredSession?): Boolean = s != null && s.role.equals(Role.DELIVERY_PARTNER.name, ignoreCase = true)

        private val LIVE = setOf(EventType.ROUTE_UPDATED, EventType.DELIVERY_UPDATED, EventType.STOP_CONFIRMED)
        private const val NO_PLAN = "null"
        private const val HTTP_NOT_FOUND = 404
    }
}
