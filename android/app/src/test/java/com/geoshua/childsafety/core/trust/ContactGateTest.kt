package com.geoshua.childsafety.core.trust

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.detect.FlagRecord
import com.geoshua.childsafety.core.detect.ThreatType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactGateTest {
    private val day = 24L * 60 * 60 * 1000
    private var clock = 1_000_000L
    private val gate = ContactGate(InMemoryTrustStore(), now = { clock })

    private fun flag(type: ThreatType, confidence: Double = 0.6, contact: String = "c1") =
        FlagRecord(clock, AppId.WHATSAPP, contact, null, type, confidence, emptyList())

    @Test fun contactWithoutAnswerIsAskedFirst() {
        assertEquals(GateResult.ASK_FIRST, gate.filter(flag(ThreatType.GROOMING)))
    }

    @Test fun knownAndOkIsQuietForThePeriodThenAskedAgain() {
        gate.answer(AppId.WHATSAPP, "c1", Familiarity.KNOWN_OK, QuietPeriod.WEEK)
        clock += 6 * day
        assertEquals(GateResult.SILENCE, gate.filter(flag(ThreatType.GROOMING)))
        assertTrue(gate.isQuiet("c1"))
        clock += 2 * day
        assertEquals(GateResult.ASK_FIRST, gate.filter(flag(ThreatType.GROOMING)))
        assertFalse(gate.isQuiet("c1"))
    }

    @Test fun sextortionAndBlackmailAreNeverSilenced() {
        gate.answer(AppId.WHATSAPP, "c1", Familiarity.KNOWN_OK, QuietPeriod.MONTH)
        assertEquals(GateResult.PASS, gate.filter(flag(ThreatType.SEXTORTION, 0.97)))
        assertEquals(GateResult.PASS, gate.filter(flag(ThreatType.BLACKMAIL, 0.92)))
    }

    @Test fun sextortionIsNotHeldBackForAQuestionEither() {
        assertEquals(GateResult.PASS, gate.filter(flag(ThreatType.SEXTORTION, 0.97)))
    }

    @Test fun strongGroomingEndsTheQuietPeriod() {
        gate.answer(AppId.WHATSAPP, "c1", Familiarity.KNOWN_OK, QuietPeriod.WEEK)
        assertEquals(GateResult.SILENCE, gate.filter(flag(ThreatType.GROOMING, 0.6)))
        assertEquals(GateResult.PASS, gate.filter(flag(ThreatType.GROOMING, 0.8)))
    }

    @Test fun unknownAndKnownNotOkNeverSilence() {
        gate.answer(AppId.WHATSAPP, "c1", Familiarity.UNKNOWN)
        gate.answer(AppId.WHATSAPP, "c2", Familiarity.KNOWN_NOT_OK, QuietPeriod.MONTH)
        assertEquals(GateResult.PASS, gate.filter(flag(ThreatType.GROOMING, 0.6, "c1")))
        assertEquals(GateResult.PASS, gate.filter(flag(ThreatType.GROOMING, 0.6, "c2")))
        assertFalse(gate.isQuiet("c2"))
    }

    @Test fun undoRestoresFlagsAtOnce() {
        gate.answer(AppId.WHATSAPP, "c1", Familiarity.KNOWN_OK, QuietPeriod.MONTH)
        gate.undo("c1")
        assertEquals(GateResult.ASK_FIRST, gate.filter(flag(ThreatType.GROOMING)))
        assertTrue(gate.entries().isEmpty())
    }

    @Test fun quietPeriodIsOneContactOnly() {
        gate.answer(AppId.WHATSAPP, "c1", Familiarity.KNOWN_OK)
        assertEquals(GateResult.ASK_FIRST, gate.filter(flag(ThreatType.GROOMING, 0.6, "c2")))
    }

    @Test fun blobIsHeldBackOnlyForAQuietContactAndNeverForHardThreats() {
        // Never asked about: shown as before.
        assertTrue(gate.allowsCheckIn("c1", hard = false, strongGrooming = false))
        gate.answer(AppId.WHATSAPP, "c1", Familiarity.KNOWN_OK, QuietPeriod.DAY)
        assertFalse(gate.allowsCheckIn("c1", hard = false, strongGrooming = false))
        // Urgent, sextortion, blackmail: always. Strong grooming: ends the quiet.
        assertTrue(gate.allowsCheckIn("c1", hard = true, strongGrooming = false))
        assertTrue(gate.allowsCheckIn("c1", hard = false, strongGrooming = true))
        // Another contact is not affected; after the period the contact is shown again.
        assertTrue(gate.allowsCheckIn("c2", hard = false, strongGrooming = false))
        clock += day
        assertTrue(gate.allowsCheckIn("c1", hard = false, strongGrooming = false))
    }

    @Test fun onlyKnownAndOkayHoldsTheBlobBack() {
        gate.answer(AppId.WHATSAPP, "c1", Familiarity.KNOWN_NOT_OK)
        gate.answer(AppId.WHATSAPP, "c2", Familiarity.UNKNOWN)
        assertTrue(gate.allowsCheckIn("c1", hard = false, strongGrooming = false))
        assertTrue(gate.allowsCheckIn("c2", hard = false, strongGrooming = false))
    }

    @Test fun strongGroomingNeedsAFlagAndHighConfidence() {
        assertTrue(gate.isStrongGrooming(ThreatType.GROOMING, flagged = true, confidence = 0.8))
        assertFalse(gate.isStrongGrooming(ThreatType.GROOMING, flagged = true, confidence = 0.6))
        assertFalse(gate.isStrongGrooming(ThreatType.GROOMING, flagged = false, confidence = 0.9))
        assertFalse(gate.isStrongGrooming(ThreatType.SEXTORTION, flagged = true, confidence = 0.9))
    }

    @Test fun longestQuietPeriodIsThirtyDays() {
        gate.answer(AppId.WHATSAPP, "c1", Familiarity.KNOWN_OK, QuietPeriod.entries.maxBy { it.days })
        assertEquals(30, QuietPeriod.entries.maxOf { it.days })
        clock += 30 * day
        assertEquals(GateResult.ASK_FIRST, gate.filter(flag(ThreatType.GROOMING)))
    }
}
