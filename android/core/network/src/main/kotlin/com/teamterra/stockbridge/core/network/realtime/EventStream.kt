package com.teamterra.stockbridge.core.network.realtime

import com.teamterra.stockbridge.core.model.api.EventType
import com.teamterra.stockbridge.core.network.auth.SessionEvents
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.webSocketUrl
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The live event stream for one shop or route (ARCHITECTURE sections 5.1 and 5.4).
 *
 * - The first message is `auth` with the token and the last applied `seq` and its `route_id`.
 * - On a resume the server replays the gap, then sends `ready`. On a first connect, or on `resync`, the handler
 *   loads REST state while live frames queue; queued events at or below the snapshot's `head_seq` are skipped.
 * - The cursor moves only after the handler has applied an event or a snapshot, so a crash replays, never skips.
 * - Server close codes decide what happens next ([CloseCodes]); network drops retry with [Backoff].
 * - No frame for [silenceTimeoutMs] (two missed 15 s pings) counts as a dead connection: reconnect.
 * - A snapshot that takes longer than [snapshotTimeoutMs] drops the connection and retries with backoff.
 * - An event the app can't read triggers a snapshot at its `seq`, never a silent skip.
 */
class EventStream(
    private val client: HttpClient,
    private val tokenStore: TokenStore,
    private val cursorStore: CursorStore,
    private val sessionEvents: SessionEvents,
    private val backoff: Backoff = Backoff(),
    private val silenceTimeoutMs: Long = DEFAULT_SILENCE_TIMEOUT_MS,
    private val snapshotTimeoutMs: Long = DEFAULT_SNAPSHOT_TIMEOUT_MS,
    // Monotonic, so a wall-clock change can't fake or hide a silence.
    private val clock: () -> Long = { System.nanoTime() / NANOS_PER_MILLI }
) {
    private val mutableState = MutableStateFlow<StreamState>(StreamState.Idle)
    val state: StateFlow<StreamState> = mutableState.asStateFlow()

    private val wake = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    @Volatile private var generation = 0

    /** Cuts a backoff wait short, for example when the network comes back. */
    fun retryNow() {
        wake.tryEmit(Unit)
    }

    /** Runs until cancelled or stopped by the server. Call it from a coroutine tied to the app's foreground. */
    suspend fun run(target: StreamTarget, handler: StreamHandler) {
        val run = ++generation
        var attempt = 0
        var quickRetryUsed = false
        var failedSeq: Int? = null
        var sameFailures = 0
        try {
            while (true) {
                val session = tokenStore.current()
                if (session == null) {
                    mutableState.value = StreamState.Stopped(StopReason.NoSession)
                    return
                }
                mutableState.value = StreamState.Connecting(attempt)
                val outcome = connectOnce(session, target, handler)
                if (outcome.failedSeq != null) {
                    // The handler threw on an event: back off (never reset), and count repeats of the same one.
                    sameFailures = if (outcome.failedSeq == failedSeq) sameFailures + 1 else 1
                    failedSeq = outcome.failedSeq
                } else if (outcome.reachedLive) {
                    attempt = 0
                    quickRetryUsed = false
                    failedSeq = null
                    sameFailures = 0
                }
                when (CloseCodes.action(outcome.closeCode)) {
                    CloseAction.SignIn -> {
                        sessionEvents.signedOut("ws_${outcome.closeCode}", session.token)
                        mutableState.value = StreamState.Stopped(StopReason.SignedOut)
                        return
                    }

                    CloseAction.Stop -> {
                        val reason =
                            if (outcome.closeCode == CloseCodes.BAD_FIRST_MESSAGE) StopReason.BadHandshake else StopReason.NoAccess
                        mutableState.value = StreamState.Stopped(reason)
                        return
                    }

                    // One immediate retry; if the server keeps closing before the stream goes live, back off.
                    CloseAction.ReconnectNow if !quickRetryUsed -> quickRetryUsed = true

                    CloseAction.ReconnectNow, CloseAction.Reconnect -> {
                        val wait = backoff.delayFor(attempt)
                        mutableState.value =
                            StreamState.Waiting(attempt, wait, outcome.closeCode, applyFailed = sameFailures >= APPLY_FAILURES_SHOWN)
                        withTimeoutOrNull(wait) { wake.first() }
                        attempt++
                    }
                }
            }
        } finally {
            // A newer run may already own the state (stop() then start()); only the latest run resets it.
            if (run == generation && mutableState.value !is StreamState.Stopped) mutableState.value = StreamState.Idle
        }
    }

    private class Outcome(val closeCode: Int?, val reachedLive: Boolean, val failedSeq: Int?)

    /** What one connection got to, kept even when it ends in an exception. */
    private class Progress {
        @Volatile var live = false

        @Volatile var failedSeq: Int? = null
    }

    private suspend fun connectOnce(session: StoredSession, target: StreamTarget, handler: StreamHandler): Outcome {
        val progress = Progress()
        var closeCode: Int? = null
        try {
            client.webSocket(urlString = webSocketUrl(session.baseUrl, target.path)) {
                val key = cursorKey(session.baseUrl, session.userId, target)
                Session(this, key, target, handler, progress).run(session.token)
                closeCode = withTimeoutOrNull(CLOSE_REASON_WAIT_MS) { closeReason.await() }?.code?.toInt()
            }
        } catch (_: Exception) {
            // Our own cancellation ends the run; a socket's internal cancellation is just a drop.
            currentCoroutineContext().ensureActive()
            // A network drop, a refused connection, or a handler failure: the cursor has not moved past
            // anything unapplied, so reconnecting resumes cleanly.
        }
        return Outcome(closeCode, progress.live, progress.failedSeq)
    }

    /** One open socket: reads frames into a queue and applies them in order. */
    private inner class Session(
        private val socket: DefaultClientWebSocketSession,
        private val key: String,
        private val target: StreamTarget,
        private val handler: StreamHandler,
        private val progress: Progress
    ) {
        private var cursor: StreamCursor? = null
        private var floorSeq = Int.MIN_VALUE

        /** Returns whether the stream reached Live. */
        suspend fun run(token: String): Boolean {
            cursor = cursorStore.read(key)
            val resuming = cursor != null
            socket.send(Frame.Text(StreamProtocol.authMessage(token, cursor)))

            val frames = Channel<ServerFrame>(FRAME_BUFFER)
            val lastSeen = AtomicLong(clock())
            val reader =
                socket.launch {
                    try {
                        for (frame in socket.incoming) {
                            lastSeen.set(clock())
                            if (frame is Frame.Text) frames.send(StreamProtocol.parse(frame.readText()))
                        }
                    } finally {
                        frames.close()
                    }
                }
            val watchdog =
                socket.launch {
                    while (true) {
                        delay(silenceTimeoutMs / WATCHDOG_TICKS)
                        if (clock() - lastSeen.get() > silenceTimeoutMs) {
                            frames.close()
                            return@launch
                        }
                    }
                }

            var reachedLive = false
            try {
                for (frame in frames) {
                    when (frame) {
                        is ServerFrame.Ready -> {
                            if (resuming && cursor?.routeId == frame.routeId) {
                                commit(frame.headSeq, frame.routeId)
                            } else {
                                snapshot(frame.headSeq, frame.routeId)
                            }
                            mutableState.value = StreamState.Live(frame.headSeq)
                            reachedLive = true
                            progress.live = true
                        }

                        is ServerFrame.Resync -> {
                            snapshot(frame.headSeq, frame.routeId)
                            mutableState.value = StreamState.Live(frame.headSeq)
                            reachedLive = true
                            progress.live = true
                        }

                        is ServerFrame.Event -> applyEvent(frame)

                        is ServerFrame.Undecodable -> {
                            val seq = maxOf(frame.seq ?: Int.MIN_VALUE, cursor?.seq ?: Int.MIN_VALUE)
                            if (seq > floorSeq) {
                                snapshot(seq, cursor?.routeId)
                                if (reachedLive) mutableState.value = StreamState.Live(seq)
                            }
                        }

                        is ServerFrame.Ping -> {
                            val current = cursor
                            if (current != null && current.routeId == frame.routeId && frame.headSeq > current.seq) {
                                commit(frame.headSeq, frame.routeId)
                            }
                            if (reachedLive) mutableState.value = StreamState.Live(frame.headSeq)
                        }

                        ServerFrame.Pong, is ServerFrame.Unknown -> Unit
                    }
                }
            } finally {
                watchdog.cancel()
                reader.cancel()
            }
            return reachedLive
        }

        private suspend fun applyEvent(frame: ServerFrame.Event) {
            val event = frame.event
            if (event.seq <= floorSeq) return
            try {
                handler.onEvent(event)
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                progress.failedSeq = event.seq
                throw e
            }
            if (event.type == EventType.DEMO_RESET) {
                cursorStore.clear(key)
                handler.onReset()
                snapshot(event.seq, cursor?.routeId)
                mutableState.value = StreamState.Live(event.seq)
            } else {
                commit(event.seq, cursor?.routeId)
            }
        }

        private suspend fun snapshot(headSeq: Int, routeId: String?) {
            mutableState.value = StreamState.Syncing(headSeq)
            withTimeoutOrNull(snapshotTimeoutMs) { handler.onSnapshot(target, headSeq) }
                ?: throw SnapshotTimeout(headSeq)
            floorSeq = headSeq
            commit(headSeq, routeId)
        }

        private suspend fun commit(seq: Int, routeId: String?) {
            val next = StreamCursor(seq, routeId)
            cursor = next
            cursorStore.write(key, next)
        }
    }

    companion object {
        /** Two missed 15 s pings plus slack. */
        const val DEFAULT_SILENCE_TIMEOUT_MS = 35_000L
        const val DEFAULT_SNAPSHOT_TIMEOUT_MS = 30_000L
        private const val FRAME_BUFFER = 512
        private const val NANOS_PER_MILLI = 1_000_000L
        private const val WATCHDOG_TICKS = 7
        private const val CLOSE_REASON_WAIT_MS = 1_000L

        /** The same event failing this many times in a row is shown on the stream state. */
        const val APPLY_FAILURES_SHOWN = 3
    }
}

private class SnapshotTimeout(headSeq: Int) : IllegalStateException("Snapshot at seq $headSeq took too long")
