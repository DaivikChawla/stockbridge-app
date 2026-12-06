package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.feature.counter.speech.StopReason
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * The only way the counter opens the mic. Every Start and every Resume runs [check] (Android's permission and the
 * microphone consent confirmed by the server now) and then [listen] in **one** job, so the mic can't open before the
 * server has said yes for this start. Pause and Stop cancel that job: a check still on its way never leads to an open
 * mic, and a Resume asks the server again.
 *
 * Not thread-safe: call it from one thread (the service's main thread).
 */
class MicGate(
    private val scope: CoroutineScope,
    private val check: suspend () -> StopReason?,
    private val blocked: (StopReason) -> Unit,
    private val listen: suspend () -> Unit
) {
    enum class Phase { Off, Checking, Open, Paused }

    var phase: Phase = Phase.Off
        private set

    private var job: Job? = null

    /** Start or Resume: ask first, then listen, in the same job. */
    fun open() {
        job?.cancel()
        phase = Phase.Checking
        job =
            scope.launch {
                val reason =
                    try {
                        check()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        StopReason.Failing // a check that breaks is a no
                    }
                ensureActive() // paused or stopped while the server was asked: never open
                if (reason != null) {
                    phase = Phase.Off
                    blocked(reason)
                } else {
                    phase = Phase.Open
                    listen()
                }
            }
    }

    /** Frees the mic (or drops a check on its way). Only [open] starts again, with a fresh check. */
    fun pause() {
        job?.cancel()
        job = null
        if (phase != Phase.Off) phase = Phase.Paused
    }

    fun close() {
        job?.cancel()
        job = null
        phase = Phase.Off
    }
}
