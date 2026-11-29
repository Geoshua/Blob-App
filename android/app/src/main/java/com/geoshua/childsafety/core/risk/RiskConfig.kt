package com.geoshua.childsafety.core.risk

import org.json.JSONObject

/**
 * Weights, thresholds and caps of the risk engine. Read from the bundled `risk/config.json`, so
 * they can be tuned without code changes (SPEC-app.md 3.3).
 */
data class RiskConfig(
    /** Score added per cue name of text-model/cues.json. */
    val weights: Map<String, Double>,
    val halfLifeHours: Double,
    val newContactDays: Int,
    val newContactFactor: Double,
    val groupFactor: Double,
    val peekScore: Double,
    val checkInScore: Double,
    /** Any of these cue sets found together in one burst gives `Urgent(SEXTORTION)`; across the window, a check-in. */
    val hardCombinations: List<Set<String>>,
    val capsEnabled: Boolean,
    val perContactHours: Int,
    val perWeek: Int,
    val trustDays: Int,
    /** Weight factor for a cue that only the stage model found (SPEC-v2.1.md 1.4). */
    val modelOnlyFactor: Double = 0.5,
) {
    companion object {
        fun fromJson(json: String, capsEnabled: Boolean): RiskConfig {
            val root = JSONObject(json)
            val w = root.getJSONObject("weights")
            val combos = root.getJSONArray("hard_combinations")
            val caps = root.getJSONObject("caps")
            return RiskConfig(
                weights = w.keys().asSequence().associateWith { w.getDouble(it) },
                halfLifeHours = root.getDouble("half_life_hours"),
                newContactDays = root.getInt("new_contact_days"),
                newContactFactor = root.getDouble("new_contact_factor"),
                groupFactor = root.getDouble("group_factor"),
                peekScore = root.getDouble("peek_score"),
                checkInScore = root.getDouble("check_in_score"),
                hardCombinations = (0 until combos.length()).map { i ->
                    val a = combos.getJSONArray(i)
                    (0 until a.length()).map(a::getString).toSet()
                },
                capsEnabled = capsEnabled,
                perContactHours = caps.getInt("per_contact_hours"),
                perWeek = caps.getInt("per_week"),
                trustDays = caps.getInt("trust_days"),
                modelOnlyFactor = root.optDouble("model_only_factor", 0.5),
            )
        }
    }
}
