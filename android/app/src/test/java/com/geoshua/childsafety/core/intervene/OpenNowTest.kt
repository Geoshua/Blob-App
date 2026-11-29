package com.geoshua.childsafety.core.intervene

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.risk.Decision
import com.geoshua.childsafety.core.risk.Scenario
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The child taps the buddy on the home screen: the conversation opens at once, without the peek. */
class OpenNowTest {
    private val env = Env(keyboardOpen = false, blocked = false)

    @Test fun fromIdleTheDialogOpensWithoutAPeek() {
        val c = InterventionController()
        val effects = c.openNow("asked-1", Scenario.UNSURE)
        assertEquals(1, effects.size)
        val open = effects.single() as Effect.OpenDialog
        assertEquals(Scenario.UNSURE, open.offer.scenario)
        assertEquals(false, open.offer.urgent)
        assertEquals(Phase.OPEN, c.phase)
        assertTrue("nothing peeks afterwards", c.tick(10_000, env).none { it is Effect.ShowPeek })
    }

    @Test fun aCheckInTheBuddyWasAboutToShowIsTheOneThatOpens() {
        val c = InterventionController()
        c.onDecision("real", AppId.INSTAGRAM, Decision.Urgent(Scenario.SEXTORTION), 0, setOf("deadline"))
        assertEquals(Phase.WAITING, c.phase)
        val open = c.openNow("asked-1", Scenario.UNSURE).single() as Effect.OpenDialog
        assertEquals("real", open.offer.contactKey)
        assertEquals(Scenario.SEXTORTION, open.offer.scenario)
        assertTrue(open.offer.urgent)
        assertEquals(setOf("deadline"), open.offer.cues)
    }

    @Test fun aPutAwayDialogComesBackWhereItWas() {
        val c = InterventionController()
        val first = (c.openNow("asked-1", Scenario.UNSURE).single() as Effect.OpenDialog).offer
        c.onPutAway()
        assertEquals(Phase.AWAY, c.phase)
        val again = c.openNow("asked-2", Scenario.MEETING).single() as Effect.OpenDialog
        assertEquals(first, again.offer)
    }

    @Test fun tappingAgainWhileOpenDoesNothing() {
        val c = InterventionController()
        c.openNow("asked-1", Scenario.UNSURE)
        assertTrue(c.openNow("asked-2", Scenario.UNSURE).isEmpty())
    }

    @Test fun notNowAfterwardsLeavesNoTrace() {
        val c = InterventionController()
        c.openNow("asked-1", Scenario.UNSURE)
        assertEquals(listOf(Effect.Hide), c.onDismiss(1_000))
        assertEquals(Phase.IDLE, c.phase)
        // The next tap opens a fresh conversation: the snooze belongs to the old one-off key.
        assertEquals(1, c.openNow("asked-2", Scenario.UNSURE).size)
    }
}
