package com.geoshua.childsafety.core.report

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.risk.Scenario

/** What the other person did, in the words of the Onlinewache form. */
enum class ThreatType(val german: String, val english: String) {
    SEXTORTION("Erpressung mit intimen Bildern (Sextortion)", "Blackmail with intimate pictures (sextortion)"),
    IMAGE_PRESSURE("Drängen, intime Bilder zu schicken", "Pressure to send intimate pictures"),
    UNWANTED_IMAGE("Unerwünschte sexuelle Bilder erhalten", "Received unwanted sexual pictures"),
    GROOMING("Sexuelle Annäherung an ein Kind (Cybergrooming)", "Sexual approach to a child (cybergrooming)"),
    BLACKMAIL("Erpressung oder Bedrohung", "Blackmail or threat"),
    OTHER("Anderes", "Something else");

    companion object {
        fun forScenario(scenario: Scenario?): ThreatType? = when (scenario) {
            Scenario.SEXTORTION -> SEXTORTION
            Scenario.IMAGE_PRESSURE -> IMAGE_PRESSURE
            Scenario.UNWANTED_IMAGE -> UNWANTED_IMAGE
            Scenario.GROOMING_SIGNS, Scenario.MEETING -> GROOMING
            Scenario.SCAM -> BLACKMAIL
            Scenario.UNSURE, null -> null
        }
    }
}

/**
 * The police report the child is preparing (SPEC-v2.md 8). It lives in memory while the report
 * screen is open and is never written to the phone, except as the export the child asks for.
 *
 * Everything is typed or chosen by the child. Empty fields are left out of the text.
 */
data class ReportDraft(
    val platform: AppId? = null,
    val otherAccount: String = "",
    val threat: ThreatType? = null,
    val firstContact: String = "",
    val firstThreat: String = "",
    val lastMessage: String = "",
    val town: String = "",
    val amount: String = "",
    val method: String = "",
    val deadline: String = "",
    /** IBAN, PayPal link, crypto wallet or e-mail the other person named. */
    val payTo: String = "",
) {
    val hasPayment: Boolean get() = listOf(amount, method, deadline, payTo).any { it.isNotBlank() }

    /** The filled-in form fields, as (label, value) in the order of the Onlinewache form. */
    fun fields(german: Boolean): List<Pair<String, String>> {
        fun l(de: String, en: String) = if (german) de else en
        return listOf(
            l("Plattform", "Platform") to platform?.let(::platformName).orEmpty(),
            l("Benutzername des anderen Accounts", "Username of the other account") to otherAccount,
            l("Art des Vorfalls", "What happened") to threat?.let { if (german) it.german else it.english }.orEmpty(),
            l("Erster Kontakt", "First contact") to firstContact,
            l("Erste Drohung", "First threat") to firstThreat,
            l("Letzte Nachricht", "Last message") to lastMessage,
            l("Mein Wohnort", "My town") to town,
            l("Geforderter Betrag", "Amount demanded") to amount,
            l("Zahlungsweg", "Payment method") to method,
            l("Gesetzte Frist", "Deadline given") to deadline,
            l("Zahlung an (IBAN, PayPal, Wallet, E-Mail)", "Pay to (IBAN, PayPal, wallet, e-mail)") to payTo,
        ).map { it.first to it.second.trim() }.filter { it.second.isNotEmpty() }
    }

    /** The statement for the police, in German: the language the form is read in. */
    fun germanStatement(): String = statement(german = true)

    /** The same statement in English, so the child can check what the German one says. */
    fun englishStatement(): String = statement(german = false)

    private fun statement(german: Boolean): String {
        fun l(de: String, en: String) = if (german) de else en
        val app = platform?.let(::platformName)
        val who = otherAccount.trim()
        val out = ArrayList<String>()

        out += l("Ich möchte Anzeige erstatten.", "I want to report a crime.")
        out += when {
            app != null && who.isNotEmpty() -> l(
                "Auf $app hat mich der Account „$who“ angeschrieben.",
                "On $app, the account \"$who\" wrote to me.",
            )
            app != null -> l("Auf $app hat mich ein Account angeschrieben.", "On $app, an account wrote to me.")
            who.isNotEmpty() -> l("Der Account „$who“ hat mich angeschrieben.", "The account \"$who\" wrote to me.")
            else -> l("Ein Account hat mich online angeschrieben.", "An account wrote to me online.")
        }
        threat?.let { out += l("Es geht um: ${it.german}.", "It is about: ${it.english}.") }
        firstContact.trim().takeIf { it.isNotEmpty() }?.let { out += l("Erster Kontakt: $it.", "First contact: $it.") }
        firstThreat.trim().takeIf { it.isNotEmpty() }?.let { out += l("Erste Drohung: $it.", "First threat: $it.") }
        lastMessage.trim().takeIf { it.isNotEmpty() }?.let { out += l("Letzte Nachricht: $it.", "Last message: $it.") }

        if (hasPayment) {
            val parts = listOfNotNull(
                amount.trim().takeIf { it.isNotEmpty() }?.let { l("Betrag: $it", "amount: $it") },
                method.trim().takeIf { it.isNotEmpty() }?.let { l("Zahlungsweg: $it", "method: $it") },
                deadline.trim().takeIf { it.isNotEmpty() }?.let { l("Frist: $it", "deadline: $it") },
                payTo.trim().takeIf { it.isNotEmpty() }?.let { l("Zahlung an: $it", "pay to: $it") },
            )
            out += l("Die Person hat Geld oder etwas anderes gefordert (", "The person demanded money or something else (") +
                parts.joinToString("; ") + ")."
        }
        town.trim().takeIf { it.isNotEmpty() }?.let { out += l("Ich wohne in $it.", "I live in $it.") }
        out += l(
            "Den Chat habe ich nicht gelöscht. Ich kann ihn zeigen.",
            "I have not deleted the chat. I can show it.",
        )
        return out.joinToString(" ")
    }

    companion object {
        fun platformName(app: AppId): String = when (app) {
            AppId.WHATSAPP -> "WhatsApp"
            AppId.INSTAGRAM -> "Instagram"
            AppId.SNAPCHAT -> "Snapchat"
            AppId.DISCORD -> "Discord"
            AppId.TELEGRAM -> "Telegram"
            AppId.TIKTOK -> "TikTok"
            AppId.GOOGLE_MESSAGES -> "SMS (Google Messages)"
        }
    }
}

/** The whole report as plain text: what is copied, shared and printed into the PDF. */
object ReportText {
    fun build(draft: ReportDraft, germanStatement: String, translation: String?, german: Boolean): String = buildString {
        appendLine(if (german) "Vorbereitung für die Onlinewache" else "Prepared for the Onlinewache (police online report)")
        appendLine()
        // The form is German: the fields are always given in German, with the child's language beside it.
        for ((label, value) in draft.fields(german = true)) appendLine("$label: $value")
        appendLine()
        appendLine("Beschreibung:")
        appendLine(germanStatement.trim())
        if (!translation.isNullOrBlank()) {
            appendLine()
            appendLine("Translation:")
            appendLine(translation.trim())
        }
    }.trimEnd()
}
