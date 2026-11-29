package com.geoshua.childsafety.core.voice

import java.security.MessageDigest
import org.json.JSONObject

/**
 * A voice clip is found by its text: the key is the SHA-256 of the trimmed text. Changed
 * wording has a new key, so a stale clip can never be played for it (SPEC-v2.md 6.4).
 * `tools/voice/generate.py` computes the same key.
 */
object VoiceKey {
    fun of(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.trim().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}

/**
 * `assets/voice/manifest.json`: language -> text key -> clip file (relative to `assets/voice`).
 * A language without an entry has no voice; the speaker button is then hidden.
 */
class VoiceManifest(private val clips: Map<String, Map<String, String>>) {

    fun hasLanguage(lang: String): Boolean = !clips[lang].isNullOrEmpty()

    /** The clip file for [text], or null if none was recorded. */
    fun fileFor(lang: String, text: String): String? = clips[lang]?.get(VoiceKey.of(text))

    companion object {
        val EMPTY = VoiceManifest(emptyMap())

        fun fromJson(json: String): VoiceManifest {
            val langs = JSONObject(json).getJSONObject("languages")
            return VoiceManifest(
                langs.keys().asSequence().associateWith { lang ->
                    val entries = langs.getJSONObject(lang)
                    entries.keys().asSequence().associateWith { key -> entries.getJSONObject(key).getString("file") }
                },
            )
        }
    }
}
