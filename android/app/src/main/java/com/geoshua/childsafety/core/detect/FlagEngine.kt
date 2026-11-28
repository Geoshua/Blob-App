package com.geoshua.childsafety.core.detect

import com.geoshua.childsafety.core.Direction
import com.geoshua.childsafety.core.MessageEvent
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
 */
class FlagEngine(
    private val cueSet: CueSet,
    private val thresholds: Thresholds,
    private val maxChats: Int = 200,
) {
    private val windows = object : LinkedHashMap<String, ArrayDeque<Set<String>>>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, ArrayDeque<Set<String>>>?,
        ): Boolean = size > maxChats
    }

    @Synchronized
    fun assess(event: MessageEvent): Assessment {
        if (event.direction == Direction.OUTGOING) return Assessment.NOT_SCORED

        val cues = cueSet.match(event.text)
        val window = windows.getOrPut(event.contactKey) { ArrayDeque() }
        window.addLast(cues)
        while (window.size > thresholds.windowMessages) window.removeFirst()
        if (cues.isEmpty()) return Assessment.NO_CUE

        val scores = RuleScorer.score(window)
        val type = ThreatType.entries
            .filter { t -> cues.any { it in t.cues } }
            .maxByOrNull { scores[it] - thresholds.byType.getValue(it) }
            ?: return Assessment(true, 0.0, false, null, cues.toList(), scores.cues)
        val confidence = scores[type]
        return Assessment(
            scored = true,
            confidence = confidence,
            flagged = confidence >= thresholds.byType.getValue(type),
            type = type,
            cues = cues.toList(),
            windowCues = scores.cues,
        )
    }

    @Synchronized
    fun clear() = windows.clear()
}
