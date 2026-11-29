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
    /** Cue names (never text) seen in the chat's recent messages; the guide reads them. */
    val cues: Set<String> = emptySet(),
)

/**
 * - WAITING: decided, not shown yet (the child is typing).
 * - PEEKING: the blob is there, nothing opened.
 * - OPEN: blob and dialog.
 * - AWAY: the dialog is put away for now, the blob stays; tapping it continues.
 */
enum class Phase { IDLE, WAITING, PEEKING, OPEN, AWAY }

/** What the device can tell the controller on each tick. */
data class Env(
    val keyboardOpen: Boolean,
    /** Lock screen or screen off: never show then. */
    val blocked: Boolean,
    /** Top edge of the keyboard in screen pixels, if it is open and known. */
    val keyboardTop: Int? = null,
)

/** What the overlay has to do. */
sealed interface Effect {
    /** [first] false: the blob is already there and only gets louder (a stronger decision came in). */
    data class ShowPeek(val offer: Offer, val first: Boolean = true) : Effect
    data class OpenDialog(val offer: Offer) : Effect
    object PutAway : Effect
    object Hide : Effect
}

data class Timings(
    val keyboardClosedMillis: Long = 3_000,
    val maxWaitMillis: Long = 20_000,
    val urgentMaxWaitMillis: Long = 3_000,
    val snoozeMillis: Long = 24 * 3_600_000L,
    val urgentReofferMillis: Long = 10 * 60_000L,
) {
    companion object {
        /** Demo builds (caps off): a dismissed contact may bring the blob back almost at once. */
        val DEMO = Timings(snoozeMillis = 15_000, urgentReofferMillis = 60_000)
    }
}

/**
 * The state machine of SPEC-v2.md 4.1, one instance:
 *
 * ```
 * Idle ─► Waiting ─► Peeking ─► Open ◄─► Away
 *            └──────────┴─────────┴───────┴─► dismissed (snooze) ─► Idle
 * ```
 *
 * - Waiting: shows the blob once the keyboard has been closed for 3 s, or after 20 s at the
 *   latest (Urgent: 3 s at the latest). Never while [Env.blocked].
 * - Tapping or dragging the blob while the dialog is open puts the dialog away; there is no
 *   timeout. Tapping the blob again opens it where the child left off.
 * - "Not now" dismisses: the contact is snoozed for 24 h. Urgent re-offers once after 10 minutes.
 * - A stronger decision (Peek < CheckIn < Urgent) while the blob is still waiting or peeking
 *   replaces the offer; a peeking blob then starts to invite. Once the dialog has been opened,
 *   new offers are dropped: the child is already in a check-in.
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
    /** Contacts whose Urgent was re-offered and dismissed again: quiet until this time. */
    private val reofferedUntil = HashMap<String, Long>()
    private val reoffering = HashSet<String>()
    private var pendingReoffer: Pair<Offer, Long>? = null
    private var upgraded = false

    /** Called with every risk decision. Returns true if the offer was taken. */
    fun onDecision(contactKey: String, app: AppId?, decision: Decision, now: Long, cues: Set<String> = emptySet()): Boolean {
        val next = when (decision) {
            Decision.None -> return false
            is Decision.Peek -> Offer(contactKey, app, decision.scenario, urgent = false, quiet = true, cues = cues)
            is Decision.CheckIn -> Offer(contactKey, app, decision.scenario, urgent = false, quiet = false, cues = cues)
            is Decision.Urgent -> Offer(contactKey, app, decision.scenario, urgent = true, quiet = false, cues = cues)
        }
        if (!next.urgent && now < (snoozedUntil[contactKey] ?: 0)) return false
        // A dismissed Urgent comes back once by itself; until then, and for the snooze after the
        // second dismissal, new Urgent decisions for that contact stay quiet.
        if (next.urgent && pendingReoffer?.first?.contactKey == contactKey) return false
        if (next.urgent && now < (reofferedUntil[contactKey] ?: 0)) return false
        val current = offer
        when (phase) {
            Phase.IDLE -> startWaiting(next, now)
            Phase.WAITING -> {
                if (current != null && rank(next) <= rank(current)) return false
                // Keep the time already waited, except that Urgent gets its own short deadline.
                if (next.urgent) startWaiting(next, now) else offer = next
            }
            Phase.PEEKING -> {
                if (current != null && rank(next) <= rank(current)) return false
                offer = next
                upgraded = true // the next tick shows the peek again, now inviting
            }
            Phase.OPEN, Phase.AWAY -> return false
        }
        return true
    }

    private fun rank(o: Offer): Int = if (o.urgent) 2 else if (o.quiet) 0 else 1

    fun tick(now: Long, env: Env): List<Effect> {
        if (phase == Phase.IDLE) {
            val (o, at) = pendingReoffer ?: return emptyList()
            if (now < at) return emptyList()
            pendingReoffer = null
            reoffering += o.contactKey
            startWaiting(o, now)
        }
        if (phase == Phase.PEEKING && upgraded) {
            upgraded = false
            if (!env.blocked) return listOf(Effect.ShowPeek(offer!!, first = false))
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

    /**
     * The child asked for the buddy themself (the blob on the app's home screen): the dialog
     * opens at once. No waiting for the keyboard and no "Hey, got a second?": that line is for
     * when the buddy interrupts, not for when it was called. A check-in that is already waiting,
     * peeking or put away is the one that opens, so nothing the buddy noticed gets lost.
     */
    fun openNow(contactKey: String, scenario: Scenario): List<Effect> {
        if (phase == Phase.OPEN) return emptyList()
        val o = offer ?: Offer(contactKey, app = null, scenario = scenario, urgent = false, quiet = false)
        offer = o
        phase = Phase.OPEN
        upgraded = false
        return listOf(Effect.OpenDialog(o))
    }

    /** The child tapped the blob (or "Okay") while it was peeking or put away. */
    fun onOpen(): List<Effect> {
        if (phase != Phase.PEEKING && phase != Phase.AWAY) return emptyList()
        phase = Phase.OPEN
        return listOf(Effect.OpenDialog(offer!!))
    }

    /** The child tapped or dragged the blob while the dialog was open: close it for now. */
    fun onPutAway(): List<Effect> {
        if (phase != Phase.OPEN) return emptyList()
        phase = Phase.AWAY
        return listOf(Effect.PutAway)
    }

    /** The check-in ran to its end. The contact is not asked again for a day. */
    fun onClose(now: Long): List<Effect> {
        val o = offer ?: return emptyList()
        if (phase == Phase.IDLE || phase == Phase.WAITING) return emptyList()
        snoozedUntil[o.contactKey] = now + timings.snoozeMillis
        reoffering.remove(o.contactKey)
        return reset()
    }

    /** "Not now": always allowed, never has consequences. */
    fun onDismiss(now: Long): List<Effect> {
        val o = offer ?: return emptyList()
        if (phase == Phase.IDLE) return emptyList()
        snoozedUntil[o.contactKey] = now + timings.snoozeMillis
        if (o.urgent) {
            // The second "not now" on the same Urgent stops it for the snooze time.
            if (reoffering.remove(o.contactKey)) reofferedUntil[o.contactKey] = now + timings.snoozeMillis
            else pendingReoffer = o to now + timings.urgentReofferMillis
        }
        return reset()
    }

    /** True while something is on screen (so the caller can hide it on the lock screen). */
    val shown: Boolean get() = phase == Phase.PEEKING || phase == Phase.OPEN || phase == Phase.AWAY

    /** True while the caller needs to keep ticking. */
    val needsTicks: Boolean get() = phase != Phase.IDLE || pendingReoffer != null

    private fun startWaiting(o: Offer, now: Long) {
        offer = o
        phase = Phase.WAITING
        waitingSince = now
        keyboardClosedSince = null
    }

    private fun reset(): List<Effect> {
        val wasShown = shown
        phase = Phase.IDLE
        offer = null
        upgraded = false
        keyboardClosedSince = null
        return if (wasShown) listOf(Effect.Hide) else emptyList()
    }
}
