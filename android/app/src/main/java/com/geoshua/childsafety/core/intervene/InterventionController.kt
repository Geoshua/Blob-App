package com.geoshua.childsafety.core.intervene

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.risk.Decision
import com.geoshua.childsafety.core.risk.Scenario

/** A check-in waiting to be shown or being shown. */
data class Offer(
    val contactKey: String,
    val app: AppId?,
    val scenario: Scenario,
    val urgent: Boolean,
    /** Peek only: the blob shows, but does not invite. */
    val quiet: Boolean,
)

enum class Phase { IDLE, WAITING, PEEKING, ASKING, OUTCOME }

/** What the device can tell the controller on each tick. */
data class Env(
    val keyboardOpen: Boolean,
    /** Lock screen, screen sharing or casting: never show then. */
    val blocked: Boolean,
)

/** What the overlay has to do. */
sealed interface Effect {
    data class ShowPeek(val offer: Offer) : Effect
    data class OpenCard(val offer: Offer) : Effect
    object Hide : Effect
}

data class Timings(
    val keyboardClosedMillis: Long = 3_000,
    val maxWaitMillis: Long = 20_000,
    val urgentMaxWaitMillis: Long = 3_000,
    val snoozeMillis: Long = 24 * 3_600_000L,
    val urgentReofferMillis: Long = 10 * 60_000L,
)

/**
 * The state machine of SPEC-app.md 3.4, one instance:
 *
 * ```
 * Idle ─► Waiting ─► Peeking ─► Asking ─► Outcome ─► Idle
 *           └───────────┴──────────┴─► Dismissed (snooze) ─► Idle
 * ```
 *
 * - Waiting: shows the blob once the keyboard has been closed for 3 s, or after 20 s at the
 *   latest (Urgent: 3 s at the latest). Never while [Env.blocked].
 * - Dismiss: snoozes the contact for 24 h. Urgent re-offers once after 10 minutes, then stops.
 * - A new offer while another check-in is open is dropped, except that Urgent replaces a
 *   check-in that is still waiting.
 *
 * Pure: time comes in as arguments; the caller applies the returned [Effect]s.
 */
class InterventionController(private val timings: Timings = Timings()) {

    var phase: Phase = Phase.IDLE
        private set
    var offer: Offer? = null
        private set

    private var waitingSince = 0L
    private var keyboardClosedSince: Long? = null
    private val snoozedUntil = HashMap<String, Long>()
    private val reoffered = HashSet<String>()
    private var pendingReoffer: Pair<Offer, Long>? = null

    /** Called with every risk decision. Returns true if the offer was taken. */
    fun onDecision(contactKey: String, app: AppId?, decision: Decision, now: Long): Boolean {
        val next = when (decision) {
            Decision.None -> return false
            is Decision.Peek -> Offer(contactKey, app, decision.scenario, urgent = false, quiet = true)
            is Decision.CheckIn -> Offer(contactKey, app, decision.scenario, urgent = false, quiet = false)
            is Decision.Urgent -> Offer(contactKey, app, decision.scenario, urgent = true, quiet = false)
        }
        if (!next.urgent && now < (snoozedUntil[contactKey] ?: 0)) return false
        if (next.urgent && contactKey in reoffered) return false // re-offered once already, then stopped
        val replaceWaiting = phase == Phase.WAITING && next.urgent && offer?.urgent != true
        if (phase != Phase.IDLE && !replaceWaiting) return false
        startWaiting(next, now)
        return true
    }

    fun tick(now: Long, env: Env): List<Effect> {
        if (phase == Phase.IDLE) {
            val (o, at) = pendingReoffer ?: return emptyList()
            if (now < at) return emptyList()
            pendingReoffer = null
            reoffered += o.contactKey
            startWaiting(o, now)
        }
        if (phase != Phase.WAITING) return emptyList()
        if (env.keyboardOpen) keyboardClosedSince = null
        else if (keyboardClosedSince == null) keyboardClosedSince = now
        if (env.blocked) return emptyList()
        val o = offer ?: return emptyList()
        val maxWait = if (o.urgent) timings.urgentMaxWaitMillis else timings.maxWaitMillis
        val closedLongEnough = keyboardClosedSince?.let { now - it >= timings.keyboardClosedMillis } == true
        if (closedLongEnough || now - waitingSince >= maxWait) {
            phase = Phase.PEEKING
            return listOf(Effect.ShowPeek(o))
        }
        return emptyList()
    }

    /** The child tapped the blob. */
    fun onOpen(): List<Effect> {
        if (phase != Phase.PEEKING) return emptyList()
        phase = Phase.ASKING
        return listOf(Effect.OpenCard(offer!!))
    }

    /** The questionnaire reached an outcome. */
    fun onOutcome() {
        if (phase == Phase.ASKING) phase = Phase.OUTCOME
    }

    /** The child closed the card after an outcome. The contact is not asked again for a day. */
    fun onClose(now: Long): List<Effect> {
        val o = offer ?: return emptyList()
        if (phase == Phase.IDLE || phase == Phase.WAITING) return emptyList()
        snoozedUntil[o.contactKey] = now + timings.snoozeMillis
        return reset()
    }

    /** "Not now", swipe away or "stop": always allowed, never has consequences. */
    fun onDismiss(now: Long): List<Effect> {
        val o = offer ?: return emptyList()
        if (phase == Phase.IDLE) return emptyList()
        snoozedUntil[o.contactKey] = now + timings.snoozeMillis
        if (o.urgent && o.contactKey !in reoffered) pendingReoffer = o to now + timings.urgentReofferMillis
        return reset()
    }

    /** True while the caller needs to keep ticking. */
    val needsTicks: Boolean get() = phase == Phase.WAITING || pendingReoffer != null

    private fun startWaiting(o: Offer, now: Long) {
        offer = o
        phase = Phase.WAITING
        waitingSince = now
        keyboardClosedSince = null
    }

    private fun reset(): List<Effect> {
        val wasShown = phase != Phase.WAITING
        phase = Phase.IDLE
        offer = null
        keyboardClosedSince = null
        return if (wasShown) listOf(Effect.Hide) else emptyList()
    }
}
