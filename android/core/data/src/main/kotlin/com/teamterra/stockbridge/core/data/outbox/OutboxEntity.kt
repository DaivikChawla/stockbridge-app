package com.teamterra.stockbridge.core.data.outbox

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** What a row is, which decides its endpoint and its order (rows go out in order per kind). ARCHITECTURE section 7. */
enum class OutboxKind { Sale, Answer, DeliveryCount, DeliveryConfirm, StockCount, Khata }

enum class OutboxState {
    /** Waiting to send. */
    Pending,

    /** The server accepted it (or returned the stored response for its key). */
    Sent,

    /** The server refused it for a reason the owner should see, for example 409 request_closed ("This offer changed"). */
    Rejected,

    /** Final error that retrying can't fix (a 4xx, or 422 idempotency_mismatch). */
    Failed
}

/**
 * A write made on the phone, kept until the server has it. The row remembers the server, the user and the shop or
 * route it was made under: it is only ever sent with that same session, never under another account or shop.
 * [idempotencyKey] is made once, when the row is created, so a retry after a lost response never doubles a sale.
 */
@Entity(tableName = "outbox", indices = [Index("baseUrl", "userId", "state")])
data class OutboxEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val baseUrl: String,
    val userId: String,
    val scopeKind: String,
    val scopeId: String,
    val kind: OutboxKind,
    val method: String,
    val path: String,
    val bodyJson: String,
    val idempotencyKey: String,
    val createdAt: Long,
    val attempts: Int = 0,
    val state: OutboxState = OutboxState.Pending,
    val lastErrorCode: String? = null,
    val updatedAt: Long = createdAt
)
