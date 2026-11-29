package com.geoshua.childsafety.core.evidence

/** Why a capture did not happen. Nothing is stored in any of these cases. */
enum class CaptureRefusal {
    /** Less than a second since the last call (SPEC-v2.1.md 4.3). */
    TOO_SOON,
    /** The case already holds the most captures it may hold. */
    CASE_FULL,
    /** The capture before this one is still being masked and saved. */
    BUSY,
    /** The screen in front is not one of the chat apps. */
    NOT_A_CHAT_APP,
    /** Neither media nor text could be found, so nothing could be masked safely. */
    NOTHING_READABLE,
    /** The screen changed while the picture was taken; the mask would not fit it. */
    SCREEN_CHANGED,
    SCREENSHOT_FAILED,
    STORAGE_FAILED,
}

/**
 * SPEC-v2.1.md 4.3 "Pace": one capture per tap, taps closer than a second are ignored, and a
 * case holds at most 20 captures. The capture is always started by the child; this class only
 * ever says no.
 */
class CapturePace(val minGapMs: Long = MIN_GAP_MS, val maxPerCase: Int = MAX_PER_CASE) {

    /**
     * [nowMs] and [lastCallMs] are times since boot, so changing the clock cannot get around
     * the gap. [lastCallMs] is the last call that was let through, or null if there was none.
     */
    fun refusal(nowMs: Long, lastCallMs: Long?, savedInCase: Int): CaptureRefusal? = when {
        savedInCase >= maxPerCase -> CaptureRefusal.CASE_FULL
        lastCallMs != null && nowMs - lastCallMs < minGapMs -> CaptureRefusal.TOO_SOON
        else -> null
    }

    companion object {
        const val MIN_GAP_MS = 1_000L
        const val MAX_PER_CASE = 20
    }
}
