package com.geoshua.childsafety.core.report

import com.geoshua.childsafety.core.evidence.EvidenceEntry
import com.geoshua.childsafety.core.evidence.VerifyResult

/** One paragraph of the report, with the style it is printed in. */
data class DocLine(val style: Style, val text: String) {
    enum class Style { HEADING, TEXT, STRONG, MONO }
}

/**
 * The content of report.pdf as plain lines, so it can be unit-tested; the Android side only
 * draws them. The document is for the German police, so it is German whatever language the
 * app is in (the two statements a reader must not miss are repeated in English).
 */
object ReportDocument {
    const val MASK_STATEMENT =
        "Alle Bild- und Videobereiche wurden im Moment der Aufnahme automatisch geschwärzt, bevor gespeichert wurde. " +
            "Es sind keine intimen Bilder enthalten. " +
            "(All picture and video areas were blacked out automatically at the moment of capture, before saving. " +
            "No intimate images are included.)"

    /** SPEC-v2.md 7: said plainly, because there is no timestamp server behind these times. */
    const val TIME_STATEMENT =
        "Die Zeiten stammen vom Telefon. Die Reihenfolge der Aufnahmen und dass danach nichts verändert wurde, " +
            "sind durch die Signatur belegt. " +
            "(Times come from the phone. The order of the captures and that nothing was changed afterwards " +
            "are proven by the signature.)"

    val VERIFY_STEPS = """
        1. log.json enthält alle Einträge. Jeder Eintrag enthält den SHA-256-Wert des geschwärzten Screenshots (screenshotSha256), den Hash des vorherigen Eintrags (prevEntryHash) und seinen eigenen Hash (entryHash).
        2. entryHash = SHA-256 über das kanonische JSON des Eintrags (Schlüssel alphabetisch sortiert, ohne Leerzeichen, ohne die Felder entryHash und signature).
        3. signature = ECDSA P-256 (SHA256withECDSA) über die 32 Bytes von entryHash. Der öffentliche Schlüssel steht im ersten Zertifikat von keystore_attestation.pem. Die Zertifikatskette (Android Key Attestation) muss auf einem getrennten, vertrauenswürdigen Rechner geprüft werden.
        4. Zeit: Es gibt keinen externen Zeitstempel. capturedAtUtc und timeZone sind die Uhr des Telefons; autoTime sagt, ob die automatische Uhrzeit eingeschaltet war. elapsedRealtimeMs (Millisekunden seit dem Start des Telefons) und bootCount (Zahl der Starts) lassen sich durch Verstellen der Uhr nicht ändern: Sie legen die Reihenfolge und die Abstände der Aufnahmen fest. Die Uhrzeiten der Nachrichten in den Screenshots stammen von der Chat-App und können beim Anbieter bestätigt werden.
        5. Die Screenshots prüfen: sha256sum screenshots/shot_NNN.png muss screenshotSha256 ergeben.
    """.trimIndent()

    /**
     * @param created when the report was made, already formatted.
     * @param statement the German description as the child left it.
     */
    fun lines(
        caseId: String,
        created: String,
        input: ReportInput,
        statement: String,
        entries: List<EvidenceEntry>,
        verified: VerifyResult,
    ): List<DocLine> {
        val out = ArrayList<DocLine>()
        fun heading(s: String) = out.add(DocLine(DocLine.Style.HEADING, s))
        fun text(s: String) = out.add(DocLine(DocLine.Style.TEXT, s))
        fun strong(s: String) = out.add(DocLine(DocLine.Style.STRONG, s))
        fun mono(s: String) = out.add(DocLine(DocLine.Style.MONO, s))

        heading("Beweisbericht – ${StatementText.platformName(input.platformPkg)}")
        text("Fall-ID: ${caseId.ifEmpty { "–" }}   ·   Erstellt: $created")
        strong(MASK_STATEMENT)
        strong(TIME_STATEMENT)

        heading("Tatort")
        text(StatementText.place(input))
        heading("Tatzeit")
        text(StatementText.timeText(input))
        heading("Anderes Konto")
        text(StatementText.otherPerson(input))
        heading("Sachverhalt")
        text(statement)

        heading("Zeitleiste der gesicherten Bildschirme")
        if (entries.isEmpty()) text("Keine Screenshots gesichert.")
        for (e in entries) {
            strong("#${e.index}  ${e.capturedAtUtc} (UTC)  ${e.conversationTitle}")
            text(
                "   Zeitzone ${e.timeZone} · automatische Uhrzeit: ${if (e.autoTime) "ein" else "aus"} · " +
                    "seit Start: ${e.elapsedRealtimeMs} ms · Startzähler: ${e.bootCount}" +
                    if (e.cueNames.isEmpty()) "" else " · Hinweise: ${e.cueNames.joinToString(", ")}"
            )
            for (m in e.messagesVisible) text("   ${m.sender}${m.shownTime?.let { " $it" } ?: ""}: ${m.text}")
        }

        heading("Hashwerte (SHA-256)")
        for (e in entries) {
            mono("#${e.index} Screenshot  ${e.screenshotSha256}")
            mono("#${e.index} Eintrag     ${e.entryHash}")
            mono("#${e.index} Maskierung  ${e.maskPolicy}")
        }
        strong(
            when (verified) {
                is VerifyResult.Ok -> "Prüfung auf dem Gerät: Kette und Signaturen von ${verified.entries} Einträgen sind unverändert."
                is VerifyResult.Broken -> "Prüfung auf dem Gerät fehlgeschlagen bei Eintrag ${verified.index}: ${verified.reason}."
            }
        )

        heading("So lässt sich das Protokoll prüfen")
        text(VERIFY_STEPS)
        return out
    }
}
