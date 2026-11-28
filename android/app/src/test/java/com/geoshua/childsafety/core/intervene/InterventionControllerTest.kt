package com.geoshua.childsafety.core.intervene

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.risk.Decision
import com.geoshua.childsafety.core.risk.Scenario
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** State-machine tests with a fake clock (SPEC-app.md 6). */
class InterventionControllerTest {
    private val typing = Env(keyboardOpen = true, blocked = false)
    private val idle = Env(keyboardOpen = false, blocked = false)
    private val locked = Env(keyboardOpen = false, blocked = true)
    private val checkIn = Decision.CheckIn(Scenario.SEXTORTION)
    private val urgent = Decision.Urgent(Scenario.SEXTORTION)

    private fun c() = InterventionController()

    @Test
    fun waitsForTheKeyboardToBeClosedThreeSeconds() {
        val c = c()
        assertTrue(c.onDecision("a", AppId.WHATSAPP, checkIn, 0))
        assertEquals(Phase.WAITING, c.phase)
        assertTrue(c.tick(1_000, typing).isEmpty())
        assertTrue(c.tick(2_000, idle).isEmpty()) // closed since 2 s
        assertTrue(c.tick(4_900, idle).isEmpty())
        val effects = c.tick(5_000, idle)
        assertTrue(effects.single() is Effect.ShowPeek)
        assertEquals(Phase.PEEKING, c.phase)
    }

    @Test
    fun showsAfterTwentySecondsEvenWhileTyping() {
        val c = c()
        c.onDecision("a", AppId.WHATSAPP, checkIn, 0)
        assertTrue(c.tick(19_999, typing).isEmpty())
        assertTrue(c.tick(20_000, typing).single() is Effect.ShowPeek)
    }

    @Test
    fun urgentWaitsThreeSecondsAtMost() {
        val c = c()
        c.onDecision("a", AppId.WHATSAPP, urgent, 0)
        assertTrue(c.tick(2_999, typing).isEmpty())
        assertTrue(c.tick(3_000, typing).single() is Effect.ShowPeek)
    }

    @Test
    fun neverShownWhileBlocked() {
        val c = c()
        c.onDecision("a", AppId.WHATSAPP, urgent, 0)
        assertTrue(c.tick(60_000, locked).isEmpty())
        assertTrue(c.tick(60_500, idle).single() is Effect.ShowPeek)
    }

    @Test
    fun fullFlowToOutcome() {
        val c = c()
        c.onDecision("a", AppId.WHATSAPP, checkIn, 0)
        c.tick(20_000, idle)
        assertTrue(c.onOpen().single() is Effect.OpenCard)
        assertEquals(Phase.ASKING, c.phase)
        c.onOutcome()
        assertEquals(Phase.OUTCOME, c.phase)
        assertEquals(listOf(Effect.Hide), c.onClose(30_000))
        assertEquals(Phase.IDLE, c.phase)
        // The same contact is not asked again the same day.
        assertFalse(c.onDecision("a", AppId.WHATSAPP, checkIn, 40_000))
    }

    @Test
    fun onlyOneCheckInAtATime() {
        val c = c()
        c.onDecision("a", AppId.WHATSAPP, checkIn, 0)
        c.tick(20_000, idle)
        assertFalse(c.onDecision("b", AppId.WHATSAPP, checkIn, 21_000))
        assertFalse(c.onDecision("b", AppId.WHATSAPP, urgent, 21_000))
        assertEquals("a", c.offer?.contactKey)
    }

    @Test
    fun urgentReplacesAWaitingCheckIn() {
        val c = c()
        c.onDecision("a", AppId.WHATSAPP, checkIn, 0)
        assertTrue(c.onDecision("b", AppId.WHATSAPP, urgent, 1_000))
        assertEquals("b", c.offer?.contactKey)
    }

    @Test
    fun dismissSnoozesForADay() {
        val c = c()
        c.onDecision("a", AppId.WHATSAPP, checkIn, 0)
        c.tick(20_000, idle)
        assertEquals(listOf(Effect.Hide), c.onDismiss(21_000))
        assertFalse(c.onDecision("a", AppId.WHATSAPP, checkIn, 21_000 + 23 * 3_600_000L))
        assertTrue(c.onDecision("a", AppId.WHATSAPP, checkIn, 21_000 + 25 * 3_600_000L))
    }

    @Test
    fun dismissedUrgentComesBackOnceAfterTenMinutes() {
        val c = c()
        c.onDecision("a", AppId.WHATSAPP, urgent, 0)
        c.tick(3_000, idle)
        c.onDismiss(5_000)
        assertTrue(c.needsTicks)
        assertTrue(c.tick(5_000 + 599_999, idle).isEmpty())
        assertEquals(Phase.IDLE, c.phase)
        c.tick(5_000 + 600_000, idle) // starts waiting again
        assertEquals(Phase.WAITING, c.phase)
        assertTrue(c.tick(5_000 + 603_000, idle).single() is Effect.ShowPeek)
        c.onDismiss(700_000)
        assertFalse(c.needsTicks)
        // Stops after the one re-offer.
        assertFalse(c.onDecision("a", AppId.WHATSAPP, urgent, 800_000))
    }

    @Test
    fun noneIsIgnored() {
        val c = c()
        assertFalse(c.onDecision("a", AppId.WHATSAPP, Decision.None, 0))
        assertEquals(Phase.IDLE, c.phase)
    }
}
