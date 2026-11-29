package com.geoshua.childsafety.core.detect

import com.geoshua.childsafety.core.Direction
import com.geoshua.childsafety.core.MessageEvent
import com.geoshua.childsafety.core.detect.model.CategoryConfig
import com.geoshua.childsafety.core.detect.model.CategoryModel
import com.geoshua.childsafety.core.detect.model.CategoryVerdict
import com.geoshua.childsafety.core.detect.model.CategoryWindow
import com.geoshua.childsafety.core.detect.model.CueFusion
import com.geoshua.childsafety.core.detect.model.FusionConfig
import com.geoshua.childsafety.core.detect.model.FusionMode
import com.geoshua.childsafety.core.detect.model.StageLabel
import com.geoshua.childsafety.core.detect.model.StageModel
import org.json.JSONObject

/** The verdict on one message. */
data class Assessment(
    /** False for messages the device owner sent: only the other party is scored. */
    val scored: Boolean,
    /** 0..1. Rule score of this chat's recent messages, for the type this message points to. */
    val confidence: Double,
    val flagged: Boolean,
    /** What the message was flagged as; for unflagged messages with a cue, the closest type. */
    val type: ThreatType?,
    /** Cues found in this message itself. */
    val cues: List<String>,
    /** Cues of this chat's recent received messages, this one included. The risk engine reads them. */
    val windowCues: Set<String> = emptySet(),
    /**
     * Cues of the current burst (SPEC-v2.1.md 1.5): the latest run of received messages with at
     * most [FlagEngine.burstGapMillis] between neighbours, [FlagEngine.burstMaxMessages] at most.
     * In a group chat only this message, because the senders of the others are not known.
     */
    val burstCues: Set<String> = windowCues,
    /**
     * Burst cues that the rule and the stage model agree on. Null when the model takes no part in
     * decisions (not bundled, failed, or shadow mode): the decision is then made by rules alone.
     */
    val strongCues: Set<String>? = null,
    /** Cues of this message that only the stage model found. They weigh less in the contact score. */
    val modelOnlyCues: Set<String> = emptySet(),
    /** Stage model probabilities for this message, in StageLabel order; for the debug screen. */
    val modelScores: List<Float>? = null,
    /**
     * False when no hand-written rule found any cue in this chat's window: everything known
     * about it comes from the stage model. That is what a chat in a language without cue lists
     * looks like, and there the model may raise at most a peek (SPEC-v2.1.md 1.5).
     */
    val ruleBacked: Boolean = true,
    /** The category model's reading of the chat after this message; null when it did not run. */
    val category: CategoryVerdict? = null,
    /**
     * True when only the category model flagged this message: the rules did not. Such a flag
     * raises a peek at most and does not override a contact the child asked for quiet about.
     */
    val flaggedByModel: Boolean = false,
) {
    companion object {
        val NOT_SCORED = Assessment(false, 0.0, false, null, emptyList())
        val NO_CUE = Assessment(true, 0.0, false, null, emptyList())
    }
}

data class Thresholds(val byType: Map<ThreatType, Double>, val windowMessages: Int) {
    companion object {
        /** Reads the rules-only thresholds of text-model/thresholds.json. */
        fun fromJson(json: String): Thresholds {
            val root = JSONObject(json)
            val rules = root.getJSONObject("threshold").getJSONObject("rules")
            return Thresholds(
                ThreatType.entries.associateWith { rules.getDouble(it.key) },
                root.getInt("window_messages"),
            )
        }
    }
}

/**
 * Scores every received message.
 *
 * Per chat it keeps the cue sets (never the text) of the other party's last
 * [Thresholds.windowMessages] messages. A new message is matched against the cue lists, added
 * to its chat's window, and the window is scored by [RuleScorer].
 *
 * - No cue in the message: confidence 0, not flagged.
 * - Otherwise the message is judged for the threat types its own cues count towards. Among
 *   those, the type whose window score is furthest above its threshold is reported; the
 *   confidence is that window score; the message is flagged if it reaches the threshold.
 *
 * So one cue alone rarely flags, and the message that completes a pattern is the one flagged.
 *
 * With a [stageModel] and a [fusion] config the cues of a message are the fused ones
 * (SPEC-v2.1.md 1.4). In shadow mode the model only reports its scores; cues stay rule cues.
 *
 * With a [categoryModel] the engine also keeps the text of each chat's last messages, both
 * sides, in memory, and asks the model what is going on after every received message
 * (text-model/category.json). In shadow mode the answer is only reported. Switched on, it can
 * flag a message the rules did not flag, in one-to-one chats only.
 */
class FlagEngine(
    private val cueSet: CueSet,
    private val thresholds: Thresholds,
    private val maxChats: Int = 200,
    private val stageModel: StageModel? = null,
    private val fusion: FusionConfig = FusionConfig.OFF,
    private val categoryModel: CategoryModel? = null,
    private val category: CategoryConfig = CategoryConfig.OFF,
    val burstGapMillis: Long = 10 * 60_000L,
    val burstMaxMessages: Int = 6,
) {
    /** One received message in a chat's window: its cues, the cues the model confirmed, and its time. */
    private class Entry(val cues: Set<String>, val strong: Set<String>, val atMillis: Long, val byRule: Boolean)

    private val windows = object : LinkedHashMap<String, ArrayDeque<Entry>>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, ArrayDeque<Entry>>?,
        ): Boolean = size > maxChats
    }

    /** Set once the model failed; from then on rules alone decide ("Basic protection"). */
    @Volatile
    var modelFailed: Boolean = false
        private set

    /** What the stage model does right now: OFF without a model or after a failure. */
    val modelMode: FusionMode get() = if (stageModel == null || modelFailed) FusionMode.OFF else fusion.mode

    private val chats = object : LinkedHashMap<String, CategoryWindow>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CategoryWindow>?): Boolean = size > maxChats
    }

    /** Set once the category model failed; from then on it is not asked again. */
    @Volatile
    var categoryFailed: Boolean = false
        private set

    /** What the category model does right now: OFF without a model or after a failure. */
    val categoryMode: FusionMode get() = if (categoryModel == null || categoryFailed) FusionMode.OFF else category.mode

    @Synchronized
    fun assess(event: MessageEvent): Assessment {
        val outgoing = event.direction == Direction.OUTGOING
        val chat = if (categoryMode == FusionMode.OFF) null
        else chats.getOrPut(event.contactKey) { CategoryWindow(category) }.also { it.add(event.text, outgoing) }
        if (outgoing) return Assessment.NOT_SCORED

        val byRules = assessByRules(event)
        val verdict = chat?.let(::categoryVerdict) ?: return byRules
        val seen = byRules.copy(category = verdict)
        // Group chats: the senders are not told apart and the model was trained on one-to-one chats.
        if (category.mode != FusionMode.ON || !verdict.alert || byRules.flagged || event.isGroup) return seen
        val type = category.types[verdict.category] ?: return seen
        return seen.copy(flagged = true, type = type, confidence = verdict.threatShare.toDouble(), flaggedByModel = true)
    }

    /** The model must never take the detector down: any failure switches it off. */
    private fun categoryVerdict(chat: CategoryWindow): CategoryVerdict? {
        val model = categoryModel ?: return null
        return try {
            val p = model.probabilities(chat.text())
            if (p == null || p.size != category.categories.size) {
                categoryFailed = true
                null
            } else {
                chat.judge(p)
            }
        } catch (e: Exception) {
            categoryFailed = true
            null
        }
    }

    private fun assessByRules(event: MessageEvent): Assessment {
        val ruleCues = cueSet.match(event.text)
        val scores = modelScores(event.text)
        val fused = if (scores != null && fusion.mode == FusionMode.ON) CueFusion.fuse(ruleCues, scores, fusion) else null
        val cues = fused?.cues ?: ruleCues
        val window = windows.getOrPut(event.contactKey) { ArrayDeque() }
        window.addLast(Entry(cues, fused?.strong ?: emptySet(), event.sentAtMillis ?: event.observedAtMillis, ruleCues.isNotEmpty()))
        while (window.size > thresholds.windowMessages) window.removeFirst()
        if (cues.isEmpty()) return if (scores == null) Assessment.NO_CUE else Assessment.NO_CUE.copy(modelScores = scores)

        val burst = burst(window, event.isGroup)
        val burstCues = burst.flatMapTo(LinkedHashSet()) { it.cues }
        val strong = if (fused != null) burst.flatMapTo(LinkedHashSet()) { it.strong } else null
        val modelOnly = fused?.modelOnly ?: emptySet()
        val ruleBacked = window.any { it.byRule }

        val windowScores = RuleScorer.score(window.map { it.cues })
        val type = ThreatType.entries
            .filter { t -> cues.any { it in t.cues } }
            .maxByOrNull { windowScores[it] - thresholds.byType.getValue(it) }
            ?: return Assessment(true, 0.0, false, null, cues.toList(), windowScores.cues, burstCues, strong, modelOnly, scores, ruleBacked)
        val confidence = windowScores[type]
        return Assessment(
            scored = true,
            confidence = confidence,
            flagged = confidence >= thresholds.byType.getValue(type),
            type = type,
            cues = cues.toList(),
            windowCues = windowScores.cues,
            burstCues = burstCues,
            strongCues = strong,
            modelOnlyCues = modelOnly,
            modelScores = scores,
            ruleBacked = ruleBacked,
        )
    }

    /** The model must never take the detector down: any failure switches to rules alone. */
    private fun modelScores(text: String): List<Float>? {
        val model = stageModel ?: return null
        if (fusion.mode == FusionMode.OFF || modelFailed) return null
        return try {
            val p = model.scores(text)
            if (p == null || p.size != StageLabel.entries.size) {
                modelFailed = true
                null
            } else {
                p.toList()
            }
        } catch (e: Exception) {
            modelFailed = true
            null
        }
    }

    /**
     * The newest messages that belong together in time. A reply of the child does not end a
     * burst: a frightened "please don't" in the middle of the script must not hide it.
     */
    private fun burst(window: ArrayDeque<Entry>, isGroup: Boolean): List<Entry> {
        val newest = window.last()
        if (isGroup) return listOf(newest)
        val out = ArrayList<Entry>()
        var next = newest
        for (i in window.indices.reversed()) {
            val entry = window[i]
            if (out.size >= burstMaxMessages) break
            // Old messages seen late (scrolling up) carry old times; a jump either way ends the burst.
            if (kotlin.math.abs(next.atMillis - entry.atMillis) > burstGapMillis) break
            out.add(entry)
            next = entry
        }
        return out
    }

    @Synchronized
    fun clear() {
        windows.clear()
        chats.clear()
    }
}
