package com.teamterra.stockbridge.core.network.auth

import kotlinx.coroutines.flow.Flow

/** Holds the session token. The Android implementation encrypts it with a key in the Android Keystore. */
interface TokenStore {
    val session: Flow<StoredSession?>

    suspend fun current(): StoredSession?

    suspend fun save(session: StoredSession)

    suspend fun clear()
}
