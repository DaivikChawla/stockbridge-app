package com.teamterra.stockbridge.core.network

import kotlinx.serialization.json.Json

/** One JSON setup for REST, WebSocket frames and stored rows. Unknown fields are ignored so older apps keep working. */
val StockbridgeJson: Json =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        coerceInputValues = true
    }
