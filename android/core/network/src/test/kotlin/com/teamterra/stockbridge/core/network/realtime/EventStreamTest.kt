package com.teamterra.stockbridge.core.network.realtime

import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.auth.SessionEvents
import com.teamterra.stockbridge.core.network.auth.SignOut
import com.teamterra.stockbridge.core.network.di.stockbridgeHttpClient
import com.teamterra.stockbridge.core.testing.EventFixtures
import com.teamterra.stockbridge.core.testing.FakeCursorStore
import com.teamterra.stockbridge.core.testing.FakeTokenStore
import com.teamterra.stockbridge.core.testing.testSession
import java.util.Collections
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EventStreamTest {
    private lateinit var server: FakeStreamServer
    private lateinit var tokens: FakeTokenStore
    private val cursors = FakeCursorStore()
    private val sessionEvents = SessionEvents()
    private val target = StreamTarget.Shop("shop-1")

    @Before
    fun setUp() {
        server = FakeStreamServer()
        tokens = FakeTokenStore(testSession(server.baseUrl))
    }

    @After
    fun tearDown() {
        server.close()
    }

    private val key get() = cursorKey(server.baseUrl, "user-1", target)

    private fun stream(silenceMs: Long = 5_000, backoff: Backoff = Backoff(baseMs = 20, maxMs = 50)) = EventStream(
        client = stockbridgeHttpClient(tokens, sessionEvents, connectTimeoutMs = 2_000, requestTimeoutMs = 300),
        tokenStore = tokens,
        cursorStore = cursors,
        sessionEvents = sessionEvents,
        backoff = backoff,
        silenceTimeoutMs = silenceMs
    )

    /**
     * A backoff far longer than any test, so a Waiting state holds until the test ends it with [endWait].
     * Tests that assert on Waiting use it: a 20 ms wait can pass before a slow CI runner looks (the old flake).
     */
    private val heldBackoff = Backoff(baseMs = 60_000, maxMs = 60_000)

    /** Ends the current backoff wait. The wake can land before the stream listens, so it repeats until the state moves. */
    private suspend fun EventStream.endWait(waiting: StreamState.Waiting) {
        withTimeout(FakeStreamServer.TIMEOUT_MS) {
            while (state.value == waiting) {
                retryNow()
                kotlinx.coroutines.delay(10)
            }
        }
    }

    /** Waits until the handler has recorded at least [count] calls (state changes can run ahead of the handler). */
    private suspend fun RecordingHandler.awaitCalls(count: Int) {
        withTimeout(FakeStreamServer.TIMEOUT_MS) { while (calls.size < count) kotlinx.coroutines.delay(5) }
    }

    /** Records what the stream asks the app to do. */
    private class RecordingHandler(private val snapshotGate: CompletableDeferred<Unit>? = null) : StreamHandler {
        val calls: MutableList<String> = Collections.synchronizedList(mutableListOf())

        override suspend fun onSnapshot(target: StreamTarget, headSeq: Int) {
            calls += "snapshot:$headSeq"
            snapshotGate?.await()
        }

        override suspend fun onEvent(event: EventOut) {
            calls += "event:${event.seq}"
        }

        override suspend fun onReset() {
            calls += "reset"
        }
    }

    private suspend fun EventStream.awaitState(predicate: (StreamState) -> Boolean): StreamState =
        withTimeout(FakeStreamServer.TIMEOUT_MS) { state.first(predicate) }

    private fun authOf(text: String) = StockbridgeJson.parseToJsonElement(text).jsonObject

    @Test
    fun firstConnectSendsAuthWithoutCursorAndLoadsASnapshot() = runBlocking {
        val conn = server.accept()
        val handler = RecordingHandler()
        val stream = stream()
        val job = launch(Dispatchers.IO) { stream.run(target, handler) }

        val auth = authOf(conn.nextMessage())
        assertEquals("auth", auth["type"]!!.jsonPrimitive.content)
        assertEquals("test-token", auth["token"]!!.jsonPrimitive.content)
        assertTrue(auth["last_seq"] == null || auth["last_seq"].toString() == "null")

        conn.send(EventFixtures.ready(40))
        stream.awaitState { it is StreamState.Live }
        assertEquals(listOf("snapshot:40"), handler.calls.toList())
        assertEquals(StreamCursor(40, EventFixtures.ROUTE), cursors.cursors[key])
        job.cancel()
    }

    @Test
    fun eventsDuringASnapshotWaitAndThoseItCoversAreSkipped() = runBlocking {
        val conn = server.accept()
        val gate = CompletableDeferred<Unit>()
        val handler = RecordingHandler(gate)
        val stream = stream()
        val job = launch(Dispatchers.IO) { stream.run(target, handler) }
        conn.nextMessage()

        conn.send(EventFixtures.resync(50), EventFixtures.event(50), EventFixtures.event(51))
        // Syncing is set just before the handler is called, so wait for the handler itself (the CI flake).
        handler.awaitCalls(1)
        assertTrue(stream.state.value is StreamState.Syncing)
        assertEquals(listOf("snapshot:50"), handler.calls.toList())
        gate.complete(Unit)

        withTimeout(FakeStreamServer.TIMEOUT_MS) { while (cursors.cursors[key]?.seq != 51) kotlinx.coroutines.delay(10) }
        assertEquals(listOf("snapshot:50", "event:51"), handler.calls.toList())
        job.cancel()
    }

    @Test
    fun resumeSendsTheCursorAndAppliesTheReplayWithoutASnapshot() = runBlocking {
        cursors.cursors[key] = StreamCursor(10, EventFixtures.ROUTE)
        val conn = server.accept()
        val handler = RecordingHandler()
        val stream = stream()
        val job = launch(Dispatchers.IO) { stream.run(target, handler) }

        val auth = authOf(conn.nextMessage())
        assertEquals(10, auth["last_seq"]!!.jsonPrimitive.int)
        assertEquals(EventFixtures.ROUTE, auth["route_id"]!!.jsonPrimitive.content)

        conn.send(EventFixtures.event(12), EventFixtures.event(15), EventFixtures.ready(20))
        stream.awaitState { it is StreamState.Live }
        assertEquals(listOf("event:12", "event:15"), handler.calls.toList())
        assertEquals(20, cursors.cursors[key]?.seq)
        job.cancel()
    }

    @Test
    fun aDropReconnectsAndResumesFromTheLastAppliedSeq() = runBlocking {
        val first = server.accept()
        val second = server.accept()
        val handler = RecordingHandler()
        val stream = stream()
        val job = launch(Dispatchers.IO) { stream.run(target, handler) }

        first.nextMessage()
        first.send(EventFixtures.ready(5), EventFixtures.event(6), EventFixtures.event(9))
        withTimeout(FakeStreamServer.TIMEOUT_MS) { while (cursors.cursors[key]?.seq != 9) kotlinx.coroutines.delay(10) }
        first.close(1013, "too slow")

        val auth = authOf(second.nextMessage())
        assertEquals(9, auth["last_seq"]!!.jsonPrimitive.int)
        second.send(EventFixtures.ready(9))
        stream.awaitState { it is StreamState.Live && it.headSeq == 9 }
        assertEquals(listOf("snapshot:5", "event:6", "event:9"), handler.calls.toList())
        job.cancel()
    }

    /** The delivery app's stream (task 25): the route socket, a drop, then the server asks for a resync. */
    @Test
    fun theRouteStreamReconnectsOnItsPathAndAResyncLoadsTheRouteAgain() = runBlocking {
        val route = StreamTarget.Route(EventFixtures.ROUTE)
        val routeKey = cursorKey(server.baseUrl, "user-1", route)
        val first = server.accept()
        val second = server.accept()
        val handler = RecordingHandler()
        val stream = stream()
        val job = launch(Dispatchers.IO) { stream.run(route, handler) }

        first.nextMessage()
        assertEquals("/v1/ws/route/${EventFixtures.ROUTE}", server.server.takeRequest().url.encodedPath)
        first.send(EventFixtures.ready(3), EventFixtures.event(4, type = "route.updated", entityId = "plan-1"))
        withTimeout(FakeStreamServer.TIMEOUT_MS) { while (cursors.cursors[routeKey]?.seq != 4) kotlinx.coroutines.delay(10) }
        first.close(1001, "going away")

        // Back on the same path with the cursor; the server is too far ahead to replay, so the plan is read again.
        val auth = authOf(second.nextMessage())
        assertEquals(4, auth["last_seq"]!!.jsonPrimitive.int)
        assertEquals("/v1/ws/route/${EventFixtures.ROUTE}", server.server.takeRequest().url.encodedPath)
        second.send(EventFixtures.resync(12))
        stream.awaitState { it is StreamState.Live && it.headSeq == 12 }
        assertEquals(listOf("snapshot:3", "event:4", "snapshot:12"), handler.calls.toList())
        assertEquals(12, cursors.cursors[routeKey]?.seq)
        job.cancel()
    }

    @Test
    fun signInAgainStopsTheStreamAndReportsSignOut() = runBlocking {
        val conn = server.accept()
        val stream = stream()
        val signOut = async(Dispatchers.IO) { withTimeout(FakeStreamServer.TIMEOUT_MS) { sessionEvents.signOuts.first() } }
        val job = launch(Dispatchers.IO) { stream.run(target, RecordingHandler()) }
        conn.nextMessage()
        conn.close(CloseCodes.SIGN_IN_AGAIN, "token_expired")

        assertEquals(StreamState.Stopped(StopReason.SignedOut), stream.awaitState { it is StreamState.Stopped })
        assertEquals(SignOut("ws_4401", "test-token"), signOut.await())
        job.join()
    }

    @Test
    fun noAccessStopsWithoutRetrying() = runBlocking {
        val conn = server.accept()
        val stream = stream()
        val job = launch(Dispatchers.IO) { stream.run(target, RecordingHandler()) }
        conn.nextMessage()
        conn.close(CloseCodes.NOT_FOUND, "not_found")
        assertEquals(StreamState.Stopped(StopReason.NoAccess), stream.awaitState { it is StreamState.Stopped })
        job.join()
        assertEquals(1, server.server.requestCount)
    }

    @Test
    fun silenceLongerThanTwoPingsReconnects() = runBlocking {
        val first = server.accept()
        val second = server.accept()
        val stream = stream(silenceMs = 300)
        val job = launch(Dispatchers.IO) { stream.run(target, RecordingHandler()) }
        first.nextMessage()
        first.send(EventFixtures.ready(3))
        // No more frames: the watchdog gives up after 300 ms and the client opens a second socket.
        val auth = authOf(second.nextMessage())
        assertEquals(3, auth["last_seq"]!!.jsonPrimitive.int)
        job.cancel()
    }

    @Test
    fun theStreamOutlivesTheHttpRequestTimeout() = runBlocking {
        val conn = server.accept()
        val stream = stream()
        val job = launch(Dispatchers.IO) { stream.run(target, RecordingHandler()) }
        conn.nextMessage()
        conn.send(EventFixtures.ready(1))
        stream.awaitState { it is StreamState.Live }
        withContext(Dispatchers.IO) { Thread.sleep(800) }
        conn.send(EventFixtures.event(2))
        withTimeout(FakeStreamServer.TIMEOUT_MS) { while (cursors.cursors[key]?.seq != 2) kotlinx.coroutines.delay(10) }
        assertEquals(1, server.server.requestCount)
        job.cancel()
    }

    @Test
    fun demoResetClearsAndSnapshotsAgain() = runBlocking {
        val conn = server.accept()
        val handler = RecordingHandler()
        val stream = stream()
        val job = launch(Dispatchers.IO) { stream.run(target, handler) }
        conn.nextMessage()
        conn.send(EventFixtures.ready(7), EventFixtures.event(8, type = "demo.reset"))
        withTimeout(FakeStreamServer.TIMEOUT_MS) { while (handler.calls.size < 4) kotlinx.coroutines.delay(10) }
        assertEquals(listOf("snapshot:7", "event:8", "reset", "snapshot:8"), handler.calls.toList())
        assertEquals(8, cursors.cursors[key]?.seq)
        assertEquals(StreamState.Live(8), stream.awaitState { it == StreamState.Live(8) })
        job.cancel()
    }

    @Test
    fun noSessionStopsAtOnce() = runBlocking {
        tokens.clear()
        val stream = stream()
        stream.run(target, RecordingHandler())
        assertEquals(StreamState.Stopped(StopReason.NoSession), stream.state.value)
        assertNull(cursors.cursors[key])
    }

    @Test
    fun anEventTheAppCannotReadLoadsASnapshotInsteadOfBeingSkipped() = runBlocking {
        val conn = server.accept()
        val handler = RecordingHandler()
        val stream = stream()
        val job = launch(Dispatchers.IO) { stream.run(target, handler) }
        conn.nextMessage()
        conn.send(EventFixtures.ready(7), EventFixtures.event(8, type = "brand.new.kind"), EventFixtures.event(9))
        withTimeout(FakeStreamServer.TIMEOUT_MS) { while (cursors.cursors[key]?.seq != 9) kotlinx.coroutines.delay(10) }
        assertEquals(listOf("snapshot:7", "snapshot:8", "event:9"), handler.calls.toList())
        job.cancel()
    }

    @Test
    fun aSnapshotThatHangsDropsTheConnectionAndRetries() = runBlocking {
        val first = server.accept()
        val second = server.accept()
        val handler = RecordingHandler(snapshotGate = CompletableDeferred())
        val stream =
            EventStream(
                client = stockbridgeHttpClient(tokens, sessionEvents, connectTimeoutMs = 2_000, requestTimeoutMs = 300),
                tokenStore = tokens,
                cursorStore = cursors,
                sessionEvents = sessionEvents,
                backoff = Backoff(baseMs = 20, maxMs = 50),
                snapshotTimeoutMs = 200
            )
        val job = launch(Dispatchers.IO) { stream.run(target, handler) }
        first.nextMessage()
        first.send(EventFixtures.ready(5))
        second.nextMessage()
        assertNull(cursors.cursors[key])
        job.cancel()
    }

    @Test
    fun aServerThatKeepsAskingForAnImmediateReconnectGetsBackoff() = runBlocking {
        val first = server.accept()
        val second = server.accept()
        val third = server.accept()
        val stream = stream(backoff = heldBackoff)
        val job = launch(Dispatchers.IO) { stream.run(target, RecordingHandler()) }
        first.nextMessage()
        first.close(CloseCodes.ACCESS_CHANGED, "access_changed")
        second.nextMessage()
        second.close(CloseCodes.ACCESS_CHANGED, "access_changed")
        val waiting = stream.awaitState { it is StreamState.Waiting } as StreamState.Waiting
        assertEquals(0, waiting.attempt)
        stream.endWait(waiting)
        third.nextMessage()
        job.cancel()
    }

    /** p18 review note: a handler that fails after Live must not reset the backoff, and repeats must show. */
    @Test
    fun aHandlerThatKeepsFailingOnOneEventBacksOffAndIsShown() = runBlocking {
        val conns = List(4) { server.accept() }
        val failing =
            object : StreamHandler {
                override suspend fun onSnapshot(target: StreamTarget, headSeq: Int) = Unit

                override suspend fun onEvent(event: EventOut): Unit = error("can't apply ${event.seq}")

                override suspend fun onReset() = Unit
            }
        val stream = stream(backoff = heldBackoff)
        val waits = mutableListOf<StreamState.Waiting>()
        val job = launch(Dispatchers.IO) { stream.run(target, failing) }
        for (conn in conns.take(3)) {
            conn.nextMessage()
            conn.send(EventFixtures.ready(10), EventFixtures.event(11))
            // Each Waiting holds until the test ends it, so none can be missed.
            val waiting = stream.awaitState { it is StreamState.Waiting && it.attempt == waits.size } as StreamState.Waiting
            waits += waiting
            stream.endWait(waiting)
        }
        conns[3].nextMessage()
        job.cancel()
        val attempts = waits.map { it.attempt }
        assertEquals(listOf(0, 1, 2), attempts.take(3)) // never reset to 0 after going live
        assertEquals(listOf(false, false, true), waits.take(3).map { it.applyFailed })
        assertNull(cursors.cursors[key]?.takeIf { it.seq > 10 }) // the event was never skipped
    }
}
