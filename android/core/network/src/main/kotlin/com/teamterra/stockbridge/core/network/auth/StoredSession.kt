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
    /** The server's id for this sign-in (`SessionOut.session_id`, ADR-035): new at every sign-in. */
    val sessionId: String = ""
) {
    /**
     * This login, as consent checks, push tags and queued sends compare it. The server's [sessionId]; a session
     * saved before task 24 has none, so a digest of its token stands in (never the token itself).
     */
    val loginId: String
        get() = sessionId.ifEmpty {
            java.security.MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
                .joinToString("") { "%02x".format(it) }
                .take(LEGACY_LOGIN_CHARS)
        }
}

private const val LEGACY_LOGIN_CHARS = 16
