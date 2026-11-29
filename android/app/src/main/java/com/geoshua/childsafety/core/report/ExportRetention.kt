package com.geoshua.childsafety.core.report

/**
 * SPEC-v2.md 8 and 12: report exports are plain files (the child is about to hand them over),
 * so they may stay in the app cache for 24 hours at most.
 */
object ExportRetention {
    const val MAX_AGE_MS = 24 * 60 * 60 * 1000L

    /**
     * A file dated in the future means the clock was moved back since it was written. Its real
     * age is unknown, so it counts as expired.
     */
    fun expired(lastModifiedMs: Long, nowMs: Long): Boolean {
        val age = nowMs - lastModifiedMs
        return age >= MAX_AGE_MS || age < 0
    }
}
