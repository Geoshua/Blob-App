package com.geoshua.childsafety.core.evidence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC-v2.md 7 "Masking": a known image region must come out black, and the plan fails closed. */
class MaskingTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val w = 1080
    private val h = 2000

    private fun text(l: Int, t: Int, r: Int, b: Int, s: String) = MaskNode(Region(l, t, r, b), "android.widget.TextView", s, null, 0)
    private fun image(l: Int, t: Int, r: Int, b: Int, desc: String? = null) = MaskNode(Region(l, t, r, b), "android.widget.ImageView", null, desc, 0)

    @Test fun imageBubbleIsBlackedOutAndTextSurvives() {
        val pixels = IntArray(w * h) { white }
        val picture = Region(64, 880, 1016, 1620)
        val nodes = listOf(
            MaskNode(Region(0, 0, w, h), "android.widget.FrameLayout", null, null, 3),
            text(140, 80, 600, 150, "lena.x_22"),
            image(40, 70, 120, 150, "Profile picture"), // avatar, smaller than 64 dp
            text(64, 400, 800, 480, "send 200€ in 1 hour"),
            image(picture.l, picture.t, picture.r, picture.b, "Photo"),
        )
        val plan = Masking.plan(nodes, w, h, density = 2.75f)!!
        assertEquals(Masking.POLICY_MEDIA, plan.policy)
        Masking.apply(pixels, w, h, plan)

        for (y in picture.t until picture.b step 37) for (x in picture.l until picture.r step 41) {
            assertEquals("pixel $x,$y", black, pixels[y * w + x])
        }
        // The edges count too: one unmasked row of a picture is still a picture.
        assertEquals(black, pixels[picture.t * w + picture.l])
        assertEquals(black, pixels[(picture.b - 1) * w + (picture.r - 1)])
        assertEquals("text stays readable", white, pixels[440 * w + 400])
        assertEquals("small avatar stays visible", white, pixels[110 * w + 80])
    }

    @Test fun unknownLeafViewIsMasked() {
        // A custom view that says nothing about itself may be a picture.
        val unknown = MaskNode(Region(64, 900, 700, 1500), "com.example.chat.BubbleView", null, null, 0)
        val plan = Masking.plan(listOf(text(64, 400, 800, 480, "hi"), unknown), w, h, 2.75f)!!
        assertEquals(listOf(unknown.bounds), plan.masked)
    }

    @Test fun unknownMediaNodeFallsBackToTextOnly() {
        val pixels = IntArray(w * h) { white }
        // A custom-drawn chat: the tree exposes no media node at all, only a container with children.
        val nodes = listOf(
            MaskNode(Region(0, 0, w, h), "com.instagram.ui.CustomChatView", null, null, 2),
            text(64, 400, 800, 480, "pay now"),
        )
        val plan = Masking.plan(nodes, w, h, density = 2.75f)!!
        assertEquals(Masking.POLICY_FALLBACK, plan.policy)
        Masking.apply(pixels, w, h, plan)
        assertEquals(white, pixels[440 * w + 400])   // inside the text node
        assertEquals(black, pixels[1200 * w + 500])  // everything else, including the unseen picture
        assertEquals(black, pixels[0])
        assertEquals(black, pixels[w * h - 1])
    }

    @Test fun incompleteTreeNeverUsesTheMediaPlan() {
        // The walk stopped early: a second picture may be missing from the list. Naming one
        // picture is then not enough; everything but text goes black.
        val nodes = listOf(text(64, 400, 800, 480, "pay now"), image(64, 880, 1016, 1620, "Photo"))
        val plan = Masking.plan(nodes, w, h, 2.75f, treeComplete = false)!!
        assertEquals(Masking.POLICY_FALLBACK, plan.policy)
        val pixels = IntArray(w * h) { white }
        Masking.apply(pixels, w, h, plan)
        assertEquals(black, pixels[1200 * w + 500])
        assertEquals(white, pixels[440 * w + 400])
    }

    @Test fun captureIsRefusedWhenNothingIsReadable() {
        val nodes = listOf(MaskNode(Region(0, 0, w, h), "android.view.ViewGroup", null, null, 1))
        assertNull(Masking.plan(nodes, w, h, 2.75f))
        assertNull(Masking.plan(emptyList(), w, h, 2.75f))
        assertNull(Masking.plan(emptyList(), w, h, 2.75f, treeComplete = false))
    }

    @Test fun aTextNodeAsBigAsTheScreenDoesNotKeepTheScreenVisible() {
        // Fallback: a "text" container over the whole screen must not unmask everything.
        val nodes = listOf(MaskNode(Region(0, 0, w, h), "android.view.ViewGroup", "whole chat", null, 4))
        assertNull(Masking.plan(nodes, w, h, 2.75f))
    }

    @Test fun wallpaperBehindMessagesIsNotMasked() {
        val nodes = listOf(
            image(0, 150, w, 1900), // chat wallpaper
            text(64, 400, 800, 480, "a"),
            text(64, 600, 800, 680, "b"),
            text(64, 800, 800, 880, "c"),
            image(64, 1000, 700, 1500),
        )
        val plan = Masking.plan(nodes, w, h, 2.75f)!!
        assertEquals(listOf(Region(64, 1000, 700, 1500)), plan.masked)
    }

    @Test fun applyOnlyEverTurnsPixelsBlack() {
        val pixels = IntArray(w * h) { if (it % 3 == 0) 0xFF336699.toInt() else white }
        val before = pixels.copyOf()
        // Regions partly off screen must not crash or wrap around into other rows.
        val plan = MaskPlan(listOf(Region(-50, -50, 300, 300), Region(900, 1900, 5000, 5000)), emptyList(), Masking.POLICY_MEDIA)
        Masking.apply(pixels, w, h, plan)
        assertTrue(pixels.indices.all { pixels[it] == before[it] || pixels[it] == black })
        assertEquals(black, pixels[0])
        assertEquals(before[300 * w + 300], pixels[300 * w + 300])
        assertEquals(before[10 * w + 400], pixels[10 * w + 400])
    }
}
