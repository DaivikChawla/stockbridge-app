package com.teamterra.stockbridge.core.data.realtime

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.teamterra.stockbridge.core.data.cache.CacheDao
import com.teamterra.stockbridge.core.data.network.NetworkMonitor
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.model.api.EventOut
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
 * ([targetFor]: the shop app picks its shop, the delivery app its route). Events go to [events] and the
 * debug log; reconnecting or regaining the network flushes the outbox.
 */
class RealtimeRepository(
    private val stream: EventStream,
    private val tokenStore: TokenStore,
    private val outbox: Outbox,
    private val cache: CacheDao,
    private val networkMonitor: NetworkMonitor,
    private val snapshotLoaders: Set<SnapshotLoader>,
    private val scope: CoroutineScope,
    val log: EventLog,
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
            networkMonitor.isOnline.drop(1).filter { it }.collect { outbox.flushNow() }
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
                mutableEvents.emit(event)
            }

            override suspend fun onReset() {
                cache.clear()
            }
        }

    private companion object {
        const val EVENT_BUFFER = 64
    }
}
