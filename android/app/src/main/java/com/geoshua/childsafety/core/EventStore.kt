package com.geoshua.childsafety.core

/** Bounded, memory-only buffer of the latest events. Nothing here is written to disk. */
class EventStore(private val capacity: Int = 500) {
    private val events = ArrayDeque<MessageEvent>()

    @Synchronized
    fun add(event: MessageEvent) {
        events.addLast(event)
        while (events.size > capacity) events.removeFirst()
    }

    @Synchronized
    fun snapshot(): List<MessageEvent> = events.toList()

    @Synchronized
    fun clear() = events.clear()
}
