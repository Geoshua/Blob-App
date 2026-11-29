package com.geoshua.childsafety.core.design

import com.geoshua.childsafety.core.voice.VoiceKey
import com.geoshua.childsafety.core.voice.VoiceManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteTest {

    /** SPEC-v2.md 3.2: every text/background pair reaches 4.5:1, in light and dark. */
    @Test
    fun everyTextPairPassesContrast() {
        for ((name, p) in listOf("light" to Palette.LIGHT, "dark" to Palette.DARK)) {
            val pairs = listOf(
                "ink on page" to (p.ink to p.page),
                "ink on sheet" to (p.ink to p.sheet),
                "ink on raised" to (p.ink to p.raised),
                "ink2 on sheet" to (p.ink2 to p.sheet),
                "ink3 on sheet" to (p.ink3 to p.sheet),
                "accent on sheet" to (p.accent to p.sheet),
                "ink2 on page" to (p.ink2 to p.page),
                "ink2 on raised" to (p.ink2 to p.raised),
                "ink3 on page" to (p.ink3 to p.page),
                "ink3 on raised" to (p.ink3 to p.raised),
                "accent on page" to (p.accent to p.page),
                "text on accent" to (p.onAccent to p.accent),
                "text on pressed accent" to (p.onAccent to p.accentPressed),
            )
            for ((label, pair) in pairs) {
                val ratio = Palette.contrast(pair.first, pair.second)
                assertTrue("$name: $label is ${"%.2f".format(ratio)}", ratio >= 4.5)
            }
        }
    }

    /** Mood tints are fills behind text and icons: every text role must read on each of them. */
    @Test
    fun everyTextRoleReadsOnEveryMoodTint() {
        for ((name, p) in listOf("light" to Palette.LIGHT, "dark" to Palette.DARK)) {
            for (mood in BlobMood.entries) {
                for ((role, ink) in listOf("ink" to p.ink, "ink2" to p.ink2, "ink3" to p.ink3)) {
                    val ratio = Palette.contrast(ink, p.tint(mood))
                    assertTrue("$name: $role on ${mood.name} tint is ${"%.2f".format(ratio)}", ratio >= 4.5)
                }
            }
            assertEquals(4, p.tints.toSet().size)
        }
    }

    /** The blob's outline and eyes must read on every mood fill, and the outline on white. */
    @Test
    fun blobOutlineReadsOnEveryMoodAndOnWhite() {
        for (mood in BlobMood.entries) {
            assertTrue(mood.name, Palette.contrast(BlobMood.OUTLINE, mood.fill) >= 4.5)
        }
        assertTrue(Palette.contrast(BlobMood.OUTLINE, 0xFFFFFFFF.toInt()) >= 4.5)
    }

    @Test
    fun voiceKeyIsSha256OfTheTrimmedText() {
        // echo -n "Yes" | sha256sum
        assertEquals("85a39ab345d672ff8ca9b9c6876f3adcacf45ee7c1e2dbd2408fd338bd55e07e", VoiceKey.of("Yes"))
        assertEquals(VoiceKey.of("Yes"), VoiceKey.of("  Yes\n"))
    }

    @Test
    fun manifestFindsClipsByText() {
        val m = VoiceManifest.fromJson(
            """{"version":1,"languages":{"en":{"${VoiceKey.of("Yes")}":{"file":"en/85a39ab3.mp3"}},"de":{}}}""",
        )
        assertTrue(m.hasLanguage("en"))
        assertFalse(m.hasLanguage("de"))
        assertFalse(m.hasLanguage("uk"))
        assertEquals("en/85a39ab3.mp3", m.fileFor("en", "Yes"))
        assertNull(m.fileFor("en", "No"))
    }
}
