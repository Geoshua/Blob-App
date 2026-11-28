package com.geoshua.childsafety.core

import org.junit.Assert.assertEquals
import org.junit.Test

class EventStoreTest {
    @Test fun keepsOnlyTheLatestEventsInOrder() {
        val store = EventStore(capacity = 3)
        repeat(5) {
            store.add(MessageEvent(AppId.DISCORD, "c", Direction.INCOMING, "m$it", false, it.toLong(), Source.SCREEN))
        }
        assertEquals(listOf("m2", "m3", "m4"), store.snapshot().map { it.text })
        store.clear()
        assertEquals(0, store.snapshot().size)
    }
}
