package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.feature.counter.speech.SpeechEvent
import com.teamterra.stockbridge.feature.counter.speech.StopReason
import com.teamterra.stockbridge.feature.counter.speech.closedAs
import io.ktor.websocket.CloseReason
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the speech socket's end is read (issue #56): a broken connection must never throw out of the engine. */
@OptIn(ExperimentalCoroutinesApi::class)
class SocketCloseTest {
    private fun closed(code: Int) = CompletableDeferred<CloseReason?>(CloseReason(code.toShort(), ""))

    @Test
    fun aDroppedNetworkHandsOverToThePhonesRecognizer() = runTest {
        val broken = CompletableDeferred<CloseReason?>().apply { completeExceptionally(IOException("connection reset")) }
        assertTrue(closedAs(broken) is SpeechEvent.Fallback)
    }

    @Test
    fun aCancelledSocketHandsOverToo() = runTest {
        val cancelled = CompletableDeferred<CloseReason?>().apply { cancel() }
        assertTrue(closedAs(cancelled) is SpeechEvent.Fallback)
    }

    @Test
    fun aCleanCloseHandsOverRatherThanEndingSilently() = runTest {
        assertTrue(closedAs(closed(1000)) is SpeechEvent.Fallback)
        assertTrue(closedAs(CompletableDeferred(null)) is SpeechEvent.Fallback)
        assertTrue("no session was ever opened", closedAs(null) is SpeechEvent.Fallback)
    }

    @Test
    fun theServersOwnRefusalsStopListening() = runTest {
        assertEquals(SpeechEvent.Stopped(StopReason.SignedOut), closedAs(closed(4401)))
        assertEquals(SpeechEvent.Stopped(StopReason.NoConsent), closedAs(closed(4403)))
        assertEquals(SpeechEvent.Stopped(StopReason.NotAllowedHere), closedAs(closed(4404)))
    }

    @Test
    fun aReasonThatNeverComesIsNotWaitedForLong() = runTest {
        assertTrue(closedAs(CompletableDeferred()) is SpeechEvent.Fallback)
    }

    @Test
    fun stoppingTheCounterMeanwhileIsStillACancellation() = runTest {
        var answered = false
        val job =
            launch {
                closedAs(CompletableDeferred())
                answered = true
            }
        runCurrent()
        job.cancel()
        runCurrent()
        assertFalse(answered)
    }
}
