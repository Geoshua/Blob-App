package com.geoshua.childsafety.core.design

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC-v2.1.md 9.3: the blob's goodbye, a small pop with sparks. */
class PoofTest {
    private fun steps() = (0..100).map { it / 100f }

    @Test fun itIsShort() {
        assertTrue(Poof.DURATION_MS in 300..700)
    }

    @Test fun theBodySwellsALittleThenIsGoneEarly() {
        assertEquals(1f, Poof.bodyScale(0f), 1e-6f)
        assertTrue("it swells first", steps().maxOf { Poof.bodyScale(it) } in 1.05f..1.2f)
        assertEquals("gone well before the end", 0f, Poof.bodyScale(0.5f), 1e-6f)
        assertEquals(0f, Poof.bodyAlpha(0.5f), 1e-6f)
    }

    @Test fun noSparkBeforeThePop() {
        for (i in 0 until Poof.SPARKS) {
            assertEquals(0f, Poof.spark(i, 0f).alpha, 1e-6f)
            assertEquals(0f, Poof.spark(i, 0.1f).radius, 1e-6f)
        }
    }

    @Test fun sparksFlyOutwardAndNeverComeBack() {
        for (i in 0 until Poof.SPARKS) {
            var last = 0f
            for (p in steps().filter { it >= 0.15f }) {
                val s = Poof.spark(i, p)
                val d = hypot(s.dx, s.dy)
                assertTrue("spark $i at $p", d >= last - 1e-4f)
                last = d
            }
            assertTrue("spark $i leaves the blob", last > 1.5f)
        }
    }

    @Test fun sparksStayInsideTheirWindow() {
        // The window is ROOM blob sizes wide: its half-width is ROOM blob radii (the blob draws a little inside its own).
        for (i in 0 until Poof.SPARKS) for (p in steps()) {
            val s = Poof.spark(i, p)
            assertTrue(hypot(s.dx, s.dy) + s.radius <= Poof.ROOM.toFloat())
        }
    }

    @Test fun everythingHasFadedAtTheEnd() {
        for (i in 0 until Poof.SPARKS) {
            val s = Poof.spark(i, 1f)
            assertEquals(0f, s.alpha, 1e-4f)
            assertEquals(0f, s.radius, 1e-4f)
        }
        assertEquals(0f, Poof.ringAlpha(1f), 1e-4f)
    }

    @Test fun sparksGoInAllDirections() {
        val right = (0 until Poof.SPARKS).count { Poof.spark(it, 0.8f).dx > 0 }
        val down = (0 until Poof.SPARKS).count { Poof.spark(it, 0.8f).dy > 0 }
        assertEquals(Poof.SPARKS / 2, right)
        assertEquals(Poof.SPARKS / 2, down)
    }
}
