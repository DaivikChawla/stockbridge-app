package com.teamterra.stockbridge.core.network.auth

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Tells the app the session ended (a 401 on any call, or the stream closed with 4401), so it can ask to sign in. */
class SessionEvents {
    private val signedOut = MutableSharedFlow<String>(extraBufferCapacity = 8)

    val signOuts: SharedFlow<String> = signedOut.asSharedFlow()

    fun signedOut(reason: String) {
        signedOut.tryEmit(reason)
    }
}
