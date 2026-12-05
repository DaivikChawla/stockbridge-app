package com.teamterra.stockbridge.core.data.realtime

import com.teamterra.stockbridge.core.model.api.EventOut

/**
 * Writes one live event to durable state (a Room table) before the stream's cursor moves past it, so a restart
 * never skips an event (ARCHITECTURE section 5.4). Feature modules add theirs to a Hilt set: the inbox in
 * prompt 22, the route in prompt 25. Upsert by entity id and ignore an older `entity_version`.
 */
fun interface EventApplier {
    suspend fun apply(event: EventOut)
}
