package com.geoshua.childsafety.core.intervene

import com.geoshua.childsafety.core.Box
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementTest {
    // A 1080 x 2400 phone at 2.625 px/dp, bars 80 and 130 px.
    private val frame = Frame(1080, 2400, topInset = 80, bottomInset = 130)
    private val size = 168 // 64 dp
    private val margin = 32 // 12 dp
    private val maxWidth = 945 // 360 dp
    private val minSide = 788 // 300 dp

    private fun blob(edge: Edge, y: Float, f: Frame = frame) = Placement.blob(BlobPos(edge, y), f, size, margin)
    private fun dialog(b: Box, edge: Edge, f: Frame = frame) = Placement.dialog(b, edge, f, margin, maxWidth, minSide)

    private fun box(d: DialogPlace, height: Int): Box =
        if (d.growsUp) Box(d.left, d.anchorY - height, d.left + d.width, d.anchorY)
        else Box(d.left, d.anchorY, d.left + d.width, d.anchorY + height)

    private fun overlaps(a: Box, b: Box) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    @Test
    fun blobSitsAtItsEdgeInsideTheBars() {
        val right = blob(Edge.RIGHT, 0f)
        assertEquals(1080 - margin, right.right)
        assertEquals(80 + margin, right.top)
        val left = blob(Edge.LEFT, 1f)
        assertEquals(margin, left.left)
        assertEquals(2400 - 130 - margin, left.bottom)
    }

    @Test
    fun tuckedBlobIsPartlyOffScreen() {
        val b = Placement.blob(BlobPos(Edge.RIGHT, 0.5f), frame, size, margin, tuck = 100)
        assertTrue(b.right > frame.width)
        val l = Placement.blob(BlobPos(Edge.LEFT, 0.5f), frame, size, margin, tuck = 100)
        assertTrue(l.left < 0)
    }

    @Test
    fun blobStaysAboveTheMessageFieldUnlessTheKeyboardIsOpen() {
        val clear = 315 // 120 dp
        val closed = Placement.blob(BlobPos(Edge.RIGHT, 1f), frame, size, margin, bottomClear = clear)
        assertEquals(2400 - 130 - clear - margin, closed.bottom)
        val open = Placement.blob(BlobPos(Edge.RIGHT, 1f), frame.copy(keyboardTop = 1500), size, margin, bottomClear = clear)
        assertEquals(1500 - margin, open.bottom)
    }

    @Test
    fun snapPicksTheNearerEdgeAndRoundTrips() {
        assertEquals(Edge.LEFT, Placement.snap(100, 900, frame, size, margin).edge)
        assertEquals(Edge.RIGHT, Placement.snap(700, 900, frame, size, margin).edge)
        for (y in listOf(0f, 0.25f, 0.7f, 1f)) {
            val b = blob(Edge.RIGHT, y)
            val back = Placement.snap(b.left, b.top, frame, size, margin)
            assertEquals(y, back.yFraction, 0.01f)
        }
        // Dropped outside the allowed range: clamped.
        assertEquals(0f, Placement.snap(700, -50, frame, size, margin).yFraction, 0f)
        assertEquals(1f, Placement.snap(700, 5000, frame, size, margin).yFraction, 0f)
    }

    @Test
    fun dialogOpensBesideTheBlobOnTheSideWithRoom() {
        val right = blob(Edge.RIGHT, 0.8f)
        val d = dialog(right, Edge.RIGHT)
        assertEquals(TailSide.RIGHT, d.tailSide)
        assertEquals(right.left, d.left + d.width) // touches the blob, never covers it
        assertTrue(d.left >= margin)

        val left = blob(Edge.LEFT, 0.8f)
        val e = dialog(left, Edge.LEFT)
        assertEquals(TailSide.LEFT, e.tailSide)
        assertEquals(left.right, e.left)
        assertTrue(e.left + e.width <= frame.width - margin)
    }

    @Test
    fun growsUpInTheLowerHalfAndDownInTheUpperHalf() {
        val low = blob(Edge.RIGHT, 0.9f)
        val up = dialog(low, Edge.RIGHT)
        assertTrue(up.growsUp)
        assertEquals(low.bottom, up.anchorY)
        assertEquals(size / 2, up.tailOffset) // tail points at the blob's centre

        val high = blob(Edge.RIGHT, 0.1f)
        val down = dialog(high, Edge.RIGHT)
        assertFalse(down.growsUp)
        assertEquals(high.top, down.anchorY)
    }

    @Test
    fun neverCoversTheBlobOrLeavesTheScreen() {
        for (edge in Edge.entries) for (y in listOf(0f, 0.2f, 0.5f, 0.8f, 1f)) {
            val b = blob(edge, y)
            val d = dialog(b, edge)
            val full = box(d, d.maxHeight)
            assertFalse("$edge $y", overlaps(full, b))
            assertTrue("$edge $y top", full.top >= frame.topInset)
            assertTrue("$edge $y bottom", full.bottom <= frame.height - frame.bottomInset)
            assertTrue("$edge $y left", full.left >= 0 && full.right <= frame.width)
            assertTrue("$edge $y height", d.maxHeight > 0)
        }
    }

    @Test
    fun heightIsCappedAtSeventyPercent() {
        val d = dialog(blob(Edge.RIGHT, 1f), Edge.RIGHT)
        assertTrue(d.maxHeight <= (2400 * 0.7).toInt())
    }

    @Test
    fun narrowScreenStacksTheDialogAboveOrBelow() {
        val narrow = Frame(720, 1600, topInset = 60, bottomInset = 100) // 274 dp at 2.625: no room beside
        val low = blob(Edge.RIGHT, 0.9f, narrow)
        val d = dialog(low, Edge.RIGHT, narrow)
        assertEquals(TailSide.BOTTOM, d.tailSide)
        assertTrue(d.growsUp)
        assertEquals(low.top, d.anchorY)
        assertEquals(720 - 2 * margin, d.width)
        assertEquals((low.left + low.right) / 2 - d.left, d.tailOffset)
        assertFalse(overlaps(box(d, d.maxHeight), low))

        val high = blob(Edge.LEFT, 0.05f, narrow)
        val e = dialog(high, Edge.LEFT, narrow)
        assertEquals(TailSide.TOP, e.tailSide)
        assertEquals(high.bottom, e.anchorY)
    }

    @Test
    fun keyboardPushesBlobAndDialogUp() {
        val typing = frame.copy(keyboardTop = 1500)
        val b = blob(Edge.RIGHT, 1f, typing)
        assertTrue(b.bottom <= 1500)
        val d = dialog(b, Edge.RIGHT, typing)
        assertTrue(box(d, d.maxHeight).bottom <= 1500)
    }
}
