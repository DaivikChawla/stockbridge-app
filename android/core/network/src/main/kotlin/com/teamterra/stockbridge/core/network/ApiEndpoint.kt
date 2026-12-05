package com.teamterra.stockbridge.core.network

/** Where the API lives right now. The debug menu can switch it, so it is read on every call. */
fun interface ApiEndpoint {
    suspend fun baseUrl(): String
}

/** `https://x` -> `wss://x`, `http://x` -> `ws://x`, without a trailing slash. */
fun webSocketUrl(baseUrl: String, path: String): String {
    val trimmed = baseUrl.trimEnd('/')
    val ws =
        when {
            trimmed.startsWith("https://") -> "wss://" + trimmed.removePrefix("https://")
            trimmed.startsWith("http://") -> "ws://" + trimmed.removePrefix("http://")
            else -> trimmed
        }
    return ws + path
}
