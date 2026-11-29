package com.geoshua.childsafety.core.detect.model

import org.json.JSONObject

/**
 * The labels of First10's per-message stage classifier. The order is the label order of its
 * head (`assets/model/head.bin`); do not reorder.
 */
enum class StageLabel {
    NEUTRAL, CONTACT_FLATTERY, PLATFORM_SWITCH, IMAGE_REQUEST,
    HAS_MATERIAL_CLAIM, THREAT_EXPOSE, PAYMENT_DEMAND, DEADLINE, GENERAL_THREAT
}

/** A second opinion on one message (SPEC-v2.1.md 1.2). The cue rules lead; this confirms and extends. */
fun interface StageModel {
    /** One probability per [StageLabel], or null if the model cannot answer. Text is used in memory only. */
    fun scores(text: String): FloatArray?
}

enum class FusionMode {
    /** The model is not run. */
    OFF,

    /** The model runs and its scores are shown on the debug screen; decisions are rules alone. */
    SHADOW,

    /** The model's opinion enters the cues (SPEC-v2.1.md 1.4). */
    ON,
}

/** How one model label maps to a cue. */
data class LabelRule(
    val cue: String,
    /** Rule hit and probability at least this: the cue is strong. */
    val tauLow: Float,
    /** No rule hit but probability at least this: the model adds the cue. Null: confirm only. */
    val tauHigh: Float?,
)

/** `detector/fusion.json`, copied from text-model/ at build time. */
data class FusionConfig(val mode: FusionMode, val labels: Map<StageLabel, LabelRule>) {
    companion object {
        val OFF = FusionConfig(FusionMode.OFF, emptyMap())

        fun fromJson(json: String): FusionConfig {
            val root = JSONObject(json)
            val labels = root.getJSONObject("labels")
            return FusionConfig(
                mode = FusionMode.valueOf(root.getString("mode").uppercase()),
                labels = labels.keys().asSequence().associate { name ->
                    val o = labels.getJSONObject(name)
                    StageLabel.valueOf(name) to LabelRule(
                        cue = o.getString("cue"),
                        tauLow = o.getDouble("tau_low").toFloat(),
                        tauHigh = if (o.optBoolean("add", false)) o.getDouble("tau_high").toFloat() else null,
                    )
                },
            )
        }
    }
}

/** The cues of one message after rules and model were put together. */
data class FusedCues(
    /** Rule cues plus the cues only the model found. */
    val cues: Set<String>,
    /** Cues the rule found and the model backs. */
    val strong: Set<String>,
    /** Cues the model found alone. */
    val modelOnly: Set<String>,
)

object CueFusion {
    /**
     * SPEC-v2.1.md 1.4. A rule hit always stays a cue, so the model can never lower recall. The
     * model can mark a rule hit as strong, and for the labels it is precise on it can add a cue
     * the rules missed.
     */
    fun fuse(ruleCues: Set<String>, scores: List<Float>, config: FusionConfig): FusedCues {
        val strong = LinkedHashSet<String>()
        val modelOnly = LinkedHashSet<String>()
        for ((label, rule) in config.labels) {
            val p = scores.getOrNull(label.ordinal) ?: continue
            if (rule.cue in ruleCues) {
                if (p >= rule.tauLow) strong += rule.cue
            } else if (rule.tauHigh != null && p >= rule.tauHigh) {
                modelOnly += rule.cue
            }
        }
        return FusedCues(ruleCues + modelOnly, strong, modelOnly)
    }
}
