package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.feature.counter.speech.StopReason
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class MicGateTest {
    /** Each check waits for the test to answer it, like a slow server. */
    private val answers = ArrayDeque<CompletableDeferred<StopReason?>>()
    private var opened = 0
    private val blocked = mutableListOf<StopReason>()

    private fun TestScope.gate() = MicGate(
        backgroundScope,
        check = { CompletableDeferred<StopReason?>().also { answers.addLast(it) }.await() },
        blocked = { blocked += it },
        listen = {
            opened++
            awaitCancellation()
        }
    )

    @Test
    fun pauseThenResumeNeverOpensTheMicBeforeTheServerAnswers() = runTest {
        val gate = gate()
        gate.open() // Start: the server is asked
        runCurrent()
        gate.pause()
        gate.open() // Resume while the first check is still on its way
        runCurrent()
        assertEquals("nothing opens while the server hasn't answered", 0, opened)
        assertEquals("Resume asked the server again", 2, answers.size)
        answers[0].complete(null) // the first, cancelled check answers late
        runCurrent()
        assertEquals("a cancelled check never opens the mic", 0, opened)
        answers[1].complete(null)
        runCurrent()
        assertEquals(1, opened)
        assertEquals(MicGate.Phase.Open, gate.phase)
    }

    @Test
    fun everyResumeAsksTheServerAgain() = runTest {
        val gate = gate()
        gate.open()
        runCurrent()
        answers[0].complete(null)
        runCurrent()
        assertEquals(1, opened)
        gate.pause()
        gate.open()
        runCurrent()
        assertEquals(1, opened)
        assertEquals(MicGate.Phase.Checking, gate.phase)
        answers[1].complete(null)
        runCurrent()
        assertEquals(2, opened)
    }

    @Test
    fun aNoOrNoAnswerNeverOpensTheMic() = runTest {
        val gate = gate()
        gate.open()
        runCurrent()
        answers[0].complete(StopReason.ConsentUnverified)
        runCurrent()
        assertEquals(0, opened)
        assertEquals(listOf(StopReason.ConsentUnverified), blocked)
        assertEquals(MicGate.Phase.Off, gate.phase)
    }

    @Test
    fun stopDuringTheCheckNeverOpensTheMic() = runTest {
        val gate = gate()
        gate.open()
        runCurrent()
        gate.close()
        answers[0].complete(null)
        runCurrent()
        assertEquals(0, opened)
        assertEquals(MicGate.Phase.Off, gate.phase)
    }
}
