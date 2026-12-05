package com.teamterra.stockbridge.core.data.realtime

import com.teamterra.stockbridge.core.model.api.EventOut
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The last [capacity] events, newest first, in memory only. Read by the debug menu's event log. */
class EventLog(private val capacity: Int = DEFAULT_CAPACITY) {
    private val entries = MutableStateFlow<List<EventOut>>(emptyList())
    val events: StateFlow<List<EventOut>> = entries.asStateFlow()

    fun add(event: EventOut) {
        entries.update { (listOf(event) + it).take(capacity) }
    }

    fun clear() {
        entries.value = emptyList()
    }

    private companion object {
        const val DEFAULT_CAPACITY = 200
    }
}
