package com.geoshua.childsafety.core

import com.geoshua.childsafety.core.detect.AssessedEvent
import com.geoshua.childsafety.core.detect.Assessment
import org.junit.Assert.assertEquals
import org.junit.Test

class EventStoreTest {
    @Test fun keepsOnlyTheLatestEventsInOrder() {
        val store = EventStore(capacity = 3)
        repeat(5) {
            val event = MessageEvent(AppId.DISCORD, "c", Direction.INCOMING, "m$it", false, it.toLong(), Source.SCREEN)
            store.add(AssessedEvent(event, Assessment.NO_CUE))
        }
        assertEquals(listOf("m2", "m3", "m4"), store.snapshot().map { it.event.text })
        store.clear()
        assertEquals(0, store.snapshot().size)
    }
}
