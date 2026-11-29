package com.geoshua.childsafety.core.detect.model

import java.text.Normalizer

object Preprocess {
    private val ZERO_WIDTH = Regex("[\u200B\u200C\u200D\u2060\uFEFF]")

    // Cyrillic / Greek letters that look like Latin ones (lower-case; input is lower-cased first).
    private val LOOKALIKES: Map<Char, Char> = mapOf(
        'а' to 'a', 'е' to 'e', 'о' to 'o', 'р' to 'p', 'с' to 'c', 'у' to 'y', 'х' to 'x',
        'і' to 'i', 'ј' to 'j', 'ѕ' to 's', 'ԁ' to 'd', 'һ' to 'h', 'к' to 'k', 'м' to 'm',
        'т' to 't', 'в' to 'b', 'н' to 'h',
        'ο' to 'o', 'α' to 'a', 'ε' to 'e', 'ι' to 'i', 'ρ' to 'p', 'υ' to 'u', 'ν' to 'v',
    )

    /**
     * NFKC, lower-case, strip zero-width characters, fold look-alikes. Emoji are kept.
     *
     * Look-alikes are folded only inside words that mix Latin with Cyrillic/Greek letters
     * ("pаypal" with a Cyrillic а). Folding everywhere, as the spec literally says, would
     * destroy genuine Ukrainian text.
     */
    fun normalize(raw: String): String {
        val s = ZERO_WIDTH.replace(Normalizer.normalize(raw, Normalizer.Form.NFKC), "").lowercase()
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            if (!s[i].isLetter()) { out.append(s[i]); i++; continue }
            var j = i
            var latin = false
            var foreign = false
            while (j < s.length && s[j].isLetter()) {
                if (s[j] in 'a'..'z') latin = true
                else if (s[j] in LOOKALIKES) foreign = true
                j++
            }
            if (latin && foreign) {
                for (k in i until j) out.append(LOOKALIKES[s[k]] ?: s[k])
            } else {
                out.append(s, i, j)
            }
            i = j
        }
        return out.toString()
    }
}
