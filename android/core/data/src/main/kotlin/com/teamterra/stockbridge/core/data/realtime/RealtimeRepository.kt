package com.teamterra.stockbridge.core.data.realtime

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.teamterra.stockbridge.core.data.cache.CacheDao
import com.teamterra.stockbridge.core.data.network.NetworkMonitor
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.network.auth.SessionEvents
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.realtime.EventStream
import com.teamterra.stockbridge.core.network.realtime.StreamHandler
import com.teamterra.stockbridge.core.network.realtime.StreamState
import com.teamterra.stockbridge.core.network.realtime.StreamTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps the live stream open while the app is in the foreground, for the stream the session can open
 * ([targetFor]: the shop app picks its shop, the delivery app its route).
 *
 * - Each event is written by every [EventApplier] before the cursor moves; [events] is only a live hint for
 *   screens already open, and the debug log keeps the last 200.
 * - Regaining the network cuts the reconnect wait short and flushes the outbox; so does the stream going live.
 * - A 401 or a 4401 clears the stored session if it still holds the refused token, so the app asks to sign in
 *   instead of retrying a dead token. Signing out or in as someone else clears the start-up cache.
 */
class RealtimeRepository(
    private val stream: EventStream,
    private val tokenStore: TokenStore,
    private val outbox: Outbox,
    private val cache: CacheDao,
    private val networkMonitor: NetworkMonitor,
    private val snapshotLoaders: Set<SnapshotLoader>,
    private val eventAppliers: Set<EventApplier>,
    private val sessionEvents: SessionEvents,
    private val scope: CoroutineScope,
    val log: EventLog
) : DefaultLifecycleObserver {
    private val mutableEvents = MutableSharedFlow<EventOut>(extraBufferCapacity = EVENT_BUFFER)
    val events: SharedFlow<EventOut> = mutableEvents.asSharedFlow()
    val state: StateFlow<StreamState> = stream.state

    private var targetFor: (StoredSession) -> StreamTarget? = { null }
    private var running: Job? = null

    /** Called once by the app. Starts and stops with the process lifecycle ([onStart] and [onStop]). */
    fun configure(targetFor: (StoredSession) -> StreamTarget?) {
        this.targetFor = targetFor
        scope.launch {
            networkMonitor.isOnline.drop(1).filter { it }.collect {
                stream.retryNow()
                outbox.flushNow()
            }
        }
        scope.launch {
            // Only the refused login ends: a late 401 for an old token leaves a newer sign-in alone.
            sessionEvents.signOuts.collect { out -> out.token?.let { tokenStore.clearIf(it) } ?: tokenStore.clear() }
        }
        scope.launch {
            // Sign-out or another account: the start-up cache held the last account's screens, so it goes.
            tokenStore.session.map { it?.let { s -> s.baseUrl to s.userId } }.distinctUntilChanged().drop(1).collect {
                cache.clear()
            }
        }
        scope.launch {
            stream.state.map { it is StreamState.Live }.distinctUntilChanged().filter { it }.collect { outbox.flushNow() }
        }
    }

    override fun onStart(owner: LifecycleOwner) = start()

    override fun onStop(owner: LifecycleOwner) = stop()

    /** Opens the stream for the current session, and re-opens it when the session changes. */
    fun start() {
        if (running?.isActive == true) return
        running =
            scope.launch {
                tokenStore.session.map { it?.let { s -> s to targetFor(s) } }.distinctUntilChanged().collectLatest { pair ->
                    val target = pair?.second ?: return@collectLatest
                    stream.run(target, handler)
                }
            }
        outbox.flushNow()
    }

    fun stop() {
        running?.cancel()
        running = null
    }

    private val handler =
        object : StreamHandler {
            override suspend fun onSnapshot(target: StreamTarget, headSeq: Int) {
                snapshotLoaders.forEach { it.load(target, headSeq) }
            }

            override suspend fun onEvent(event: EventOut) {
                log.add(event)
                eventAppliers.forEach { it.apply(event) }
                mutableEvents.tryEmit(event)
            }

            override suspend fun onReset() {
                cache.clear()
            }
        }

    private companion object {
        const val EVENT_BUFFER = 64
    }
}
