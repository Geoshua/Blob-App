package com.geoshua.childsafety.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeduperTest {
    private fun event(
        text: String, at: Long, source: Source = Source.NOTIFICATION,
        sentAt: Long? = null, contact: String = "c1",
    ) = MessageEvent(AppId.WHATSAPP, contact, Direction.INCOMING, text, false, at, source, sentAt)

    @Test fun notificationHistoryReplayIsDeliveredOnce() {
        val d = Deduper()
        assertTrue(d.isNew(event("hi", at = 0, sentAt = 1000)))
        // Ten minutes later the app re-posts its history with the same message timestamp.
        assertFalse(d.isNew(event("hi", at = 600_000, sentAt = 1000)))
    }

    @Test fun sameTextSeenOnScreenAndInNotificationIsOneMessage() {
        val d = Deduper()
        assertTrue(d.isNew(event("send me a pic", at = 0, sentAt = 500)))
        assertFalse(d.isNew(event("send  me a pic ", at = 30_000, source = Source.SCREEN)))
    }

    @Test fun sameTextAfterTheWindowIsANewMessage() {
        val d = Deduper(windowMillis = 120_000)
        assertTrue(d.isNew(event("ok", at = 0, source = Source.SCREEN)))
        assertFalse(d.isNew(event("ok", at = 60_000, source = Source.SCREEN)))
        assertTrue(d.isNew(event("ok", at = 400_000, source = Source.SCREEN)))
    }

    @Test fun sameTextFromAnotherContactIsKept() {
        val d = Deduper()
        assertTrue(d.isNew(event("hi", at = 0, contact = "c1")))
        assertTrue(d.isNew(event("hi", at = 1, contact = "c2")))
    }

    /** The contact sends the same text again a few seconds later: a new message, score it again. */
    @Test fun sameTextSentAgainWithANewTimestampIsANewMessage() {
        val d = Deduper()
        assertTrue(d.isNew(event("send it now", at = 0, sentAt = 1000)))
        assertTrue(d.isNew(event("send it now", at = 5_000, sentAt = 6000)))
        // The notification replays both: still delivered once each.
        assertFalse(d.isNew(event("send it now", at = 6_000, sentAt = 1000)))
        assertFalse(d.isNew(event("send it now", at = 6_000, sentAt = 6000)))
        // Seen on screen as well (no timestamp there): the same message, not a third one.
        assertFalse(d.isNew(event("send it now", at = 7_000, source = Source.SCREEN)))
    }

    @Test fun twoMessagesWithDifferentTimestampsOutsideWindowAreBothKept() {
        val d = Deduper(windowMillis = 1000)
        assertTrue(d.isNew(event("ok", at = 0, sentAt = 10)))
        assertTrue(d.isNew(event("ok", at = 5000, sentAt = 4000)))
    }

    @Test fun memoryStaysBounded() {
        val d = Deduper(capacity = 10)
        repeat(1000) { assertTrue(d.isNew(event("m$it", at = it.toLong(), sentAt = it.toLong()))) }
        // The first one was evicted long ago, so it counts as new again instead of leaking memory.
        assertTrue(d.isNew(event("m0", at = 10_000_000, sentAt = 0)))
    }

    @Test fun clearForgetsEverything() {
        val d = Deduper()
        assertTrue(d.isNew(event("hi", at = 0, sentAt = 1)))
        d.clear()
        assertTrue(d.isNew(event("hi", at = 1, sentAt = 1)))
    }
}
