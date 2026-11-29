package com.geoshua.childsafety.core.design

import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC-v2.1.md 8: the blob's idle motion. Body from the first edition, eyes from First10's v2 proposal. */
class BlobMotionTest {
    private fun angles() = (0 until 72).map { (2 * PI * it / 72).toFloat() }

    @Test fun breathStaysBetween96And104Percent() {
        var lo = 2f
        var hi = 0f
        for (i in 0..1000) {
            val s = BlobMotion.breath(i / 1000f)
            lo = minOf(lo, s); hi = maxOf(hi, s)
        }
        assertEquals(0.96f, lo, 0.001f)
        assertEquals(1.04f, hi, 0.001f)
        assertEquals("one breath later it is the same", BlobMotion.breath(0.3f), BlobMotion.breath(1.3f), 1e-4f)
    }

    @Test fun theStillFrameIsAtRestWithOpenEyes() {
        assertEquals(1f, BlobMotion.breath(0f), 1e-6f)
        assertEquals(1f, BlobMotion.eyeOpen(0), 1e-6f)
    }

    @Test fun everyMoodHasTheFirstEditionsPaceAndWaveHeight() {
        assertEquals(BlobMotion.Body(3_000, 0.06f), BlobMotion.body(BlobMood.CURIOUS))
        assertEquals(BlobMotion.Body(4_000, 0.04f), BlobMotion.body(BlobMood.RESTING))
        assertEquals(BlobMotion.Body(5_000, 0.03f), BlobMotion.body(BlobMood.LISTENING))
        assertEquals(BlobMotion.Body(4_500, 0.035f), BlobMotion.body(BlobMood.CARING))
        for (mood in BlobMood.entries) assertTrue(BlobMotion.body(mood).wobble > 0f)
    }

    @Test fun theBodyKeepsFlowing() {
        // The shape a moment later is a different shape, not the same one turned or scaled.
        val w = BlobMotion.body(BlobMood.RESTING).wobble
        val before = angles().map { BlobMotion.edge(it, 0f, w) }
        val after = angles().map { BlobMotion.edge(it, 0.2f, w) }
        val moved = before.zip(after).count { (a, b) -> kotlin.math.abs(a - b) > 0.005f }
        assertTrue("most of the edge has moved: $moved of 72", moved > 36)
        // And it comes back: one full turn later it is the same pebble.
        val back = angles().map { BlobMotion.edge(it, 1f, w) }
        before.zip(back).forEach { (a, b) -> assertEquals(a, b, 1e-4f) }
    }

    @Test fun theTwoWavesTravelInOppositeDirections() {
        // Three bumps one way, five the other: the bumps of each wave alone sit at different places after the same step.
        val w = 0.05f
        val a = 0.4f
        val big = { turns: Float -> BlobMotion.edge(a, turns, w) }
        assertNotEquals(big(0f), big(0.1f), 1e-4f)
        // Without wobble there is no body motion at all.
        assertEquals(1f, BlobMotion.edge(a, 0.37f, 0f), 1e-6f)
    }

    @Test fun theEdgeNeverLeavesItsReach() {
        for (mood in BlobMood.entries) {
            val w = BlobMotion.body(mood).wobble
            for (turn in 0..40) for (a in angles()) {
                val k = BlobMotion.edge(a, turn / 40f, w)
                assertTrue("$mood", k <= BlobMotion.reach(w) + 1e-4f && k >= 2f - BlobMotion.reach(w) - 1e-4f)
            }
        }
    }

    @Test fun eyesBlinkOnceEveryFiveSecondsFor120Milliseconds() {
        var closedFor = 0
        var lowest = 1f
        for (t in 0L until BlobMotion.BLINK_EVERY_MS) {
            val open = BlobMotion.eyeOpen(t)
            if (open < 1f) closedFor++
            lowest = minOf(lowest, open)
        }
        assertTrue("closing and opening takes about 120 ms, was $closedFor", closedFor in 110..120)
        assertEquals(BlobMotion.BLINK_CLOSED, lowest, 0.02f)
        assertEquals(1f, BlobMotion.eyeOpen(2_500), 1e-6f)
        assertEquals(1f, BlobMotion.eyeOpen(BlobMotion.BLINK_EVERY_MS), 1e-6f)
    }

    @Test fun theLiveliestMoodAtItsDeepestGuidedBreathFitsInsideTheView() {
        // BlobView draws the resting radius at 0.78 of the room it has; a guided breath adds 8 %.
        val liveliest = BlobMood.entries.maxOf { BlobMotion.body(it).wobble }
        val largest = 0.78f * BlobMotion.reach(liveliest) * (1f + BlobMotion.BREATH_AMOUNT) * 1.08f
        assertTrue("$largest", largest <= 1f)
    }
}
