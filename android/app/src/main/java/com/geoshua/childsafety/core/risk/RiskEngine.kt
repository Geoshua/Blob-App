package com.geoshua.childsafety.core.risk

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.detect.Assessment
import com.geoshua.childsafety.core.detect.ThreatType
import kotlin.math.pow

/** Which questionnaire to open. Lower-case names are the `s` values of the hand-off payload. */
enum class Scenario {
    SEXTORTION, IMAGE_PRESSURE, UNWANTED_IMAGE, GROOMING_SIGNS, MEETING, SCAM, UNSURE;

    val key: String get() = name.lowercase()
}

/** What the risk engine wants the intervention controller to do (SPEC-app.md 3.3). */
sealed interface Decision {
    object None : Decision
    /** Blob appears small and waits. */
    data class Peek(val scenario: Scenario) : Decision
    /** Blob appears and invites. */
    data class CheckIn(val scenario: Scenario) : Decision
    /** Blob appears at once; caps and trust mark are ignored. */
    data class Urgent(val scenario: Scenario) : Decision
}

/**
 * Decides per received message whether to check in with the child.
 *
 * - Per-contact score: weighted sum of the message's cues, halved every [RiskConfig.halfLifeHours].
 *   Contacts first seen less than [RiskConfig.newContactDays] ago weigh more, group chats less.
 * - Hard combinations of cues skip the score: inside one burst they give `Urgent`; spread over the
 *   chat's window, or without the stage model's backing, a `CheckIn`.
 * - A message the flag engine flagged gives at least `Peek`; `CheckIn` needs the score.
 * - Caps: one check-in per contact per day, a few per week in total, none for a contact the
 *   child trusts. `Urgent` ignores all of them. Caps can be switched off (demo builds).
 *
 * Holds no text: only contact keys, numbers, cue names and times.
 */
class RiskEngine(
    private val config: RiskConfig,
    private val store: RiskStore = RiskStore.InMemory(),
) {
    private val state: RiskState = store.load()

    @Synchronized
    fun onAssessment(
        contactKey: String,
        app: AppId,
        isGroup: Boolean,
        assessment: Assessment,
        nowMillis: Long,
    ): Decision {
        if (!assessment.scored) return Decision.None
        val contact = state.contacts.getOrPut(contactKey) { ContactRisk(firstSeenMillis = nowMillis) }
        contact.app = app

        // Decay, then add this message's cues.
        contact.score = decayed(contact, nowMillis)
        contact.scoredAtMillis = nowMillis
        var factor = 1.0
        if (nowMillis - contact.firstSeenMillis < config.newContactDays * DAY) factor *= config.newContactFactor
        if (isGroup) factor *= config.groupFactor
        // A cue only the model found counts less than one a hand-written rule found.
        contact.score += assessment.cues.sumOf {
            (config.weights[it] ?: 0.0) * if (it in assessment.modelOnlyCues) config.modelOnlyFactor else 1.0
        } * factor
        if (assessment.cues.isNotEmpty()) contact.lastCues = assessment.cues.toSortedSet()

        val window = assessment.windowCues + assessment.cues
        val scenario = scenarioFor(window, assessment.type, assessment.category?.takeIf { assessment.flaggedByModel }?.category)

        // Urgent skips caps and the trust mark, so it has to be sure (SPEC-v2.1.md 1.5): the whole
        // combination in one burst and, where the stage model decides too, backed by it.
        val burst = assessment.burstCues + assessment.cues
        val strong = assessment.strongCues
        val urgent = config.hardCombinations.any { combo ->
            burst.containsAll(combo) && (strong == null || combo.any { it in strong })
        }
        val hardAnywhere = config.hardCombinations.any { combo -> window.containsAll(combo) }

        val byRules = when {
            urgent -> Decision.Urgent(Scenario.SEXTORTION)
            // The combination is there but spread out, or the model did not back it: ask, under the caps.
            hardAnywhere -> Decision.CheckIn(Scenario.SEXTORTION)
            contact.score >= config.checkInScore -> Decision.CheckIn(scenario)
            // A flag alone only peeks: most flags are false (D7), the child decides by tapping.
            assessment.flagged || contact.score >= config.peekScore -> Decision.Peek(scenario)
            else -> Decision.None
        }
        // A chat that only the stage model flagged (no rule cue at all, as in a language without
        // cue lists) gets a peek at most: the child decides by tapping (SPEC-v2.1.md 1.5).
        val decision = if (!assessment.ruleBacked && (byRules is Decision.CheckIn || byRules is Decision.Urgent)) {
            Decision.Peek(scenario)
        } else byRules
        val allowed = if (decision is Decision.Urgent || decision == Decision.None) decision
        else if (capped(contact, nowMillis)) Decision.None
        else decision
        store.save(state)
        return allowed
    }

    /** The blob was shown for this contact: counts against the caps. */
    @Synchronized
    fun onShown(contactKey: String, nowMillis: Long) {
        state.contacts.getOrPut(contactKey) { ContactRisk(firstSeenMillis = nowMillis) }.lastCheckInMillis = nowMillis
        state.checkIns.add(nowMillis)
        state.checkIns.removeAll { nowMillis - it > WEEK }
        store.save(state)
    }

    /** The child said "this is someone I trust": no check-ins for [RiskConfig.trustDays] (Urgent still fires). */
    @Synchronized
    fun markTrusted(contactKey: String, nowMillis: Long) {
        state.contacts.getOrPut(contactKey) { ContactRisk(firstSeenMillis = nowMillis) }.trustedUntilMillis =
            nowMillis + config.trustDays * DAY
        store.save(state)
    }

    @Synchronized
    fun scoreOf(contactKey: String, nowMillis: Long): Double =
        state.contacts[contactKey]?.let { decayed(it, nowMillis) } ?: 0.0

    private fun decayed(c: ContactRisk, now: Long): Double {
        if (c.score == 0.0) return 0.0
        val hours = (now - c.scoredAtMillis).coerceAtLeast(0) / HOUR.toDouble()
        return c.score * 0.5.pow(hours / config.halfLifeHours)
    }

    private fun capped(c: ContactRisk, now: Long): Boolean {
        if (!config.capsEnabled) return false
        if (now < c.trustedUntilMillis) return true
        val last = c.lastCheckInMillis
        if (last != null && now - last < config.perContactHours * HOUR) return true
        val thisWeek = state.checkIns.count { now - it < WEEK }
        return thisWeek >= config.perWeek
    }

    companion object {
        const val HOUR = 3_600_000L
        const val DAY = 24 * HOUR
        const val WEEK = 7 * DAY

        private val groomingCues = ThreatType.GROOMING.cues

        /** Picks the questionnaire from the chat's recent cues. */
        fun scenarioFor(window: Set<String>, type: ThreatType?, category: String? = null): Scenario = when {
            type == ThreatType.SEXTORTION ||
                ("image_ref" in window && ("share_threat" in window || "payment_demand" in window)) ->
                Scenario.SEXTORTION
            "meet_push" in window -> Scenario.MEETING
            "more_images_demand" in window || "photo_request" in window || category == "image_pressure" ->
                Scenario.IMAGE_PRESSURE
            type == ThreatType.GROOMING || groomingCues.count { it in window } >= 2 -> Scenario.GROOMING_SIGNS
            // Blackmail and scams without pictures: the general "is someone pressuring you" tree.
            else -> Scenario.UNSURE
        }
    }
}
