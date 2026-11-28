package com.geoshua.childsafety.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTrackerTest {
    private fun chat(title: String, vararg texts: String) =
        ChatScreen(title, texts.map { Bubble(it, Direction.INCOMING) })

    @Test fun reReadingTheSameScreenReportsEachMessageOnce() {
        val t = ScreenTracker(testKeyer, includeDebugTitle = true)
        assertEquals(listOf("a", "b"), t.newEvents(AppId.SNAPCHAT, chat("lena", "a", "b"), 1).map { it.text })
        assertTrue(t.newEvents(AppId.SNAPCHAT, chat("lena", "a", "b"), 2).isEmpty())
        val third = t.newEvents(AppId.SNAPCHAT, chat("lena", "a", "b", "c"), 3)
        assertEquals(listOf("c"), third.map { it.text })
        assertEquals(Source.SCREEN, third.single().source)
        assertEquals(testKeyer.keyFor(AppId.SNAPCHAT, "lena"), third.single().contactKey)
    }

    @Test fun conversationsAreTrackedSeparately() {
        val t = ScreenTracker(testKeyer, includeDebugTitle = true)
        t.newEvents(AppId.SNAPCHAT, chat("lena", "hi"), 1)
        assertEquals(1, t.newEvents(AppId.SNAPCHAT, chat("max", "hi"), 2).size)
        assertEquals(1, t.newEvents(AppId.INSTAGRAM, chat("lena", "hi"), 3).size)
    }

    @Test fun sameTextInBothDirectionsIsTwoMessages() {
        val t = ScreenTracker(testKeyer, includeDebugTitle = true)
        val screen = ChatScreen("lena", listOf(Bubble("ok", Direction.INCOMING), Bubble("ok", Direction.OUTGOING)))
        assertEquals(2, t.newEvents(AppId.SNAPCHAT, screen, 1).size)
    }

    @Test fun clearMakesMessagesNewAgainAndPilotHidesTitle() {
        val t = ScreenTracker(testKeyer, includeDebugTitle = false)
        assertNull(t.newEvents(AppId.SNAPCHAT, chat("lena", "a"), 1).single().debugTitle)
        t.clear()
        assertEquals(1, t.newEvents(AppId.SNAPCHAT, chat("lena", "a"), 2).size)
    }

    @Test fun memoryPerConversationStaysBounded() {
        val t = ScreenTracker(testKeyer, includeDebugTitle = false, maxPerConversation = 5)
        t.newEvents(AppId.SNAPCHAT, chat("lena", *(1..50).map { "m$it" }.toTypedArray()), 1)
        // Oldest entries were dropped, so m1 is reported again; the latest are still known.
        assertEquals(listOf("m1"), t.newEvents(AppId.SNAPCHAT, chat("lena", "m1", "m50"), 2).map { it.text })
    }
}
