package com.geoshua.childsafety.core.settings

import com.geoshua.childsafety.core.handoff.Language
import com.geoshua.childsafety.core.handoff.Region

/**
 * How the buddy should address the child in languages whose grammar needs it (Arabic and
 * Ukrainian second-person forms, see localization/README.md). Never part of the hand-off payload.
 */
enum class Gender(val key: String) {
    GIRL("f"), BOY("m"), OTHER("x");

    companion object {
        fun fromKey(key: String?): Gender? = entries.firstOrNull { it.key == key }
    }
}

/**
 * What the child chose on the settings screen. Every field is a fixed choice, and `null` always
 * means "not chosen" or "prefer not to say": the app works without any of them.
 *
 * [language] `null` follows the phone's language. [region] is a federal state at the finest
 * (SPEC-app.md 8.3); there is no town, postcode or coordinate here.
 */
data class Profile(
    val language: Language? = null,
    val region: Region? = null,
    val gender: Gender? = null,
) {
    companion object {
        fun languageFromKey(key: String?): Language? = Language.entries.firstOrNull { it.key == key }
        fun regionFromKey(key: String?): Region? = Region.entries.firstOrNull { it.key == key }
    }
}

/** The 16 federal states, in the order of their German names. `Region.DE` is the whole country. */
object States {
    val ALL: List<Region> = Region.entries.filter { it != Region.DE }.sortedBy { nameOf(it) }

    /** The state's own (German) name: what the police portal lists, in every app language. */
    fun nameOf(region: Region): String = when (region) {
        Region.DE -> "Deutschland"
        Region.DE_BW -> "Baden-Württemberg"
        Region.DE_BY -> "Bayern"
        Region.DE_BE -> "Berlin"
        Region.DE_BB -> "Brandenburg"
        Region.DE_HB -> "Bremen"
        Region.DE_HH -> "Hamburg"
        Region.DE_HE -> "Hessen"
        Region.DE_MV -> "Mecklenburg-Vorpommern"
        Region.DE_NI -> "Niedersachsen"
        Region.DE_NW -> "Nordrhein-Westfalen"
        Region.DE_RP -> "Rheinland-Pfalz"
        Region.DE_SL -> "Saarland"
        Region.DE_SN -> "Sachsen"
        Region.DE_ST -> "Sachsen-Anhalt"
        Region.DE_SH -> "Schleswig-Holstein"
        Region.DE_TH -> "Thüringen"
    }
}
