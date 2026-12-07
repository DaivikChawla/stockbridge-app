package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.core.testing.FakeTokenStore
import com.teamterra.stockbridge.core.testing.testSession
import com.teamterra.stockbridge.feature.counter.data.AlertTicket
import com.teamterra.stockbridge.feature.counter.speech.AudioSource
import com.teamterra.stockbridge.feature.counter.speech.SarvamSpeechEngine
import com.teamterra.stockbridge.feature.counter.speech.SpeechEvent
import com.teamterra.stockbridge.feature.counter.speech.StopReason
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Sarvam engine opens the mic only under the login the mic's consent was confirmed for. */
class SarvamBindingTest {
    private val base = "https://api.test"
    private val tokens = FakeTokenStore(testSession(base))
    private val yesFor = requireNotNull(AlertTicket.of(testSession(base)))
    private var calls = 0
    private var audioOpened = 0
    private val client = HttpClient(
        MockEngine {
            calls++
            respondError(HttpStatusCode.InternalServerError)
        }
    )
    private val audio = AudioSource { _ ->
        audioOpened++
        emptyFlow()
    }

    private fun engine() = SarvamSpeechEngine(client, tokens, "shop-1", "en", audio, bound = { AlertTicket.of(it) == yesFor })

    @Test
    fun anotherLoginBeforeTheEngineStartsNeverOpensTheMicOrTheSocket() = runTest {
        tokens.save(testSession(base).copy(token = "another-login"))
        val first = engine().events().first()
        assertEquals(SpeechEvent.Stopped(StopReason.SignedOut), first)
        assertEquals(0, calls)
        assertEquals(0, audioOpened)
    }

    @Test
    fun theCheckRightBeforeCaptureFailsOnAnotherLogin() = runTest {
        val e = engine()
        assertTrue(e.stillBound("test-token"))
        tokens.save(testSession(base).copy(token = "another-login"))
        assertFalse(e.stillBound("test-token"))
        assertFalse("the new login itself never got the yes", e.stillBound("another-login"))
    }
}

class SarvamSocketTest {
    /** Task 24: the socket goes to the bound login's own server, not to whichever server the app points at now. */
    @Test
    fun theSocketGoesToTheBoundLoginsServer() {
        val url = com.teamterra.stockbridge.feature.counter.speech.speechSocketUrl(testSession("https://bound.test/"), "shop-1")
        assertEquals("wss://bound.test/v1/ws/speech/shop-1", url)
        assertEquals(
            "ws://10.0.2.2:8000/v1/ws/speech/s",
            com.teamterra.stockbridge.feature.counter.speech.speechSocketUrl(testSession("http://10.0.2.2:8000"), "s")
        )
    }
}
