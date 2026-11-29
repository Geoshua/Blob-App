package com.geoshua.childsafety.core.detect

import java.util.regex.Pattern
import org.json.JSONObject

/**
 * The hand-written cue lists of text-model/cues.json: cue name -> patterns (English and German).
 * The JSON file is the single source; the build copies it into the APK unchanged.
 */
class CueSet(
    private val cues: Map<String, List<Pattern>>,
    /** Patterns this platform's regex engine rejected, as "cue: reason". They are left out. */
    val rejected: List<String> = emptyList(),
) {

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
        private const val BASE_FLAGS = Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE

        /**
         * The JVM needs UNICODE_CHARACTER_CLASS for Unicode-aware \b and \w. Android's regex
         * engine (ICU) is Unicode-aware without it and throws IllegalArgumentException when the
         * flag is passed, so there the pattern is compiled without it.
         */
        private fun compile(pattern: String): Pattern =
            try {
                Pattern.compile(pattern, BASE_FLAGS or Pattern.UNICODE_CHARACTER_CLASS)
            } catch (e: IllegalArgumentException) {
                if (e is java.util.regex.PatternSyntaxException) throw e
                Pattern.compile(pattern, BASE_FLAGS)
            }
        private val whitespace = Regex("\\s+")

        fun fromJson(json: String): CueSet {
            val specs = JSONObject(json).getJSONObject("cues")
            val out = LinkedHashMap<String, List<Pattern>>()
            val rejected = ArrayList<String>()
            for (name in specs.keys()) {
                val spec = specs.getJSONObject(name)
                val patterns = ArrayList<Pattern>()
                for (lang in listOf("en", "de")) {
                    val list = spec.getJSONArray(lang)
                    for (i in 0 until list.length()) {
                        // One pattern the engine rejects must not switch the whole detector off.
                        try {
                            patterns.add(compile(list.getString(i)))
                        } catch (e: RuntimeException) {
                            rejected.add("$name/$lang[$i]: ${e.javaClass.simpleName} ${e.message?.take(80)}")
                        }
                    }
                }
                out[name] = patterns
            }
            return CueSet(out, rejected)
        }

        /** Mirrors _norm() in text-model/rules.py. */
        fun normalise(text: String): String =
            text.lowercase().replace('\u2019', '\'').replace('`', '\'').replace(whitespace, " ")
    }
}
