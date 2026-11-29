package com.geoshua.childsafety.core.trust

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.detect.FlagRecord
import com.geoshua.childsafety.core.detect.ThreatType

/** What the child said about a contact. A contact without an entry has not been asked yet. */
enum class Familiarity {
    /** "I know them and the messages are okay." Can silence the contact for a quiet period. */
    KNOWN_OK,

    /** "I know them but the messages are not okay." Never silences anything. */
    KNOWN_NOT_OK,

    /** "I don't know them." Never silences anything. */
    UNKNOWN,
}

/** How long the app stays quiet about a contact the child knows and is fine with. */
enum class QuietPeriod(val days: Int) {
    DAY(1),
    WEEK(7),
    MONTH(30),
}

/**
 * What is kept per contact: the keyed hash, the answer, the end of the quiet period and the app.
 * No message text and no name, ever.
 */
data class TrustEntry(
    val app: AppId,
    val status: Familiarity,
    val quietUntilMillis: Long?,
)

interface TrustStore {
    fun get(contactKey: String): TrustEntry?
    fun put(contactKey: String, entry: TrustEntry)
    fun remove(contactKey: String)
    fun all(): Map<String, TrustEntry>
}

class InMemoryTrustStore : TrustStore {
    private val map = LinkedHashMap<String, TrustEntry>()
    @Synchronized override fun get(contactKey: String) = map[contactKey]
    @Synchronized override fun put(contactKey: String, entry: TrustEntry) { map[contactKey] = entry }
    @Synchronized override fun remove(contactKey: String) { map.remove(contactKey) }
    @Synchronized override fun all(): Map<String, TrustEntry> = LinkedHashMap(map)
}

/** What to do with a flag. */
enum class GateResult {
    /** Tell the child as before. */
    PASS,

    /** The child said they know this contact and are fine with it, and the quiet period runs. */
    SILENCE,

    /** No answer yet (or the quiet period is over): hold the flag and ask the child first. */
    ASK_FIRST,
}

/**
 * The familiarity layer. It sits between [com.geoshua.childsafety.core.detect.FlagEngine] and the
 * notification, and changes nothing in the engine: scoring and counting go on as before.
 *
 * Rules the child cannot change:
 * - Sextortion and blackmail flags always pass.
 * - A strong grooming pattern ([strongGroomingConfidence] and above, three or more different
 *   warning signs) ends a quiet period early, because a known person can be the one grooming.
 * - A quiet period always ends, after [QuietPeriod.MONTH] at most.
 */
class ContactGate(
    private val store: TrustStore,
    private val now: () -> Long = System::currentTimeMillis,
    private val strongGroomingConfidence: Double = 0.8,
    private val strongGroomingBreaksQuiet: Boolean = true,
) {

    fun filter(flag: FlagRecord): GateResult {
        if (flag.type == ThreatType.SEXTORTION || flag.type == ThreatType.BLACKMAIL) return GateResult.PASS
        val entry = store.get(flag.contactKey) ?: return GateResult.ASK_FIRST
        if (entry.status != Familiarity.KNOWN_OK) return GateResult.PASS
        val until = entry.quietUntilMillis ?: return GateResult.ASK_FIRST
        if (now() >= until) return GateResult.ASK_FIRST
        if (strongGroomingBreaksQuiet &&
            flag.type == ThreatType.GROOMING &&
            flag.confidence >= strongGroomingConfidence
        ) return GateResult.PASS
        return GateResult.SILENCE
    }

    /**
     * The same rules for the blob (SPEC-app.md 3.9): may a check-in about this contact be shown?
     *
     * - [hard]: an Urgent decision, or a sextortion or blackmail flag. Always shown.
     * - [strongGrooming]: a grooming flag at [strongGroomingConfidence] or above. Ends the quiet.
     * - Otherwise a contact in its quiet period is left alone. A contact that was never asked
     *   about is shown as before: the blob asks the question itself at the end of a check-in.
     */
    fun allowsCheckIn(contactKey: String, hard: Boolean, strongGrooming: Boolean): Boolean {
        if (hard || !isQuiet(contactKey)) return true
        return strongGroomingBreaksQuiet && strongGrooming
    }

    /** True for a grooming verdict strong enough to end a quiet period. */
    fun isStrongGrooming(type: ThreatType?, flagged: Boolean, confidence: Double): Boolean =
        flagged && type == ThreatType.GROOMING && confidence >= strongGroomingConfidence

    /** The child's answer. [period] counts only for [Familiarity.KNOWN_OK]; it defaults to one week. */
    fun answer(app: AppId, contactKey: String, status: Familiarity, period: QuietPeriod = QuietPeriod.WEEK) {
        val until = if (status == Familiarity.KNOWN_OK) now() + period.days * DAY_MILLIS else null
        store.put(contactKey, TrustEntry(app, status, until))
    }

    /** The child takes the answer back; flags from this contact count again at once. */
    fun undo(contactKey: String) = store.remove(contactKey)

    fun entries(): Map<String, TrustEntry> = store.all()

    fun isQuiet(contactKey: String): Boolean {
        val e = store.get(contactKey) ?: return false
        return e.status == Familiarity.KNOWN_OK && (e.quietUntilMillis ?: 0L) > now()
    }

    private companion object {
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
    }
}
