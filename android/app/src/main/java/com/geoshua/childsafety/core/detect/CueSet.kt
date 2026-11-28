package com.geoshua.childsafety.core.detect

import java.util.regex.Pattern
import org.json.JSONObject

/**
 * The hand-written cue lists of text-model/cues.json: cue name -> patterns (English and German).
 * The JSON file is the single source; the build copies it into the APK unchanged.
 */
class CueSet(private val cues: Map<String, List<Pattern>>) {

    val names: Set<String> get() = cues.keys

    /** Names of all cues with at least one pattern found in [text]. */
    fun match(text: String): Set<String> {
        val t = normalise(text)
        val hits = LinkedHashSet<String>()
        for ((name, patterns) in cues) {
            if (patterns.any { it.matcher(t).find() }) hits.add(name)
        }
        return hits
    }

    companion object {
        // Same matching as Python's re with IGNORECASE on str: Unicode-aware \b, \w, \d and case.
        private const val FLAGS =
            Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE or Pattern.UNICODE_CHARACTER_CLASS
        private val whitespace = Regex("\\s+")

        /**
         * Android's regex engine (ICU) rejects UNICODE_CHARACTER_CLASS on some versions (seen on
         * API 36) but already treats \w, \b and \d as Unicode, so the flag is not needed there.
         * The JVM (unit tests) needs it for parity with Python.
         */
        private fun compile(regex: String): Pattern = try {
            Pattern.compile(regex, FLAGS)
        } catch (e: IllegalArgumentException) {
            Pattern.compile(regex, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE)
        }

        fun fromJson(json: String): CueSet {
            val specs = JSONObject(json).getJSONObject("cues")
            val out = LinkedHashMap<String, List<Pattern>>()
            for (name in specs.keys()) {
                val spec = specs.getJSONObject(name)
                val patterns = ArrayList<Pattern>()
                for (lang in listOf("en", "de")) {
                    val list = spec.getJSONArray(lang)
                    for (i in 0 until list.length()) patterns.add(compile(list.getString(i)))
                }
                out[name] = patterns
            }
            return CueSet(out)
        }

        /** Mirrors _norm() in text-model/rules.py. */
        fun normalise(text: String): String =
            text.lowercase().replace('\u2019', '\'').replace('`', '\'').replace(whitespace, " ")
    }
}
