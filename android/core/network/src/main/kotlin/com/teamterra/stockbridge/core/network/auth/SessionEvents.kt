package com.teamterra.stockbridge.core.network.auth

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** One ended session: why, and the token the server refused (null when no token was involved). */
data class SignOut(val reason: String, val token: String?)

/**
 * Tells the app the session ended (a 401 on any call, or the stream closed with 4401), so it can ask to sign in.
 * Each event carries the refused token, so a late 401 from an old login never ends a newer one.
 */
class SessionEvents {
    private val signedOut = MutableSharedFlow<SignOut>(extraBufferCapacity = 8)

    val signOuts: SharedFlow<SignOut> = signedOut.asSharedFlow()

    fun signedOut(reason: String, token: String?) {
        signedOut.tryEmit(SignOut(reason, token))
    }
}
