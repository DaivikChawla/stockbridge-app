package com.teamterra.stockbridge.core.network.realtime

/** What the live stream is doing, for the offline banner and the debug menu. */
sealed interface StreamState {
    data object Idle : StreamState

    data class Connecting(val attempt: Int) : StreamState

    /** Fetching REST state after a first connect or a resync; live events are held until it is applied. */
    data class Syncing(val headSeq: Int) : StreamState

    data class Live(val headSeq: Int) : StreamState

    /**
     * Disconnected; trying again after [delayMs]. [closeCode] is the server's code when it closed the socket.
     * [applyFailed]: the app failed to apply the same event several times in a row (shown, never skipped).
     */
    data class Waiting(val attempt: Int, val delayMs: Long, val closeCode: Int?, val applyFailed: Boolean = false) : StreamState

    data class Stopped(val reason: StopReason) : StreamState
}

enum class StopReason {
    /** No session on this phone. */
    NoSession,

    /** 4401: the token expired or was revoked. */
    SignedOut,

    /** 4403 or 4404: this user can't open this stream. */
    NoAccess,

    /** 4400: the server did not accept the first message (an app bug). */
    BadHandshake
}

/** Applies what the stream delivers. The cursor moves only after these return, so a crash replays, never skips. */
interface StreamHandler {
    /** First connect or resync: load REST state that is at least [headSeq]. Live events wait until this returns. */
    suspend fun onSnapshot(target: StreamTarget, headSeq: Int)

    /** Upsert by entity id; ignore an event whose version is older than the one held. */
    suspend fun onEvent(event: com.teamterra.stockbridge.core.model.api.EventOut)

    /** `demo.reset`: drop caches. A snapshot follows. */
    suspend fun onReset()
}
