package com.geoshua.childsafety.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationNormaliserTest {
    private val demo = NotificationNormaliser(testKeyer, includeDebugTitle = true)
    private val pilot = NotificationNormaliser(testKeyer, includeDebugTitle = false)

    private fun raw(
        pkg: String = "com.whatsapp",
        conversationTitle: String? = null,
        title: String? = "Max",
        text: String? = "hey",
        messages: List<RawMessage> = emptyList(),
        group: Boolean = false,
        summary: Boolean = false,
        ongoing: Boolean = false,
        self: String? = "Du",
    ) = RawNotification(pkg, conversationTitle, title, text, messages, group, summary, ongoing, self, 99L)

    @Test fun messagingStyleYieldsOneEventPerMessageWithDirection() {
        val events = demo.normalise(
            raw(messages = listOf(
                RawMessage("Max", "ich hab deine bilder", 1000),
                RawMessage(null, "was? bitte nicht", 2000),
                RawMessage("Du", "wer bist du", 3000),
                RawMessage("Max", "  du hast bis   20 uhr ", 4000),
            ))
        )
        assertEquals(4, events.size)
        assertEquals(
            listOf(Direction.INCOMING, Direction.OUTGOING, Direction.OUTGOING, Direction.INCOMING),
            events.map { it.direction },
        )
        assertEquals("du hast bis 20 uhr", events[3].text)
        assertEquals(listOf(1000L, 2000L, 3000L, 4000L), events.map { it.sentAtMillis })
        assertTrue(events.all { it.app == AppId.WHATSAPP && it.source == Source.NOTIFICATION })
        assertEquals(1, events.map { it.contactKey }.toSet().size)
        assertEquals(testKeyer.keyFor(AppId.WHATSAPP, "Max"), events[0].contactKey)
    }

    @Test fun groupConversationIsKeyedByGroupTitleAndMarked() {
        val events = demo.normalise(
            raw(conversationTitle = "Klasse 8b", group = true, messages = listOf(
                RawMessage("Max", "a", 1), RawMessage("Lena", "b", 2),
            ))
        )
        assertEquals(2, events.size)
        assertTrue(events.all { it.isGroup })
        assertEquals(setOf(testKeyer.keyFor(AppId.WHATSAPP, "Klasse 8b")), events.map { it.contactKey }.toSet())
    }

    @Test fun plainNotificationFallsBackToTitleAndText() {
        val e = demo.normalise(raw(pkg = "com.snapchat.android", title = "lena_08", text = "schick mal bild")).single()
        assertEquals(AppId.SNAPCHAT, e.app)
        assertEquals(Direction.INCOMING, e.direction)
        assertEquals("schick mal bild", e.text)
        assertNull(e.sentAtMillis)
    }

    @Test fun otherAppsSummariesOngoingAndCountersAreIgnored() {
        assertTrue(demo.normalise(raw(pkg = "com.bank.app")).isEmpty())
        assertTrue(demo.normalise(raw(summary = true)).isEmpty())
        assertTrue(demo.normalise(raw(ongoing = true)).isEmpty())
        assertTrue(demo.normalise(raw(text = "3 new messages")).isEmpty())
        assertTrue(demo.normalise(raw(text = "2 neue Nachrichten")).isEmpty())
        assertTrue(demo.normalise(raw(text = "  ")).isEmpty())
        assertTrue(demo.normalise(raw(title = null, text = "hey")).isEmpty())
    }

    @Test fun aMessageThatStartsWithANumberIsNotMistakenForACounter() {
        assertEquals(1, demo.normalise(raw(text = "100 euro per paypal oder alle sehen es")).size)
    }

    @Test fun emptyMessagesInsideAHistoryAreSkipped() {
        val events = demo.normalise(raw(messages = listOf(RawMessage("Max", null, 1), RawMessage("Max", "hi", 2))))
        assertEquals(listOf("hi"), events.map { it.text })
    }

    @Test fun pilotBuildNeverCarriesTheTitle() {
        val r = raw(messages = listOf(RawMessage("Max", "hi", 1)))
        assertEquals("Max", demo.normalise(r).single().debugTitle)
        assertNull(pilot.normalise(r).single().debugTitle)
        assertNull(pilot.normalise(raw()).single().debugTitle)
    }
}
