package com.geoshua.childsafety.core.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FlagLogTest {
    private val threat = "i have your pictures. pay me 200 euros by tonight or i send them to all your friends"

    private fun run(log: FlagLog, engine: FlagEngine, event: com.geoshua.childsafety.core.MessageEvent) =
        log.record(AssessedEvent(event, engine.assess(event)))

    @Test fun countsScoredAndFlaggedSeparately() {
        val log = FlagLog()
        val engine = newEngine()
        assertNull(run(log, engine, incoming("hi", contact = "a")))
        assertNull(run(log, engine, outgoing("hey", contact = "a")))
        assertNotNull(run(log, engine, incoming(threat, contact = "a", at = 5, title = "Max")))
        assertEquals(2, log.scoredCount)
        assertEquals(1, log.flaggedCount)
        assertEquals(1, log.byType()[ThreatType.SEXTORTION])
        assertEquals(0, log.byType()[ThreatType.GROOMING])
    }

    @Test fun recordsTypeConfidenceCuesAndSenderButNoText() {
        val log = FlagLog()
        val flag = run(log, newEngine(), incoming(threat, contact = "a", at = 5, title = "Max"))!!
        assertEquals(ThreatType.SEXTORTION, flag.type)
        assertEquals(0.97, flag.confidence, 1e-9)
        assertEquals("a", flag.contactKey)
        assertEquals("Max", flag.senderLabel)
        assertEquals(5, flag.atMillis)
        assertEquals(false, flag.toString().contains("pictures"))
    }

    @Test fun namesTheWriterInAGroupChat() {
        val log = FlagLog()
        val flag = run(log, newEngine(), incoming(threat, contact = "g", title = "Klasse 8b", sender = "Tom", group = true))!!
        assertEquals("Tom in Klasse 8b", flag.senderLabel)
    }

    @Test fun talliesFlagsPerSender() {
        val log = FlagLog()
        val engine = newEngine()
        run(log, engine, incoming(threat, contact = "a", title = "Max"))
        run(log, engine, incoming("$threat now", contact = "a", title = "Max", at = 9))
        run(log, engine, incoming(threat, contact = "b", title = "Unknown"))
        val senders = log.bySender()
        assertEquals(listOf("a", "b"), senders.map { it.contactKey })
        assertEquals(2, senders[0].flagged)
        assertEquals("Max", senders[0].senderLabel)
        assertEquals(9, senders[0].lastFlagAtMillis)
        assertEquals(mapOf(ThreatType.SEXTORTION to 2), senders[0].byType)
    }

    @Test fun clearResetsEverything() {
        val log = FlagLog()
        run(log, newEngine(), incoming(threat))
        log.clear()
        assertEquals(0, log.scoredCount)
        assertEquals(0, log.flaggedCount)
        assertEquals(0, log.flags().size)
        assertEquals(0, log.bySender().size)
    }
}
