package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.feature.counter.data.AlertTicket
import com.teamterra.stockbridge.feature.counter.data.MicStart
import com.teamterra.stockbridge.feature.counter.speech.SpeechEngine
import com.teamterra.stockbridge.feature.counter.speech.SpeechEvent
import com.teamterra.stockbridge.feature.counter.speech.StopReason
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A one-phrase engine: [release] asks it to stop listening and hand over what it heard. */
interface OneShotEngine : SpeechEngine {
    fun release()
}

/** What Manual's "Say items" shows. */
sealed interface MicState {
    data object Idle : MicState

    /** Asking the server for the microphone consent (the mic is not open). */
    data object Checking : MicState

    data class Listening(val partial: String? = null) : MicState

    data class Blocked(val reason: StopReason) : MicState
}

/**
 * Manual mode's hold-to-talk (task 21). The mic opens only through a [MicGate] whose check is the counter's own
 * [micStart] (Android's permission, then the server's yes now, for this session and shop), exactly as the counter
 * service's Start and Resume do: there is no other path to the recognizer. Press opens the gate; release asks the
 * engine for its last words and closes it; a release while the server is still being asked means the mic never opens.
 * Call from the main thread only (like [MicGate]).
 */
class ManualMic(
    private val scope: CoroutineScope,
    private val micStart: suspend () -> MicStart,
    private val isCurrent: suspend (AlertTicket) -> Boolean,
    private val newEngine: () -> OneShotEngine,
    private val onState: (MicState) -> Unit,
    private val onWords: (String, AlertTicket) -> Unit
) {
    private var held = false
    private var ticket: AlertTicket? = null
    private var engine: OneShotEngine? = null
    private var finishing: Job? = null

    private val gate =
        MicGate(
            scope,
            check = {
                when (val r = micStart()) {
                    is MicStart.Allowed -> {
                        ticket = r.ticket
                        null
                    }

                    is MicStart.Blocked -> r.reason
                }
            },
            blocked = { onState(MicState.Blocked(it)) },
            listen = { listenOnce() }
        )

    /** The owner pressed "Say items". */
    fun press() {
        held = true
        finishing?.cancel()
        onState(MicState.Checking)
        gate.open()
    }

    /** The finger lifted: the words heard so far are delivered, then the mic is freed. */
    fun release() {
        held = false
        val e = engine
        if (e == null) {
            // Still asking the server: the check is dropped and the mic never opens.
            gate.close()
            onState(MicState.Idle)
            return
        }
        e.release()
        finishing =
            scope.launch {
                delay(FINAL_WAIT_MS)
                if (engine === e) close()
            }
    }

    /** The screen went away, or the owner switched to Auto. */
    fun close() {
        held = false
        finishing?.cancel()
        gate.close()
        engine = null
        onState(MicState.Idle)
    }

    private suspend fun listenOnce() {
        val t = ticket
        // Released while the server was asked, or the session changed: never open.
        if (t == null || !held || !isCurrent(t)) {
            onState(MicState.Idle)
            return
        }
        val e = newEngine()
        engine = e
        var words: String? = null
        var stopped: StopReason? = null
        try {
            e.events().collect { ev ->
                when (ev) {
                    is SpeechEvent.Ready -> onState(MicState.Listening())
                    is SpeechEvent.Partial -> onState(MicState.Listening(ev.text))
                    is SpeechEvent.Final -> words = ev.text
                    is SpeechEvent.Stopped -> stopped = ev.reason
                    else -> Unit
                }
            }
        } finally {
            if (engine === e) engine = null
        }
        // The words go on only under the session and shop the mic's yes was for.
        words?.let { if (isCurrent(t)) onWords(it, t) }
        onState(stopped?.let { MicState.Blocked(it) } ?: MicState.Idle)
    }

    private companion object {
        /** How long a release waits for the recognizer's last words before the mic is closed anyway. */
        const val FINAL_WAIT_MS = 3_000L
    }
}
