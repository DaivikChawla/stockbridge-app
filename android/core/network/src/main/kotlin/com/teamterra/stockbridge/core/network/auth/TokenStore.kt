package com.teamterra.stockbridge.core.network.auth

import kotlinx.coroutines.flow.Flow

/** Holds the session token. The Android implementation encrypts it with a key in the Android Keystore. */
interface TokenStore {
    val session: Flow<StoredSession?>

    suspend fun current(): StoredSession?

    suspend fun save(session: StoredSession)

    suspend fun clear()

    /**
     * Clears the session only if it still holds [token]: a refusal of an old login (a late 401) must never end a
     * newer sign-in. Implementations make the check and the clear one step.
     */
    suspend fun clearIf(token: String) {
        if (current()?.token == token) clear()
    }
}
