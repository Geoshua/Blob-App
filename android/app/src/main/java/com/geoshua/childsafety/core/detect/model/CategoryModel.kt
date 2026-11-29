package com.geoshua.childsafety.core.detect.model

import com.geoshua.childsafety.core.detect.ThreatType
import org.json.JSONObject

/**
 * The category model (text-model/dataset): reads the last messages of one chat, both sides, and
 * says what is going on. Unlike the cue rules it has a category for threats that are not about
 * pictures, and it does not need a hand-written cue list for the language.
 */
fun interface CategoryModel {
    /** One probability per entry of [CategoryConfig.categories], or null if the model cannot answer. */
    fun probabilities(windowText: String): FloatArray?
}

/** What the category model thinks of a chat after one received message. */
data class CategoryVerdict(
    /** The most likely category other than harmless. */
    val category: String,
    /** 1 minus the probability of harmless, 0..1. */
    val threatShare: Float,
    /**
     * The alert rule of [CategoryConfig] was met by this message and not by the one before: a chat
     * alerts once, and again only after its threat share has dropped below the lower threshold.
     */
    val alert: Boolean,
)

/** `detector/category.json`, copied from text-model/ at build time. */
data class CategoryConfig(
    val mode: FusionMode,
    val windowMessages: Int,
    val maxTokens: Int,
    /** Alert when the threat share reaches this on one received message ... */
    val tauOnce: Float,
    /** ... or this on two received messages in a row. */
    val tauTwice: Float,
    /** Output order of the model; the last use of "benign" marks the harmless class. */
    val categories: List<String>,
    val types: Map<String, ThreatType>,
) {
    val benignIndex: Int = categories.indexOf(BENIGN)

    companion object {
        const val BENIGN = "benign"
        val OFF = CategoryConfig(FusionMode.OFF, 10, 256, 1f, 1f, listOf(BENIGN), emptyMap())

        /** [demo]: the demo flavour may run a mode of its own (`demo_mode`). */
        fun fromJson(json: String, demo: Boolean): CategoryConfig {
            val root = JSONObject(json)
            val mode = if (demo && root.has("demo_mode")) root.getString("demo_mode") else root.getString("mode")
            val names = root.getJSONArray("categories").let { a -> List(a.length()) { a.getString(it) } }
            require(BENIGN in names) { "category.json: no '$BENIGN' category" }
            val type = root.getJSONObject("type")
            return CategoryConfig(
                mode = FusionMode.valueOf(mode.uppercase()),
                windowMessages = root.getInt("window_messages"),
                maxTokens = root.getInt("max_tokens"),
                tauOnce = root.getDouble("tau_once").toFloat(),
                tauTwice = root.getDouble("tau_twice").toFloat(),
                categories = names,
                types = type.keys().asSequence().associateWith { name ->
                    ThreatType.entries.first { it.key == type.getString(name) }
                },
            )
        }
    }
}

/**
 * One chat as the category model sees it: the text of its last messages, in memory only, and
 * whether the previous received message was already suspicious.
 */
class CategoryWindow(private val config: CategoryConfig) {
    private val lines = ArrayDeque<String>()
    private var previousHigh = false
    private var alerting = false

    /** The model was trained on exactly this layout: "A: " the other party, "B: " the phone's owner. */
    fun add(text: String, outgoing: Boolean) {
        lines.addLast((if (outgoing) "B: " else "A: ") + text)
        while (lines.size > config.windowMessages) lines.removeFirst()
    }

    fun text(): String = lines.joinToString("\n")

    /** Call once per received message, with the model's answer for [text]. */
    fun judge(probabilities: FloatArray): CategoryVerdict {
        val benign = config.benignIndex
        val share = 1f - probabilities[benign]
        var top = -1
        for (i in probabilities.indices) {
            if (i != benign && (top < 0 || probabilities[i] > probabilities[top])) top = i
        }
        val met = share >= config.tauOnce || (previousHigh && share >= config.tauTwice)
        val alert = met && !alerting
        if (met) alerting = true else if (share < config.tauTwice) alerting = false
        previousHigh = share >= config.tauTwice
        return CategoryVerdict(config.categories[top], share, alert)
    }
}
