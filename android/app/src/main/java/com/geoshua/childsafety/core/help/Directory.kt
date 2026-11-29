package com.geoshua.childsafety.core.help

/** What a contact is for. Decides its place in the list and its wording. */
enum class ContactKind { EMERGENCY, COUNSELLING, SPECIALIST_COUNSELLING, IMAGE_REMOVAL, POLICE }

/**
 * One place the child can turn to. Exactly one of [number] and [url] is set: the app opens the
 * dialler or the browser and never sends anything itself (it has no internet permission).
 *
 * [revealsNumber]: a phone call can show the caller's number to the service; the screen says so
 * before the child taps (SPEC-web.md 5).
 */
data class HelpContact(
    val id: String,
    val kind: ContactKind,
    val number: String? = null,
    val url: String? = null,
) {
    val revealsNumber: Boolean get() = number != null && kind != ContactKind.EMERGENCY
}

/**
 * The fixed contact list (seed list of SPEC-web.md 4.2). Names, descriptions and hours are string
 * resources keyed by [HelpContact.id]. Nothing here comes from a chat or from the network.
 *
 * Every entry must be checked against the service's own site before a release.
 */
object Directory {
    val EMERGENCY = HelpContact("police_110", ContactKind.EMERGENCY, number = "110")
    val NUMMER_GEGEN_KUMMER = HelpContact("nummer_gegen_kummer", ContactKind.COUNSELLING, number = "116111")
    val KRISENCHAT = HelpContact("krisenchat", ContactKind.COUNSELLING, url = "https://krisenchat.de/")
    val HILFE_TELEFON = HelpContact("hilfe_telefon", ContactKind.SPECIALIST_COUNSELLING, number = "08002255530")
    val JUUUPORT = HelpContact("juuuport", ContactKind.COUNSELLING, url = "https://www.juuuport.de/")
    val TAKE_IT_DOWN = HelpContact("take_it_down", ContactKind.IMAGE_REMOVAL, url = "https://takeitdown.ncmec.org/")

    /**
     * The police's shared online portal. It asks for the federal state first and then leads to
     * that state's own Onlinewache, so one address serves every state.
     */
    val ONLINEWACHE = HelpContact("onlinewache", ContactKind.POLICE, url = "https://portal.onlinewache.polizei.de/de/")

    /**
     * In reading order: people to talk to first, a text channel before a phone call (most
     * children will not phone), then image removal, then the police report. 110 is not in this
     * list: the screen pins it on its own, above everything.
     */
    val HELP: List<HelpContact> = listOf(KRISENCHAT, NUMMER_GEGEN_KUMMER, HILFE_TELEFON, JUUUPORT, TAKE_IT_DOWN, ONLINEWACHE)

    val ALL: List<HelpContact> = listOf(EMERGENCY) + HELP

    /** The only numbers this app may put into the dialler from the help screen. */
    val NUMBERS: Set<String> = ALL.mapNotNull { it.number }.toSet()

    /** The only addresses the help screen may open. */
    val URLS: Set<String> = ALL.mapNotNull { it.url }.toSet()
}
