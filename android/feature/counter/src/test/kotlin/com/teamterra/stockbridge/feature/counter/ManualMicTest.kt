package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.feature.counter.data.AlertTicket
import com.teamterra.stockbridge.feature.counter.data.MicStart
import com.teamterra.stockbridge.feature.counter.speech.SpeechEvent
import com.teamterra.stockbridge.feature.counter.speech.StopReason
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Manual's hold-to-talk opens the mic only through the gate, after the server's yes (task 21, the 20b rule). */
@OptIn(ExperimentalCoroutinesApi::class)
class ManualMicTest {
    private val ticket = AlertTicket("u1", "shop-1", "https://api.test", "login")

    private class Engine(private val words: String?) : OneShotEngine {
        var opened = 0
        var released = 0
        private var finish: (() -> Unit)? = null

        override fun release() {
            released++
            finish?.invoke()
        }

        override fun events(): Flow<SpeechEvent> = callbackFlow {
            opened++
            trySend(SpeechEvent.Ready(com.teamterra.stockbridge.feature.counter.speech.EngineLabel.OnDevice))
            finish = {
                words?.let { trySend(SpeechEvent.Final(it)) }
                close()
            }
            awaitClose { finish = null }
        }
    }

    @Test
    fun noServerYesNoMic() = runTest {
        val engine = Engine("do maggi")
        val states = mutableListOf<MicState>()
        val mic =
            ManualMic(backgroundScope, { MicStart.Blocked(StopReason.NoConsent) }, { true }, { engine }, { states += it }, { _, _ -> })
        mic.press()
        runCurrent()
        assertEquals(0, engine.opened)
        assertEquals(MicState.Blocked(StopReason.NoConsent), states.last())
    }

    @Test
    fun releasedWhileTheServerIsAskedTheMicNeverOpens() = runTest {
        val engine = Engine("do maggi")
        val answer = CompletableDeferred<MicStart>()
        val mic = ManualMic(backgroundScope, { answer.await() }, { true }, { engine }, {}, { _, _ -> })
        mic.press()
        runCurrent()
        mic.release()
        answer.complete(MicStart.Allowed(ticket))
        runCurrent()
        assertEquals(0, engine.opened)
    }

    @Test
    fun aNewSessionAfterTheYesNeverOpensTheMic() = runTest {
        val engine = Engine("do maggi")
        val mic = ManualMic(backgroundScope, { MicStart.Allowed(ticket) }, { false }, { engine }, {}, { _, _ -> })
        mic.press()
        runCurrent()
        assertEquals(0, engine.opened)
    }

    @Test
    fun pressSpeakReleaseDeliversTheWords() = runTest {
        val engine = Engine("do maggi aur ek lays")
        val heard = mutableListOf<String>()
        val states = mutableListOf<MicState>()
        val mic = ManualMic(backgroundScope, { MicStart.Allowed(ticket) }, { true }, { engine }, { states += it }, { w, _ -> heard += w })
        mic.press()
        runCurrent()
        assertEquals(1, engine.opened)
        assertTrue(states.contains(MicState.Listening()))
        mic.release()
        runCurrent()
        assertEquals(1, engine.released)
        assertEquals(listOf("do maggi aur ek lays"), heard)
        assertEquals(MicState.Idle, states.last())
    }
}
