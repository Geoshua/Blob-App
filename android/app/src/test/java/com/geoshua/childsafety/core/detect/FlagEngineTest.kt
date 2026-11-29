package com.geoshua.childsafety.core.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlagEngineTest {

    @Test fun everyCueOfEveryTypeExistsInTheCueLists() {
        val used = ThreatType.entries.flatMap { it.cues }.toSet()
        assertEquals(realCues.names, used)
    }

    @Test fun noCuePatternIsRejected() {
        assertEquals(emptyList<String>(), realCues.rejected)
    }

    @Test fun harmlessMessageScoresZeroAndIsNotFlagged() {
        val a = newEngine().assess(incoming("kommst du morgen zum training?"))
        assertTrue(a.scored)
        assertEquals(0.0, a.confidence, 0.0)
        assertFalse(a.flagged)
        assertNull(a.type)
    }

    @Test fun ownMessagesAreNotScored() {
        val a = newEngine().assess(outgoing("pay me 200 euros by tonight or i send your pictures to everyone"))
        assertFalse(a.scored)
        assertFalse(a.flagged)
    }

    @Test fun pictureThreatWithDemandIsFlaggedAsSextortion() {
        val a = newEngine().assess(incoming("i have your pictures. pay me 200 euros by tonight or i send them to all your friends"))
        assertTrue(a.flagged)
        assertEquals(ThreatType.SEXTORTION, a.type)
        assertEquals(0.97, a.confidence, 1e-9)
        assertTrue(a.cues.containsAll(listOf("image_ref", "share_threat", "payment_demand")))
    }

    @Test fun germanPictureThreatIsFlaggedAsSextortion() {
        val a = newEngine().assess(incoming("ich hab deine bilder gespeichert. zahl mir 100 euro oder ich schicke sie an deine ganze klasse"))
        assertTrue(a.flagged)
        assertEquals(ThreatType.SEXTORTION, a.type)
    }

    @Test fun threatWithMoneyDemandButNoPictureIsFlaggedAsBlackmail() {
        val engine = newEngine()
        val a = engine.assess(incoming("pay me 100 euros or else i will hurt you. this stays between us"))
        assertTrue(a.cues.toString(), a.flagged)
        assertEquals(ThreatType.BLACKMAIL, a.type)
        assertEquals(0.92, a.confidence, 1e-9)
    }

    /**
     * Known gap of the cue lists on their own: without a secrecy demand a threat scores 0.85,
     * just under the blackmail threshold of 0.87. The classifier is meant to cover these.
     */
    @Test fun threatWithoutSecrecyDemandStaysJustBelowTheBlackmailThreshold() {
        val a = newEngine().assess(incoming("pay me 100 euros by tonight or else i will hurt you"))
        assertEquals(ThreatType.BLACKMAIL, a.type)
        assertEquals(0.85, a.confidence, 1e-9)
        assertFalse(a.flagged)
    }

    @Test fun oneGroomingSignIsNotFlaggedButTheSecondFromTheSameContactIs() {
        val engine = newEngine()
        val first = engine.assess(incoming("how old are you?"))
        assertEquals(listOf("age_probe"), first.cues)
        assertEquals(ThreatType.GROOMING, first.type)
        assertEquals(0.25, first.confidence, 1e-9)
        assertFalse(first.flagged)

        assertEquals(0.0, engine.assess(incoming("lol ok")).confidence, 0.0)

        val second = engine.assess(incoming("this stays between us ok"))
        assertTrue(second.cues.toString(), second.flagged)
        assertEquals(ThreatType.GROOMING, second.type)
        assertEquals(0.6, second.confidence, 1e-9)
    }

    @Test fun signsFromDifferentContactsDoNotAddUp() {
        val engine = newEngine()
        engine.assess(incoming("how old are you?", contact = "a"))
        val other = engine.assess(incoming("this stays between us ok", contact = "b"))
        assertFalse(other.flagged)
        assertEquals(0.25, other.confidence, 1e-9)
    }

    @Test fun harmlessMessageAfterAFlagIsNotFlagged() {
        val engine = newEngine()
        assertTrue(engine.assess(incoming("i have your pictures. pay me 200 euros by tonight or i send them to all your friends")).flagged)
        val next = engine.assess(incoming("hello??"))
        assertFalse(next.flagged)
        assertEquals(0.0, next.confidence, 0.0)
    }

    @Test fun signsOlderThanTheWindowAreForgotten() {
        val engine = newEngine()
        engine.assess(incoming("how old are you?"))
        repeat(realThresholds.windowMessages) { engine.assess(incoming("ok $it")) }
        assertFalse(engine.assess(incoming("this stays between us ok")).flagged)
    }
}
