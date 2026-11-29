package com.geoshua.childsafety.core.design

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * How the blob moves when nothing is happening (SPEC-v2.1.md 8).
 *
 * The body is the one of the app's first edition: two slow waves travel around the edge in
 * opposite directions (three bumps one way, five the other), so the whole shape keeps flowing
 * like something soft and alive, and it breathes. How fast and how much depends on the mood.
 * The eyes (blink, lean, look) follow First10's v2 proposal.
 *
 * Pure functions, so the numbers can be tested. With system animations off the view draws the
 * frame of phase 0 and never asks again.
 */
object BlobMotion {
    /** How one mood moves. */
    data class Body(
        /** One breath takes this long. */
        val breathMs: Long,
        /** Height of the big wave on the edge, as a share of the radius; the small wave is 0.6 of it. */
        val wobble: Float,
    )

    /** The first edition's numbers. Curious is the liveliest, listening the steadiest. */
    fun body(mood: BlobMood): Body = when (mood) {
        BlobMood.CURIOUS -> Body(3_000, 0.06f)
        BlobMood.RESTING -> Body(4_000, 0.04f)
        BlobMood.LISTENING -> Body(5_000, 0.03f)
        BlobMood.CARING -> Body(4_500, 0.035f)
    }

    /** Breathing: the whole blob grows and shrinks by this share. */
    const val BREATH_AMOUNT = 0.04f

    /** The waves go once around the edge in this many breaths. */
    const val WAVE_BREATHS = 1.7f

    /** The small wave's height relative to the big one. */
    const val SMALL_WAVE = 0.6f

    const val BLINK_EVERY_MS = 5_000L
    const val BLINK_MS = 120L

    /** Eyes are this open at the middle of a blink. */
    const val BLINK_CLOSED = 0.1f

    /** The curious blob leans this many degrees towards what it looks at. */
    const val TILT_DEGREES = 6f

    /** The curious blob's eyes sit this far (in radii) towards what it looks at. */
    const val LOOK_SHIFT = 0.15f

    /** Colour, eyes and the amount of motion change over this long when the mood changes. */
    const val MOOD_MS = 600L

    /** The largest radius the edge can reach, as a share of the resting radius, for [wobble]. */
    fun reach(wobble: Float): Float = 1f + wobble * (1f + SMALL_WAVE)

    /**
     * Scale of the whole blob. [breaths] counts breaths since the start (2.25 = a quarter into
     * the third). 1 at 0, between 0.96 and 1.04.
     */
    fun breath(breaths: Float): Float = 1f + BREATH_AMOUNT * sin(2 * PI * breaths).toFloat()

    /**
     * Radius of the edge at [angle] (radians), as a share of the resting radius. [turns] counts
     * how often the waves have gone around (see [WAVE_BREATHS]). At 0 turns it is a still,
     * slightly uneven pebble.
     */
    fun edge(angle: Float, turns: Float, wobble: Float): Float {
        val phase = (2 * PI * turns).toFloat()
        return 1f + wobble * sin(3 * angle + phase) + wobble * SMALL_WAVE * sin(5 * angle - phase)
    }

    /**
     * How open the eyes are at [tMs]: 1 nearly always; a quick close and open at the end of every
     * five seconds. Time 0 is open, so the still frame has open eyes.
     */
    fun eyeOpen(tMs: Long): Float {
        val left = BLINK_EVERY_MS - (tMs % BLINK_EVERY_MS)
        if (left > BLINK_MS) return 1f
        val half = BLINK_MS / 2f
        return BLINK_CLOSED + (1f - BLINK_CLOSED) * abs(left - half) / half
    }
}
