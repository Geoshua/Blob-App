package com.geoshua.childsafety.core.design

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The "Still water" colour tokens of SPEC-v2.md 3.2, as 0xAARRGGBB ints. Plain Kotlin so the
 * contrast of every text/background pair is checked by a unit test.
 */
data class Palette(
    /** Dialog and screen surface. */
    val page: Int,
    /** Cards on app screens. */
    val sheet: Int,
    /** Answer and secondary buttons. */
    val raised: Int,
    /** Titles, body, icons, blob outline and eyes. */
    val ink: Int,
    /** Secondary text. */
    val ink2: Int,
    /** Muted text, inactive progress dots. */
    val ink3: Int,
    /** Primary button fill, current dot, focus ring. Used for nothing else. */
    val accent: Int,
    val accentPressed: Int,
    /** Text on the accent. */
    val onAccent: Int,
    /**
     * Mood tints: the blob's four fills, washed out until text reads on them. Fills only, behind
     * the buddy's panel and behind category icons; never text, never a border, never a verdict.
     */
    val mint: Int,
    val sky: Int,
    val lavender: Int,
    val butter: Int,
) {
    /** The tint that belongs to a blob mood: a screen's panel matches the blob sitting on it. */
    fun tint(mood: BlobMood): Int = when (mood) {
        BlobMood.CURIOUS -> mint
        BlobMood.RESTING -> sky
        BlobMood.LISTENING -> lavender
        BlobMood.CARING -> butter
    }

    val tints: List<Int> get() = listOf(mint, sky, lavender, butter)

    /** [ink] at 10 %: dividers. */
    val hair: Int get() = withAlpha(ink, 0.10f)

    /** [ink] at 28 %: button outlines. */
    val rule: Int get() = withAlpha(ink, 0.28f)

    companion object {
        val LIGHT = Palette(
            page = 0xFFF7F9FD.toInt(),
            sheet = 0xFFFFFFFF.toInt(),
            raised = 0xFFEBF0F8.toInt(),
            ink = 0xFF2E3150.toInt(),
            ink2 = 0xFF4B4E6D.toInt(),
            ink3 = 0xFF646780.toInt(),
            accent = 0xFF2F6690.toInt(),
            accentPressed = 0xFF25516F.toInt(),
            onAccent = 0xFFFFFFFF.toInt(),
            mint = 0xFFD9F7F0.toInt(),
            sky = 0xFFD7EEFF.toInt(),
            lavender = 0xFFECEAFD.toInt(),
            butter = 0xFFFFF0C4.toInt(),
        )
        val DARK = Palette(
            page = 0xFF1C1F2E.toInt(),
            sheet = 0xFF22263A.toInt(),
            raised = 0xFF262A3D.toInt(),
            ink = 0xFFEEF0FA.toInt(),
            ink2 = 0xFFB9BDD6.toInt(),
            ink3 = 0xFF9A9FBC.toInt(),
            accent = 0xFF8FC3E8.toInt(),
            accentPressed = 0xFF79B2DA.toInt(),
            onAccent = 0xFF1C1F2E.toInt(),
            mint = 0xFF1E3833.toInt(),
            sky = 0xFF1D3346.toInt(),
            lavender = 0xFF2B2A4B.toInt(),
            butter = 0xFF3A3420.toInt(),
        )

        fun withAlpha(color: Int, alpha: Float): Int =
            ((alpha * 255).toInt() shl 24) or (color and 0x00FFFFFF)

        /** WCAG contrast ratio of two opaque colours. */
        fun contrast(a: Int, b: Int): Double {
            val la = luminance(a)
            val lb = luminance(b)
            return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
        }

        private fun luminance(c: Int): Double {
            fun channel(v: Int): Double {
                val x = v / 255.0
                return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * channel(c shr 16 and 0xFF) + 0.7152 * channel(c shr 8 and 0xFF) + 0.0722 * channel(c and 0xFF)
        }
    }
}

/** Blob fills. Pastels: never text, always with an ink outline (they vanish on white screens). */
enum class BlobMood(val fill: Int) {
    /** Peeking. */
    CURIOUS(0xFFA8E6D7.toInt()),
    /** Dialog put away. */
    RESTING(0xFFB9DDF7.toInt()),
    /** Questions and guide steps. */
    LISTENING(0xFFCEC9F7.toInt()),
    /** Endings and the support step. */
    CARING(0xFFFFE8A3.toInt());

    companion object {
        /** Outline and eyes: the light scheme's ink on every background. */
        const val OUTLINE = 0xFF2E3150.toInt()
    }
}
