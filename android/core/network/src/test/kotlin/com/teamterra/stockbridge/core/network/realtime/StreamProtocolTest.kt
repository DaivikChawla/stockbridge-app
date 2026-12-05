package com.teamterra.stockbridge.core.network.realtime

import com.teamterra.stockbridge.core.model.api.EventType
import com.teamterra.stockbridge.core.testing.EventFixtures
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamProtocolTest {
    @Test
    fun parsesControlFrames() {
        assertEquals(ServerFrame.Ready(4, "route-1"), StreamProtocol.parse(EventFixtures.ready(4)))
        assertEquals(ServerFrame.Resync(9, "route-1"), StreamProtocol.parse(EventFixtures.resync(9)))
        assertEquals(ServerFrame.Ping(2, "route-1"), StreamProtocol.parse(EventFixtures.ping(2)))
        assertEquals(ServerFrame.Pong, StreamProtocol.parse("""{"type":"pong"}"""))
    }

    @Test
    fun parsesAnEvent() {
        val frame = StreamProtocol.parse(EventFixtures.event(12, type = "request.created"))
        assertTrue(frame is ServerFrame.Event)
        frame as ServerFrame.Event
        assertEquals(12, frame.event.seq)
        assertEquals(EventType.REQUEST_CREATED, frame.event.type)
    }

    @Test
    fun unknownTypesAndBrokenJsonAreSkippedNotFatal() {
        assertEquals(ServerFrame.Undecodable(3), StreamProtocol.parse(EventFixtures.event(3, type = "new.kind")))
        assertTrue(StreamProtocol.parse("not json") is ServerFrame.Unknown)
        assertTrue(StreamProtocol.parse("""{"type":"later"}""") is ServerFrame.Unknown)
    }

    @Test
    fun authMessageCarriesTheCursor() {
        assertEquals(
            """{"token":"t","last_seq":7,"route_id":"r","type":"auth"}""",
            StreamProtocol.authMessage("t", StreamCursor(7, "r"))
        )
        assertEquals("""{"token":"t","type":"auth"}""", StreamProtocol.authMessage("t", null))
    }

    @Test
    fun closeCodesMapToActions() {
        assertEquals(CloseAction.SignIn, CloseCodes.action(4401))
        assertEquals(CloseAction.Stop, CloseCodes.action(4403))
        assertEquals(CloseAction.Stop, CloseCodes.action(4404))
        assertEquals(CloseAction.Stop, CloseCodes.action(4400))
        assertEquals(CloseAction.ReconnectNow, CloseCodes.action(4001))
        assertEquals(CloseAction.ReconnectNow, CloseCodes.action(1013))
        assertEquals(CloseAction.Reconnect, CloseCodes.action(4408))
        assertEquals(CloseAction.Reconnect, CloseCodes.action(null))
    }

    @Test
    fun backoffGrowsAndStaysUnderTheCap() {
        val backoff = Backoff(baseMs = 1_000, maxMs = 30_000, random = Random(1))
        val delays = (0..10).map(backoff::delayFor)
        assertTrue(delays[0] in 500..1_000)
        assertTrue(delays[3] in 4_000..8_000)
        assertTrue(delays.all { it <= 30_000 })
        assertTrue(delays.last() >= 15_000)
    }

    @Test
    fun webSocketUrlSwapsTheScheme() {
        assertEquals(
            "wss://api.example/v1/ws/shop/1",
            com.teamterra.stockbridge.core.network.webSocketUrl("https://api.example/", "/v1/ws/shop/1")
        )
        assertEquals(
            "ws://10.0.2.2:8000/v1/ws/route/2",
            com.teamterra.stockbridge.core.network.webSocketUrl("http://10.0.2.2:8000", "/v1/ws/route/2")
        )
    }
}
