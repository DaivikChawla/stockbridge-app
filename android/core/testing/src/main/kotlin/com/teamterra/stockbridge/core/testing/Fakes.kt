package com.teamterra.stockbridge.core.testing

import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.realtime.CursorStore
import com.teamterra.stockbridge.core.network.realtime.StreamCursor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.ConcurrentHashMap

class FakeTokenStore(initial: StoredSession? = null) : TokenStore {
    private val state = MutableStateFlow(initial)
    override val session: Flow<StoredSession?> = state

    override suspend fun current(): StoredSession? = state.value

    override suspend fun save(session: StoredSession) {
        state.value = session
    }

    override suspend fun clear() {
        state.value = null
    }
}

class FakeCursorStore : CursorStore {
    val cursors = ConcurrentHashMap<String, StreamCursor>()

    override suspend fun read(key: String): StreamCursor? = cursors[key]

    override suspend fun write(key: String, cursor: StreamCursor) {
        cursors[key] = cursor
    }

    override suspend fun clear(key: String) {
        cursors.remove(key)
    }
}

/** A session for [baseUrl] (a MockWebServer URL in tests). */
fun testSession(baseUrl: String, userId: String = "user-1"): StoredSession = StoredSession(
    token = "test-token",
    expiresAt = "2026-12-12T22:00:00Z",
    baseUrl = baseUrl.trimEnd('/'),
    userId = userId,
    role = "shop_owner",
    shopIds = listOf("shop-1"),
)
