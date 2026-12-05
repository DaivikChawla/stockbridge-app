package com.teamterra.stockbridge.core.data

import androidx.room.Database
import androidx.room.RoomDatabase
import com.teamterra.stockbridge.core.data.cache.CacheDao
import com.teamterra.stockbridge.core.data.cache.CacheEntry
import com.teamterra.stockbridge.core.data.outbox.OutboxDao
import com.teamterra.stockbridge.core.data.outbox.OutboxEntity

/** Room holds only the start-up cache and the outbox (online-first, AGENTS.md section 4). */
@Database(entities = [OutboxEntity::class, CacheEntry::class], version = 1, exportSchema = true)
abstract class StockbridgeDatabase : RoomDatabase() {
    abstract fun outbox(): OutboxDao

    abstract fun cache(): CacheDao
}
