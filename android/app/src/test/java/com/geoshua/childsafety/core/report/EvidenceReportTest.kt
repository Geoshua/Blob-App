package com.geoshua.childsafety.core.report

import com.geoshua.childsafety.core.evidence.EvidenceEntry
import com.geoshua.childsafety.core.evidence.Masking
import com.geoshua.childsafety.core.evidence.VerifyResult
import com.geoshua.childsafety.core.evidence.VisibleMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC-v2.md 8: report fields, payment details from the saved messages, the German statement. */
class EvidenceReportTest {

    private val input = ReportInput(
        platformPkg = "com.instagram.android", username = "lena.x_22", town = "München",
        firstContact = "28.11.2026, 20:40 Uhr", firstThreat = "28.11.2026, 21:41 Uhr", lastMessage = "",
        threat = StatementThreat.PICTURES, paid = false,
        otherTexts = listOf("send 200€ in 1 hour or your followers see it", "paypal me at scam.guy@example.com"),
        screenshotCount = 3,
    )

    @Test fun paymentDetailsAreFoundInTheMessages() {
        val p = PaymentFinder.find(input.otherTexts)
        assertEquals("200€", p.amount)
        assertEquals("1 hour", p.deadline)
        assertTrue(p.methods.contains("PayPal"))
        assertEquals(listOf("scam.guy@example.com"), p.emails)
        assertEquals(listOf("scam.guy@example.com"), p.identifiers)
    }

    @Test fun ibanPaypalLinkAndWalletAreFound() {
        val p = PaymentFinder.find(
            listOf(
                "Überweis 150 Euro auf DE89 3704 0044 0532 0130 00 in 30 Minuten.",
                "or paypal.me/scam.guy. or btc to bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
            )
        )
        assertEquals("150 Euro", p.amount)
        assertEquals("30 Minuten", p.deadline)
        assertEquals(listOf("DE89 3704 0044 0532 0130 00"), p.ibans)
        assertEquals(listOf("paypal.me/scam.guy"), p.paypalLinks)
        assertEquals(listOf("bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq"), p.wallets)
        assertTrue(p.methods.containsAll(listOf("PayPal", "Kryptowährung", "Überweisung")))
    }

    @Test fun nothingIsFoundInAHarmlessChat() {
        val p = PaymentFinder.find(listOf("see you at 5", "ok"))
        assertTrue(p.isEmpty)
        assertNull(p.amount)
    }

    @Test fun reportFieldsAreFilledFromTheEvidence() {
        assertEquals("Internet – Instagram; Wohnort: München", StatementText.place(input))
        val text = StatementText.statement(input)
        assertTrue(text, text.contains("Am 28.11.2026, 20:40 Uhr schrieb mich das Konto lena.x_22 auf Instagram an."))
        assertTrue(text, text.contains("forderte die Person 200€ per PayPal innerhalb von 1 hour"))
        assertTrue(text, text.contains("drohte, Bilder von mir an andere Personen zu schicken."))
        assertTrue(text, text.contains("Ich habe nicht gezahlt."))
        assertTrue(text, text.contains("3 Screenshots"))
        assertFalse(text, text.contains("{"))
        assertTrue(StatementText.timeText(input).contains("Letzte Nachricht: ${StatementText.MISSING}"))
        assertTrue(StatementText.otherPerson(input).contains("Genannte Zahlungsdaten: scam.guy@example.com"))
    }

    @Test fun missingFactsAreMarkedNotInvented() {
        val empty = ReportInput("com.whatsapp", "", "", "", "", "", threat = null, paid = null, otherTexts = emptyList(), screenshotCount = 0)
        val text = StatementText.statement(empty)
        assertTrue(text, text.contains(StatementText.MISSING))
        assertTrue(text, text.contains("forderte die Person Geld und drohte, ${StatementText.MISSING}."))
        // Whether the child paid, and that there are screenshots, is only said when it is known.
        assertFalse(text, text.contains("gezahlt"))
        assertFalse(text, text.contains("Screenshots"))
        assertTrue(StatementText.otherPerson(empty).contains(StatementText.MISSING))
        assertEquals("Internet – WhatsApp", StatementText.place(empty))
        assertTrue(StatementText.statement(empty.copy(paid = true)).contains("Ich habe gezahlt."))
    }

    @Test fun translationUsesTheChildsWords() {
        val english = StatementWords(
            template = "On {firstContact} the account {user} wrote to me on {platform}. From {firstThreat} the person demanded {demand} and threatened to {threat}.",
            threatPictures = "send pictures of me to other people", threatHarm = "harm me",
            paidYes = "I paid.", paidNo = "I did not pay.",
            evidence = "Evidence: {n} screenshots and a log with hash values are attached.",
            money = "money", by = "by", within = "within", missing = "[please add]",
        )
        val text = StatementText.statement(input.copy(firstThreat = ""), english)
        assertTrue(text, text.contains("From [please add] the person demanded 200€ by PayPal within 1 hour"))
        assertTrue(text, text.endsWith("I did not pay. Evidence: 3 screenshots and a log with hash values are attached."))
    }

    @Test fun timesArePrefilledInGermanTime() {
        assertEquals("28.11.2026, 21:00 Uhr", StatementText.dateTime(1_795_896_000_000))
        assertEquals("", StatementText.dateTime(null))
    }

    @Test fun documentSaysWhereTheTimesComeFrom() {
        val entry = EvidenceEntry(
            index = 0, caseId = "c_test", capturedAtUtc = "2026-11-28T20:42:13.512Z", timeZone = "Europe/Berlin",
            autoTime = false, elapsedRealtimeMs = 123_456, bootCount = 7,
            app = "com.instagram.android", conversationTitle = "lena.x_22",
            messagesVisible = listOf(VisibleMessage("OTHER", "send 200€", "21:41")),
            screenshotSha256 = "ab".repeat(32), textSha256 = "cd".repeat(32),
            maskedRegions = emptyList(), keptRegions = emptyList(), maskPolicy = Masking.POLICY_MEDIA,
            cueNames = listOf("threat_expose"), prevEntryHash = "0".repeat(64), entryHash = "ef".repeat(32), signature = "sig",
        )
        val lines = ReportDocument.lines("c_test", "29.11.2026, 10:00 Uhr", input, "Mein Text.", listOf(entry), VerifyResult.Ok(1))
        val all = lines.joinToString("\n") { it.text }

        assertEquals(DocLine.Style.HEADING, lines.first().style)
        assertTrue(all.contains("Times come from the phone. The order of the captures and that nothing was changed afterwards are proven by the signature."))
        assertTrue(all.contains("Die Zeiten stammen vom Telefon."))
        assertTrue(all.contains(ReportDocument.MASK_STATEMENT))
        assertTrue(all.contains("Mein Text."))
        assertTrue(all.contains("automatische Uhrzeit: aus · seit Start: 123456 ms · Startzähler: 7"))
        assertTrue(all.contains("OTHER 21:41: send 200€"))
        assertTrue(all.contains("ab".repeat(32)))
        assertTrue(all.contains("von 1 Einträgen sind unverändert"))
        // No timestamp server exists in this app, and the document must not suggest one.
        assertFalse(all.contains("RFC 3161"))
        assertFalse(all.contains(".tsr"))

        val broken = ReportDocument.lines("c_test", "x", input, "t", listOf(entry), VerifyResult.Broken(0, "screenshot"))
        assertTrue(broken.any { it.text.contains("fehlgeschlagen bei Eintrag 0: screenshot") })
        val none = ReportDocument.lines("", "x", input, "t", emptyList(), VerifyResult.Ok(0))
        assertTrue(none.any { it.text == "Keine Screenshots gesichert." })
    }

    @Test fun exportsExpireAfterADay() {
        val day = ExportRetention.MAX_AGE_MS
        assertFalse(ExportRetention.expired(lastModifiedMs = 1_000, nowMs = 1_000 + day - 1))
        assertTrue(ExportRetention.expired(lastModifiedMs = 1_000, nowMs = 1_000 + day))
        // Clock moved back since the export was written: its age is unknown, so it goes.
        assertTrue(ExportRetention.expired(lastModifiedMs = 5_000, nowMs = 1_000))
    }
}
