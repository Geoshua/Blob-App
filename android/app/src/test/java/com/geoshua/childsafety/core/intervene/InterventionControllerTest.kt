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
    fun fullFlowToTheEnd() {
        val c = c()
        c.onDecision("a", AppId.WHATSAPP, checkIn, 0)
        c.tick(20_000, idle)
        assertTrue(c.onOpen().single() is Effect.OpenDialog)
        assertEquals(Phase.OPEN, c.phase)
        assertEquals(listOf(Effect.Hide), c.onClose(30_000))
        assertEquals(Phase.IDLE, c.phase)
        // The same contact is not asked again the same day.
        assertFalse(c.onDecision("a", AppId.WHATSAPP, checkIn, 40_000))
    }

    @Test
    fun tappingTheBlobPutsTheDialogAwayAndBringsItBack() {
        val c = c()
        c.onDecision("a", AppId.WHATSAPP, checkIn, 0)
        c.tick(20_000, idle)
        c.onOpen()
        assertEquals(listOf(Effect.PutAway), c.onPutAway())
        assertEquals(Phase.AWAY, c.phase)
        // No timeout: a day later it is still there, and still the same check-in.
        assertTrue(c.tick(20_000 + 24 * 3_600_000L, idle).isEmpty())
        assertEquals(Phase.AWAY, c.phase)
        assertTrue(c.shown)
        assertTrue(c.onOpen().single() is Effect.OpenDialog)
        assertEquals("a", c.offer?.contactKey)
    }

    @Test
    fun putAwayOnlyWorksWhileOpen() {
        val c = c()
        c.onDecision("a", AppId.WHATSAPP, checkIn, 0)
        c.tick(20_000, idle)
        assertTrue(c.onPutAway().isEmpty())
        assertEquals(Phase.PEEKING, c.phase)
    }

    @Test
    fun notNowDismissesFromEveryShownState() {
        for (prepare in listOf<(InterventionController) -> Unit>({}, { it.onOpen() }, { it.onOpen(); it.onPutAway() })) {
            val c = c()
            c.onDecision("a", AppId.WHATSAPP, checkIn, 0)
            c.tick(20_000, idle)
            prepare(c)
            assertEquals(listOf(Effect.Hide), c.onDismiss(21_000))
            assertEquals(Phase.IDLE, c.phase)
            assertFalse(c.onDecision("a", AppId.WHATSAPP, checkIn, 22_000))
        }
    }

    @Test
    fun cuesTravelWithTheOffer() {
        val c = c()
        c.onDecision("a", AppId.WHATSAPP, urgent, 0, cues = setOf("deadline"))
        assertEquals(setOf("deadline"), c.offer?.cues)
    }

    @Test
    fun onlyOneCheckInAtATime() {
        val c = c()
        c.onDecision("a", AppId.WHATSAPP, checkIn, 0)
        c.tick(20_000, idle)
        // An equally strong offer does not replace the one on screen.
        assertFalse(c.onDecision("b", AppId.WHATSAPP, checkIn, 21_000))
        c.onOpen()
        // Once the dialog has been opened, nothing replaces it, not even Urgent.
        assertFalse(c.onDecision("b", AppId.WHATSAPP, urgent, 22_000))
        c.onPutAway()
        assertFalse(c.onDecision("b", AppId.WHATSAPP, urgent, 23_000))
        assertEquals("a", c.offer?.contactKey)
    }

    /** More suspicious messages while a quiet blob sits there: the blob starts to invite. */
    @Test
    fun strongerDecisionMakesAPeekingBlobLouder() {
        val c = c()
        val peek = Decision.Peek(Scenario.UNSURE)
        c.onDecision("a", AppId.INSTAGRAM, peek, 0)
        val first = c.tick(20_000, idle).single() as Effect.ShowPeek
        assertTrue(first.first && first.offer.quiet)
        assertFalse(c.onDecision("a", AppId.INSTAGRAM, peek, 21_000)) // same strength: nothing new
        assertTrue(c.tick(21_500, idle).isEmpty())

        assertTrue(c.onDecision("a", AppId.INSTAGRAM, checkIn, 22_000))
        val louder = c.tick(22_500, idle).single() as Effect.ShowPeek
        assertFalse(louder.first) // same check-in for the caps
        assertFalse(louder.offer.quiet)
        assertEquals(Scenario.SEXTORTION, louder.offer.scenario)
        assertTrue(c.tick(23_000, idle).isEmpty()) // shown once, not on every tick

        assertTrue(c.onDecision("a", AppId.INSTAGRAM, urgent, 24_000))
        assertTrue((c.tick(24_500, idle).single() as Effect.ShowPeek).offer.urgent)
        assertFalse(c.onDecision("a", AppId.INSTAGRAM, checkIn, 25_000)) // weaker: ignored
        assertEquals(Phase.PEEKING, c.phase)
    }

    @Test
    fun strongerDecisionReplacesAWaitingOfferWithoutRestartingTheWait() {
        val c = c()
        c.onDecision("a", AppId.INSTAGRAM, Decision.Peek(Scenario.UNSURE), 0)
        assertTrue(c.onDecision("a", AppId.INSTAGRAM, checkIn, 15_000))
        val shown = c.tick(20_000, typing).single() as Effect.ShowPeek // 20 s from the first decision
        assertTrue(shown.first)
        assertFalse(shown.offer.quiet)
    }

    /** Demo builds: the caps are off, so the same contact brings the blob back after seconds. */
    @Test
    fun demoTimingsLetTheBlobComeBackQuickly() {
        val c = InterventionController(Timings.DEMO)
        c.onDecision("a", AppId.INSTAGRAM, checkIn, 0)
        c.tick(20_000, idle)
        c.onDismiss(21_000)
        assertFalse(c.onDecision("a", AppId.INSTAGRAM, checkIn, 30_000))
        assertTrue(c.onDecision("a", AppId.INSTAGRAM, checkIn, 21_000 + 16_000))
    }

    @Test
    fun urgentIsQuietWhileItsReofferIsPendingAndFreshAgainAfterTheSnooze() {
        val c = c()
        c.onDecision("a", AppId.INSTAGRAM, urgent, 0)
        c.tick(3_000, idle)
        c.onDismiss(5_000)
        // New threats in the next minutes do not pop the blob back up: it returns once by itself.
        assertFalse(c.onDecision("a", AppId.INSTAGRAM, urgent, 60_000))
        c.tick(5_000 + 600_000, idle)
        c.tick(5_000 + 603_000, idle)
        c.onDismiss(700_000)
        assertFalse(c.onDecision("a", AppId.INSTAGRAM, urgent, 800_000))
        // A day later the contact is treated as new again.
        assertTrue(c.onDecision("a", AppId.INSTAGRAM, urgent, 700_000 + 25 * 3_600_000L))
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
