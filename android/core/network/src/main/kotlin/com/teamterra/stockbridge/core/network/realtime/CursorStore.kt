package com.teamterra.stockbridge.core.network.realtime

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.teamterra.stockbridge.core.network.StockbridgeJson
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable

/** The last applied `seq` on a stream, with the route it came from (ARCHITECTURE section 5.4). */
@Serializable
data class StreamCursor(val seq: Int, val routeId: String?)

/**
 * Cursors are keyed by server, user and stream ([cursorKey]), so a cursor never crosses environments, accounts or
 * streams.
 */
interface CursorStore {
    suspend fun read(key: String): StreamCursor?

    suspend fun write(key: String, cursor: StreamCursor)

    suspend fun clear(key: String)
}

fun cursorKey(baseUrl: String, userId: String, target: StreamTarget): String = "${baseUrl.trimEnd('/')}|$userId|${target.path}"

class DataStoreCursorStore(private val dataStore: DataStore<Preferences>) : CursorStore {
    override suspend fun read(key: String): StreamCursor? = dataStore.data.first()[stringPreferencesKey(key)]?.let {
        runCatching { StockbridgeJson.decodeFromString(StreamCursor.serializer(), it) }.getOrNull()
    }

    override suspend fun write(key: String, cursor: StreamCursor) {
        val value = StockbridgeJson.encodeToString(StreamCursor.serializer(), cursor)
        dataStore.edit { it[stringPreferencesKey(key)] = value }
    }

    override suspend fun clear(key: String) {
        dataStore.edit { it.remove(stringPreferencesKey(key)) }
    }
}
