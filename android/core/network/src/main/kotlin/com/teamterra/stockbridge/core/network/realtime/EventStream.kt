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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong

/**
 * The live event stream for one shop or route (ARCHITECTURE sections 5.1 and 5.4).
 *
 * - The first message is `auth` with the token and the last applied `seq` and its `route_id`.
 * - On a resume the server replays the gap, then sends `ready`. On a first connect, or on `resync`, the handler
 *   loads REST state while live frames queue; queued events at or below the snapshot's `head_seq` are skipped.
 * - The cursor moves only after the handler has applied an event or a snapshot, so a crash replays, never skips.
 * - Server close codes decide what happens next ([CloseCodes]); network drops retry with [Backoff].
 * - No frame for [silenceTimeoutMs] (two missed 15 s pings) counts as a dead connection: reconnect.
 */
class EventStream(
    private val client: HttpClient,
    private val tokenStore: TokenStore,
    private val cursorStore: CursorStore,
    private val sessionEvents: SessionEvents,
    private val backoff: Backoff = Backoff(),
    private val silenceTimeoutMs: Long = DEFAULT_SILENCE_TIMEOUT_MS,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutableState = MutableStateFlow<StreamState>(StreamState.Idle)
    val state: StateFlow<StreamState> = mutableState.asStateFlow()

    /** Runs until cancelled or stopped by the server. Call it from a coroutine tied to the app's foreground. */
    suspend fun run(target: StreamTarget, handler: StreamHandler) {
        var attempt = 0
        try {
            while (true) {
                val session = tokenStore.current()
                if (session == null) {
                    mutableState.value = StreamState.Stopped(StopReason.NoSession)
                    return
                }
                mutableState.value = StreamState.Connecting(attempt)
                val outcome = connectOnce(session, target, handler)
                if (outcome.reachedLive) attempt = 0
                when (CloseCodes.action(outcome.closeCode)) {
                    CloseAction.SignIn -> {
                        sessionEvents.signedOut("ws_${outcome.closeCode}")
                        mutableState.value = StreamState.Stopped(StopReason.SignedOut)
                        return
                    }

                    CloseAction.Stop -> {
                        val reason =
                            if (outcome.closeCode == CloseCodes.BAD_FIRST_MESSAGE) StopReason.BadHandshake else StopReason.NoAccess
                        mutableState.value = StreamState.Stopped(reason)
                        return
                    }

                    CloseAction.ReconnectNow -> attempt = 0

                    CloseAction.Reconnect -> {
                        val wait = backoff.delayFor(attempt)
                        mutableState.value = StreamState.Waiting(attempt, wait, outcome.closeCode)
                        delay(wait)
                        attempt++
                    }
                }
            }
        } finally {
            if (mutableState.value !is StreamState.Stopped) mutableState.value = StreamState.Idle
        }
    }

    private class Outcome(val closeCode: Int?, val reachedLive: Boolean)

    private suspend fun connectOnce(session: StoredSession, target: StreamTarget, handler: StreamHandler): Outcome {
        var reachedLive = false
        var closeCode: Int? = null
        try {
            client.webSocket(urlString = webSocketUrl(session.baseUrl, target.path)) {
                val key = cursorKey(session.baseUrl, session.userId, target)
                val result = Session(this, key, target, handler).run(session.token)
                reachedLive = result
                closeCode = withTimeoutOrNull(CLOSE_REASON_WAIT_MS) { closeReason.await() }?.code?.toInt()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A network drop, a refused connection, or a handler failure: the cursor has not moved past
            // anything unapplied, so reconnecting resumes cleanly.
        }
        return Outcome(closeCode, reachedLive)
    }

    /** One open socket: reads frames into a queue and applies them in order. */
    private inner class Session(
        private val socket: DefaultClientWebSocketSession,
        private val key: String,
        private val target: StreamTarget,
        private val handler: StreamHandler,
    ) {
        private var cursor: StreamCursor? = null
        private var floorSeq = Int.MIN_VALUE

        /** Returns whether the stream reached Live. */
        suspend fun run(token: String): Boolean {
            cursor = cursorStore.read(key)
            val resuming = cursor != null
            socket.send(Frame.Text(StreamProtocol.authMessage(token, cursor)))

            val frames = Channel<ServerFrame>(Channel.UNLIMITED)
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
                        }

                        is ServerFrame.Resync -> {
                            snapshot(frame.headSeq, frame.routeId)
                            mutableState.value = StreamState.Live(frame.headSeq)
                            reachedLive = true
                        }

                        is ServerFrame.Event -> applyEvent(frame)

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
            handler.onEvent(event)
            if (event.type == EventType.DEMO_RESET) {
                cursorStore.clear(key)
                handler.onReset()
                snapshot(event.seq, cursor?.routeId)
            } else {
                commit(event.seq, cursor?.routeId)
            }
        }

        private suspend fun snapshot(headSeq: Int, routeId: String?) {
            mutableState.value = StreamState.Syncing(headSeq)
            handler.onSnapshot(target, headSeq)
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
        private const val WATCHDOG_TICKS = 7
        private const val CLOSE_REASON_WAIT_MS = 1_000L
    }
}
