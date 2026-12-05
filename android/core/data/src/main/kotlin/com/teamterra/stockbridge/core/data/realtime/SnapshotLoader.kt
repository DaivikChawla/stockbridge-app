package com.teamterra.stockbridge.core.data.realtime

import com.teamterra.stockbridge.core.network.realtime.StreamTarget

/**
 * Loads one screen's REST state after a first connect or a resync (ARCHITECTURE section 5.4), for example the
 * requests inbox (prompt 22) or the route plan (prompt 25). Feature modules add theirs to a Hilt set.
 */
fun interface SnapshotLoader {
    suspend fun load(target: StreamTarget, headSeq: Int)
}
