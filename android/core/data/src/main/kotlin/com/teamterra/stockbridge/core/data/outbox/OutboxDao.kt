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

    /** One shop's or route's rows for one session (server and user): another account's rows never show. */
    @Query(
        "SELECT * FROM outbox WHERE scopeKind = :scopeKind AND scopeId = :scopeId AND baseUrl = :baseUrl AND userId = :userId ORDER BY id DESC"
    )
    fun observe(scopeKind: String, scopeId: String, baseUrl: String, userId: String): Flow<List<OutboxEntity>>

    @Query("SELECT COUNT(*) FROM outbox WHERE state = 'Pending' AND baseUrl = :baseUrl AND userId = :userId")
    fun pendingCount(baseUrl: String, userId: String): Flow<Int>

    /** The waiting row for one endpoint and session, if any: a second tap on the same answer reuses it. */
    @Query("SELECT * FROM outbox WHERE baseUrl = :baseUrl AND userId = :userId AND path = :path AND state = 'Pending' LIMIT 1")
    suspend fun pendingFor(baseUrl: String, userId: String, path: String): OutboxEntity?

    @Query("DELETE FROM outbox WHERE state = 'Sent' AND updatedAt < :before")
    suspend fun deleteSentBefore(before: Long)
}
