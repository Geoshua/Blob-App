package com.geoshua.childsafety.core.detect

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.MessageEvent

/** A captured message together with its verdict. */
data class AssessedEvent(val event: MessageEvent, val assessment: Assessment)

/** One flagged message, without its text. */
data class FlagRecord(
    val atMillis: Long,
    val app: AppId,
    val contactKey: String,
    /** Readable sender, demo builds only. */
    val senderLabel: String?,
    val type: ThreatType,
    val confidence: Double,
    val cues: List<String>,
    /** The category model's name for it, where that model flagged or agreed. */
    val category: String? = null,
)

/** Flags per sender. */
data class SenderTally(
    val app: AppId,
    val contactKey: String,
    val senderLabel: String?,
    val flagged: Int,
    val byType: Map<ThreatType, Int>,
    val lastFlagAtMillis: Long,
)

/**
 * Counters and the list of flags, in memory only: how many messages were scored, how many
 * were flagged, as what, and by whom.
 */
class FlagLog(private val capacity: Int = 500) {
    private val records = ArrayDeque<FlagRecord>()
    private val senders = LinkedHashMap<String, SenderTally>()
    private val typeCounts = HashMap<ThreatType, Int>()

    var scoredCount: Int = 0
        @Synchronized get
        private set
    var flaggedCount: Int = 0
        @Synchronized get
        private set

    /** Returns the record if the message was flagged. */
    @Synchronized
    fun record(item: AssessedEvent): FlagRecord? {
        val a = item.assessment
        if (!a.scored) return null
        scoredCount++
        val type = a.type
        if (!a.flagged || type == null) return null

        val e = item.event
        val label = when {
            e.debugSender != null && e.isGroup && e.debugTitle != null -> "${e.debugSender} in ${e.debugTitle}"
            else -> e.debugSender ?: e.debugTitle
        }
        val record = FlagRecord(e.observedAtMillis, e.app, e.contactKey, label, type, a.confidence, a.cues, a.category?.category)
        records.addLast(record)
        while (records.size > capacity) records.removeFirst()
        flaggedCount++
        typeCounts.merge(type, 1, Int::plus)

        val old = senders[e.contactKey]
        senders[e.contactKey] = SenderTally(
            app = e.app,
            contactKey = e.contactKey,
            senderLabel = e.debugTitle ?: old?.senderLabel,
            flagged = (old?.flagged ?: 0) + 1,
            byType = (old?.byType ?: emptyMap()) + (type to ((old?.byType?.get(type) ?: 0) + 1)),
            lastFlagAtMillis = e.observedAtMillis,
        )
        return record
    }

    @Synchronized
    fun flags(): List<FlagRecord> = records.toList()

    @Synchronized
    fun byType(): Map<ThreatType, Int> = ThreatType.entries.associateWith { typeCounts[it] ?: 0 }

    /** Senders with at least one flag, most flags first. */
    @Synchronized
    fun bySender(): List<SenderTally> = senders.values.sortedByDescending { it.flagged }

    @Synchronized
    fun clear() {
        records.clear()
        senders.clear()
        typeCounts.clear()
        scoredCount = 0
        flaggedCount = 0
    }
}
