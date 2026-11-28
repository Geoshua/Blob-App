package com.geoshua.childsafety.core

import com.geoshua.childsafety.core.detect.AssessedEvent

/** Bounded, memory-only buffer of the latest messages and their verdicts. Never written to disk. */
class EventStore(private val capacity: Int = 500) {
    private val events = ArrayDeque<AssessedEvent>()

    @Synchronized
    fun add(event: AssessedEvent) {
        events.addLast(event)
        while (events.size > capacity) events.removeFirst()
    }

    @Synchronized
    fun snapshot(): List<AssessedEvent> = events.toList()

    @Synchronized
    fun clear() = events.clear()
}
