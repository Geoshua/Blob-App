package com.geoshua.childsafety.core

object TextNorm {
    private val whitespace = Regex("\\s+")

    /** Trim and collapse whitespace, so the same message compares equal across sources. */
    fun normalise(text: String): String = text.trim().replace(whitespace, " ")
}
