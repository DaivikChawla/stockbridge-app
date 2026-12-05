package com.teamterra.stockbridge.core.network.auth

import kotlinx.serialization.Serializable

/**
 * A signed-in session as kept on the phone. [baseUrl] is the server that issued the token: a token never goes to
 * another server, and outbox rows and stream cursors are keyed by it. The JWT holds only sub, distributor and role
 * (ARCHITECTURE section 9); which shops and routes the user reaches is read from the server.
 */
@Serializable
data class StoredSession(
    val token: String,
    val expiresAt: String,
    val baseUrl: String,
    val userId: String,
    val role: String,
    val shopIds: List<String> = emptyList(),
    val routeIds: List<String> = emptyList(),
    val simulatedOtp: Boolean = false,
)
