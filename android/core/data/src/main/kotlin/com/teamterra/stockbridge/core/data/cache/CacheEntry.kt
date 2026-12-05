package com.teamterra.stockbridge.core.data.cache

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * The start-up cache: the last REST snapshot of a screen, as JSON, so it opens instantly while the live stream
 * catches up. The server stays the source of truth. [asOfSeq] is the snapshot's cursor when the endpoint gives one.
 */
@Entity(tableName = "cache", primaryKeys = ["key"])
data class CacheEntry(val key: String, val json: String, val asOfSeq: Int?, val updatedAt: Long)

@Dao
interface CacheDao {
    @Upsert
    suspend fun put(entry: CacheEntry)

    @Query("SELECT * FROM cache WHERE `key` = :key")
    fun observe(key: String): Flow<CacheEntry?>

    @Query("DELETE FROM cache")
    suspend fun clear()
}
