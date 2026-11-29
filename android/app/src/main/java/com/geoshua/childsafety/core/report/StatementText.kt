package com.geoshua.childsafety.core.report

import com.geoshua.childsafety.core.AppId
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The words of the statement in one language. [GERMAN] is what the police get; the report page
 * builds a second set from its string resources to show the child what the German says.
 *
 * [template] uses {firstContact} {user} {platform} {firstThreat} {demand} {threat};
 * [evidence] uses {n}.
 */
data class StatementWords(
    val template: String,
    val threatPictures: String,
    val threatHarm: String,
    val paidYes: String,
    val paidNo: String,
    val evidence: String,
    val money: String,
    val by: String,
    val within: String,
    val missing: String,
    /** Uses {case}. Empty: this language's gloss does not mention it. */
    val takeItDown: String = "",
) {
    companion object {
        val GERMAN = StatementWords(
            template = "Am {firstContact} schrieb mich das Konto {user} auf {platform} an. " +
                "Ab {firstThreat} forderte die Person {demand} und drohte, {threat}.",
            threatPictures = "Bilder von mir an andere Personen zu schicken",
            threatHarm = "mir zu schaden",
            paidYes = "Ich habe gezahlt.",
            paidNo = "Ich habe nicht gezahlt.",
            evidence = "Beweise: {n} Screenshots, Protokoll mit Hashwerten anbei.",
            money = "Geld",
            by = "per",
            within = "innerhalb von",
            missing = StatementText.MISSING,
            takeItDown = "Ich habe die Bilder bei Take It Down (NCMEC) gemeldet, Fallnummer {case}.",
        )
    }
}

/** The report fields as copyable text (SPEC-v2.md 8, ported from First10's ReportBuilder). */
object StatementText {
    const val MISSING = "[bitte ergänzen]"
    const val ONLINEWACHE_PORTAL = "https://portal.onlinewache.polizei.de/de/"

    /** The report goes to the German police, so its times are written in German time. */
    private val BERLIN = ZoneId.of("Europe/Berlin")
    private val DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm 'Uhr'", Locale.GERMANY).withZone(BERLIN)

    fun platformName(pkg: String): String = when (AppId.fromPackage(pkg)) {
        AppId.WHATSAPP -> "WhatsApp"
        AppId.INSTAGRAM -> "Instagram"
        AppId.SNAPCHAT -> "Snapchat"
        AppId.DISCORD -> "Discord"
        AppId.TELEGRAM -> "Telegram"
        AppId.TIKTOK -> "TikTok"
        AppId.GOOGLE_MESSAGES -> "Google Messages (SMS)"
        null -> pkg.ifBlank { MISSING }
    }

    /** Pre-fills a time field; blank when the time is not known. */
    fun dateTime(millis: Long?): String = millis?.let { DATE_TIME.format(Instant.ofEpochMilli(it)) }.orEmpty()

    fun place(input: ReportInput): String {
        val base = "Internet – ${platformName(input.platformPkg)}"
        return if (input.town.isBlank()) base else "$base; Wohnort: ${input.town.trim()}"
    }

    fun timeText(input: ReportInput): String =
        "Erster Kontakt: ${input.firstContact.orMissing()}\n" +
            "Erste Drohung: ${input.firstThreat.orMissing()}\n" +
            "Letzte Nachricht: ${input.lastMessage.orMissing()}"

    fun otherPerson(input: ReportInput): String {
        val p = PaymentFinder.find(input.otherTexts)
        val sb = StringBuilder("Benutzername / Anzeigename: ${input.username.orMissing()}\n")
        sb.append("Plattform: ${platformName(input.platformPkg)}\n")
        sb.append("Geforderte Zahlung: ${p.amount ?: MISSING}")
        if (p.methods.isNotEmpty()) sb.append(" per ${p.methods.joinToString(", ")}")
        p.deadline?.let { sb.append("\nGenannte Frist: $it") }
        if (p.identifiers.isNotEmpty()) sb.append("\nGenannte Zahlungsdaten: ${p.identifiers.joinToString(", ")}")
        return sb.toString()
    }

    /**
     * The factual text for the form's description field. With [StatementWords.GERMAN] it is the
     * statement itself (the child can edit it afterwards); with other words it is the
     * translation shown next to it.
     */
    fun statement(input: ReportInput, words: StatementWords = StatementWords.GERMAN): String {
        val threat = when (input.threat) {
            StatementThreat.PICTURES -> words.threatPictures
            StatementThreat.HARM -> words.threatHarm
            null -> words.missing
        }
        val sentences = ArrayList<String>()
        sentences += words.template
            .replace("{firstContact}", input.firstContact.trim().ifEmpty { words.missing })
            .replace("{user}", input.username.trim().ifEmpty { words.missing })
            .replace("{platform}", platformName(input.platformPkg))
            .replace("{firstThreat}", input.firstThreat.trim().ifEmpty { words.missing })
            .replace("{demand}", demand(PaymentFinder.find(input.otherTexts), words))
            .replace("{threat}", threat)
        // Said only if the child said it. First10 always wrote "I did not pay"; that may be untrue.
        when (input.paid) {
            true -> sentences += words.paidYes
            false -> sentences += words.paidNo
            null -> Unit
        }
        if (input.screenshotCount > 0) sentences += words.evidence.replace("{n}", input.screenshotCount.toString())
        // Only if the child typed one in: tells the police the pictures are already reported there.
        val case = input.takeItDownCase.trim()
        if (case.isNotEmpty() && words.takeItDown.isNotEmpty()) sentences += words.takeItDown.replace("{case}", case)
        return sentences.joinToString(" ")
    }

    private fun demand(p: PaymentDetails, words: StatementWords): String {
        val sb = StringBuilder(p.amount ?: words.money)
        if (p.methods.isNotEmpty()) sb.append(" ${words.by} ${p.methods.first()}")
        p.deadline?.let { sb.append(" ${words.within} $it") }
        return sb.toString()
    }

    private fun String.orMissing() = trim().ifEmpty { MISSING }
}
