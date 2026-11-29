package com.geoshua.childsafety.core.evidence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** SPEC-v2.1.md 4.3 "Pace", and the chat text that goes into a log entry. */
class CapturePaceTest {
    private val pace = CapturePace()

    @Test fun firstCaptureIsAllowed() {
        assertNull(pace.refusal(nowMs = 5_000, lastCallMs = null, savedInCase = 0))
    }

    @Test fun callsCloserThanOneSecondAreRefused() {
        assertEquals(CaptureRefusal.TOO_SOON, pace.refusal(nowMs = 5_999, lastCallMs = 5_000, savedInCase = 1))
        assertEquals(CaptureRefusal.TOO_SOON, pace.refusal(nowMs = 5_000, lastCallMs = 5_000, savedInCase = 1))
        assertNull(pace.refusal(nowMs = 6_000, lastCallMs = 5_000, savedInCase = 1))
    }

    @Test fun aCaseHoldsAtMostTwentyCaptures() {
        assertNull(pace.refusal(nowMs = 90_000, lastCallMs = 5_000, savedInCase = 19))
        assertEquals(CaptureRefusal.CASE_FULL, pace.refusal(nowMs = 90_000, lastCallMs = 5_000, savedInCase = 20))
        assertEquals(CaptureRefusal.CASE_FULL, pace.refusal(nowMs = 90_000, lastCallMs = null, savedInCase = 25))
    }

    @Test fun chatIsReadBySideAndTheDraftIsLeftOut() {
        val w = 1080; val h = 2000
        fun text(l: Int, t: Int, r: Int, s: String, cls: String = "android.widget.TextView") =
            MaskNode(Region(l, t, r, t + 60), cls, s, null, 0)
        val chat = ChatReader.read(
            listOf(
                text(140, 80, 600, "lena.x_22"),
                text(64, 400, 500, "send 200€ in 1 hour"),
                text(64, 470, 160, "21:41"),
                text(600, 600, 1016, "please stop"),
                text(64, 1880, 900, "my unsent draft", cls = "android.widget.EditText"),
                text(64, 1900, 900, "Message…"), // below the chat area
            ),
            w, h,
        )
        assertEquals("lena.x_22", chat.title)
        assertEquals(
            listOf(VisibleMessage(ChatReader.OTHER, "send 200€ in 1 hour", "21:41"), VisibleMessage(ChatReader.SELF, "please stop", null)),
            chat.messages,
        )
    }
}
