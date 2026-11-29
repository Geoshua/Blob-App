package com.geoshua.childsafety.core.design

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The blob leaving (SPEC-v2.1.md 9.3): it swells a little, pops, and a ring of small soft
 * sparks flies outward and fades, like a tiny firework. Short and gentle: a goodbye, not an
 * alarm. Pure functions of the progress 0..1, so every run looks the same and can be tested.
 */
object Poof {
    const val DURATION_MS = 520L
    const val SPARKS = 12

    /** The window the poof is drawn in is this many blob sizes wide, so the sparks have room. */
    const val ROOM = 3

    /** One spark at one moment: offset from the blob's centre in blob radii, size in blob radii, opacity 0..1. */
    data class Spark(val dx: Float, val dy: Float, val radius: Float, val alpha: Float)

    /** Scale of the blob's body: a small swell, then it is gone by a third of the way. */
    fun bodyScale(p: Float): Float = when {
        p <= 0f -> 1f
        p < SWELL -> 1f + 0.12f * (p / SWELL)
        p < POP -> 1.12f * (1f - (p - SWELL) / (POP - SWELL))
        else -> 0f
    }

    /** Opacity of the blob's body. */
    fun bodyAlpha(p: Float): Float = if (p < SWELL) 1f else (1f - (p - SWELL) / (POP - SWELL)).coerceIn(0f, 1f)

    /** The soft ring that spreads from the pop: radius in blob radii, and its opacity. */
    fun ringRadius(p: Float): Float = 0.9f + 1.4f * easeOut(after(p))
    fun ringAlpha(p: Float): Float = if (p < SWELL) 0f else 0.5f * (1f - after(p))

    /**
     * Spark [i] of [SPARKS] at progress [p]. Sparks start at the blob's edge once it pops, fly
     * straight out, slow down, shrink and fade. Every other spark flies a little less far, so
     * the ring is not a perfect circle.
     */
    fun spark(i: Int, p: Float): Spark {
        val q = after(p)
        val angle = 2 * PI * i / SPARKS + PI / SPARKS
        val far = if (i % 2 == 0) 1f else 0.72f
        val distance = 0.9f + (ROOM - 1.25f) * far * easeOut(q)
        val visible = if (p < SWELL) 0f else 1f
        return Spark(
            dx = distance * cos(angle).toFloat(),
            dy = distance * sin(angle).toFloat(),
            radius = (if (i % 2 == 0) 0.16f else 0.11f) * (1f - q) * visible,
            alpha = (1f - q * q) * visible,
        )
    }

    private const val SWELL = 0.14f
    private const val POP = 0.34f

    /** Progress counted from the pop. */
    private fun after(p: Float): Float = ((p - SWELL) / (1f - SWELL)).coerceIn(0f, 1f)

    private fun easeOut(x: Float): Float = 1f - (1f - x) * (1f - x) * (1f - x)
}
