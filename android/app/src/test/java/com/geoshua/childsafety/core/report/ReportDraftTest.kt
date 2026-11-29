package com.geoshua.childsafety.core.report

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.risk.Scenario
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportDraftTest {
    private val full = ReportDraft(
        platform = AppId.INSTAGRAM, otherAccount = " lena_2009 ", threat = ThreatType.SEXTORTION,
        firstContact = "3. März", firstThreat = "5. März", lastMessage = "heute",
        town = "Augsburg", amount = "200 €", method = "PayPal", deadline = "morgen", payTo = "x@example.org",
    )

    @Test
    fun emptyDraftStillGivesAStatementAndNoFields() {
        val d = ReportDraft()
        assertTrue(d.fields(german = true).isEmpty())
        assertFalse(d.hasPayment)
        assertEquals(
            "Ich möchte Anzeige erstatten. Ein Account hat mich online angeschrieben. " +
                "Den Chat habe ich nicht gelöscht. Ich kann ihn zeigen.",
            d.germanStatement(),
        )
    }

    @Test
    fun statementCarriesEveryAnswerInBothLanguages() {
        for (s in listOf(full.germanStatement(), full.englishStatement())) {
            for (part in listOf("Instagram", "lena_2009", "3. März", "5. März", "heute", "Augsburg", "200 €", "PayPal", "morgen", "x@example.org")) {
                assertTrue("$part in $s", part in s)
            }
            assertFalse("no empty brackets or double spaces", "  " in s || "()" in s)
        }
        assertTrue("Erpressung" in full.germanStatement())
        assertTrue("Blackmail" in full.englishStatement())
    }

    @Test
    fun fieldsAreTrimmedAndEmptyOnesLeftOut() {
        val fields = ReportDraft(otherAccount = " a ", town = "   ").fields(german = false)
        assertEquals(listOf("Username of the other account" to "a"), fields)
        assertEquals(11, full.fields(german = true).size)
    }

    @Test
    fun paymentSentenceOnlyWhenSomethingWasAsked() {
        assertFalse("gefordert" in ReportDraft(town = "Ulm").germanStatement())
        assertTrue("gefordert (Betrag: 50 €)." in ReportDraft(amount = "50 €").germanStatement())
    }

    @Test
    fun threatFollowsTheCheckInScenario() {
        assertEquals(ThreatType.SEXTORTION, ThreatType.forScenario(Scenario.SEXTORTION))
        assertEquals(ThreatType.GROOMING, ThreatType.forScenario(Scenario.MEETING))
        assertNull(ThreatType.forScenario(Scenario.UNSURE))
        assertNull(ThreatType.forScenario(null))
    }

    @Test
    fun reportTextListsGermanFieldsThenStatementThenTranslation() {
        val text = ReportText.build(full, full.germanStatement(), full.englishStatement(), german = false)
        val fields = text.indexOf("Plattform: Instagram")
        val statement = text.indexOf("Beschreibung:")
        val translation = text.indexOf("Translation:")
        assertTrue(fields in 0 until statement && statement < translation)
        assertFalse("Translation:" in ReportText.build(full, full.germanStatement(), null, german = true))
    }
}
