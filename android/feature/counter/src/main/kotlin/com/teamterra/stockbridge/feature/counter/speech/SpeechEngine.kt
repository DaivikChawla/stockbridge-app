package com.teamterra.stockbridge.feature.counter.speech

import com.teamterra.stockbridge.core.model.api.HeardOut
import kotlinx.coroutines.flow.Flow

/** What the screen says about the engine in use. */
enum class EngineLabel { OnDevice, PhoneService, Sarvam }

/** Why listening stopped on its own. */
enum class StopReason {
    NoPermission,

    /** The speech service itself was refused the mic (not our permission): waits for the owner's Start. */
    RecognizerPermission,
    NoConsent,

    /** The consent could not be checked with the server for too long: fail closed until the owner starts again. */
    ConsentUnverified,
    SignedOut,
    NoRecognizer,
    Failing,
    StartNotAllowed,
    NotAllowedHere
}

/** What one engine reports. Words are passed on, never logged or stored. */
sealed interface SpeechEvent {
    data class Ready(val label: EngineLabel) : SpeechEvent

    data class Speaking(val on: Boolean) : SpeechEvent

    data class Partial(val text: String) : SpeechEvent

    /** A final result the phone must send to the server (device engine). */
    data class Final(val text: String) : SpeechEvent

    /** A final result the server already has (Sarvam socket), then what it made of it. */
    data class SocketFinal(val text: String, val utteranceId: String) : SpeechEvent

    data class Parsed(val utteranceId: String?, val out: HeardOut) : SpeechEvent

    /** Sarvam can't be used now: switch to the device engine. */
    data class Fallback(val reason: String) : SpeechEvent

    data class Stopped(val reason: StopReason) : SpeechEvent
}

/** One engine behind one interface (prompt 20). Collecting [events] listens; cancelling stops and frees the mic. */
interface SpeechEngine {
    fun events(): Flow<SpeechEvent>
}

/** Whether the counter is listening, for the screen and the notification. */
sealed interface ListenStatus {
    data object Off : ListenStatus

    data object Starting : ListenStatus

    data class Listening(val label: EngineLabel, val speaking: Boolean = false, val fellBack: Boolean = false) : ListenStatus

    data object Paused : ListenStatus

    data class Stopped(val reason: StopReason) : ListenStatus
}
