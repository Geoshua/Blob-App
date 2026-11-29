package com.geoshua.childsafety.core.handoff

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.questionnaire.QFlag
import com.geoshua.childsafety.core.risk.Scenario

enum class AgeBand(val key: String) { UNDER_13("u13"), AGE_13_15("13-15"), AGE_16_17("16-17") }

enum class Language(val key: String, /** Translated but not yet checked by a native speaker (SPEC-v2.md 10). */ val draft: Boolean = false) {
    DE("de"), EN("en"),
    AR("ar", draft = true), UK("uk", draft = true), FA("fa", draft = true),

    /** Kurdish, Kurmanji dialect, Latin script. */
    KMR("kmr", draft = true),
    ES("es", draft = true);

    companion object {
        /**
         * German for German system language, English for everything else. The draft languages
         * are never picked from the phone's language: unchecked text is only shown to someone
         * who chose it in the settings.
         */
        fun fromTag(tag: String?): Language = if (tag?.lowercase()?.startsWith("de") == true) DE else EN
    }
}

/** ISO 3166 country or ISO 3166-2 federal state; never anything finer (SPEC-app.md 8.3). */
enum class Region(val key: String) {
    DE("DE"), DE_BW("DE-BW"), DE_BY("DE-BY"), DE_BE("DE-BE"), DE_BB("DE-BB"), DE_HB("DE-HB"),
    DE_HH("DE-HH"), DE_HE("DE-HE"), DE_MV("DE-MV"), DE_NI("DE-NI"), DE_NW("DE-NW"), DE_RP("DE-RP"),
    DE_SL("DE-SL"), DE_SN("DE-SN"), DE_ST("DE-ST"), DE_SH("DE-SH"), DE_TH("DE-TH"),
}

/**
 * Everything the help page may learn. Every field is an enum, so no text, name, contact key,
 * timestamp, device id or coordinate can reach the URL: there is no field to put one in.
 */
data class Payload(
    val scenario: Scenario,
    val flags: Set<QFlag> = emptySet(),
    val ageBand: AgeBand? = null,
    val language: Language = Language.EN,
    val region: Region? = null,
    val platform: AppId? = null,
)

/** Builds the hand-off URL of SPEC-app.md 3.7 / SPEC-web.md 8. The payload goes in the fragment. */
object PayloadBuilder {
    const val VERSION = 1

    fun fragment(p: Payload): String = buildList {
        add("v=$VERSION")
        add("s=${p.scenario.key}")
        if (p.flags.isNotEmpty()) add("f=${p.flags.sortedBy { it.ordinal }.joinToString(",") { it.key }}")
        p.ageBand?.let { add("a=${it.key}") }
        add("l=${p.language.key}")
        p.region?.let { add("r=${it.key}") }
        p.platform?.let { add("p=${it.name.lowercase()}") }
    }.joinToString("&")

    /** [base] e.g. `https://example.org/help/`; anything after a `#` in it is dropped. */
    fun url(base: String, p: Payload): String = base.substringBefore('#') + "#" + fragment(p)
}
