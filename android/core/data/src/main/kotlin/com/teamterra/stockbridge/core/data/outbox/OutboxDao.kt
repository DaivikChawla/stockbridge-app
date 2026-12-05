package com.teamterra.stockbridge.core.data.outbox

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OutboxDao {
    @Insert
    suspend fun insert(row: OutboxEntity): Long

    /** Pending rows for one session, oldest first. */
    @Query("SELECT * FROM outbox WHERE baseUrl = :baseUrl AND userId = :userId AND state = 'Pending' ORDER BY id")
    suspend fun pending(baseUrl: String, userId: String): List<OutboxEntity>

    @Query("UPDATE outbox SET state = :state, attempts = :attempts, lastErrorCode = :errorCode, updatedAt = :now WHERE id = :id")
    suspend fun update(id: Long, state: OutboxState, attempts: Int, errorCode: String?, now: Long)

    /**
     * A row is done (sent, rejected or failed for good): its state and, in the same statement, its body is blanked,
     * since a body can hold words heard at the counter.
     */
    @Query(
        "UPDATE outbox SET state = :state, attempts = :attempts, lastErrorCode = :errorCode, updatedAt = :now, bodyJson = '' WHERE id = :id"
    )
    suspend fun finish(id: Long, state: OutboxState, attempts: Int, errorCode: String?, now: Long)

    @Query("SELECT * FROM outbox WHERE scopeKind = :scopeKind AND scopeId = :scopeId ORDER BY id DESC")
    fun observe(scopeKind: String, scopeId: String): Flow<List<OutboxEntity>>

    @Query("SELECT COUNT(*) FROM outbox WHERE state = 'Pending'")
    fun pendingCount(): Flow<Int>

    @Query("DELETE FROM outbox WHERE state = 'Sent' AND updatedAt < :before")
    suspend fun deleteSentBefore(before: Long)
}
