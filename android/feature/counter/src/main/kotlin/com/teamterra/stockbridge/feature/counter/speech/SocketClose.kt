package com.teamterra.stockbridge.feature.counter.speech

import io.ktor.websocket.CloseReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What the speech socket's end means for the counter. Our own closes say why (4401 the login, 4403 the consent, 4404
 * the shop) and stop listening. Any other end (the network dropped, the server restarted or closed cleanly) hands over
 * to the phone's own recognizer.
 *
 * The close reason itself fails when the connection broke, so it is never awaited bare: that exception would leave the
 * speech flow and take the app down (issue #56).
 */
internal suspend fun closedAs(reason: Deferred<CloseReason?>?): SpeechEvent {
    val closed =
        withTimeoutOrNull(CLOSE_WAIT_MS) {
            try {
                reason?.await()
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive() // our own cancellation ends the engine, a cancelled socket doesn't
                null
            } catch (_: Exception) {
                null
            }
        }
    return when (closed?.code?.toInt()) {
        CLOSE_TOKEN -> SpeechEvent.Stopped(StopReason.SignedOut)
        CLOSE_FORBIDDEN -> SpeechEvent.Stopped(StopReason.NoConsent)
        CLOSE_NOT_FOUND -> SpeechEvent.Stopped(StopReason.NotAllowedHere)
        else -> SpeechEvent.Fallback("closed")
    }
}

private const val CLOSE_TOKEN = 4401
private const val CLOSE_FORBIDDEN = 4403
private const val CLOSE_NOT_FOUND = 4404
private const val CLOSE_WAIT_MS = 1_000L
