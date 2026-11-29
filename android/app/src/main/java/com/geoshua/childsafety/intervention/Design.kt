package com.geoshua.childsafety.intervention

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.view.animation.PathInterpolator
import com.geoshua.childsafety.core.design.Palette

/** Android side of the "Still water" design system (SPEC-v2.md 3). Colours are in [Palette]. */
object Design {
    /** Everywhere. */
    val EASE = PathInterpolator(0.22f, 1f, 0.36f, 1f)

    /** Small overshoot; the blob only. */
    val PLAY = PathInterpolator(0.34f, 1.4f, 0.64f, 1f)

    /** Compact dialog (team decision 2026-11-29): Android's 48 dp minimum instead of the 56 dp child size. */
    const val TOUCH_DP = 48

    fun palette(context: Context): Palette {
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return if (night == Configuration.UI_MODE_NIGHT_YES) Palette.DARK else Palette.LIGHT
    }

    /** False when the system has animations switched off: every motion is then instant. */
    fun motion(): Boolean = ValueAnimator.areAnimatorsEnabled()

    private var regular: Typeface? = null
    private var semiBold: Typeface? = null

    /**
     * Atkinson Hyperlegible Next if its files are in `assets/fonts`, else the system font.
     * Scripts the font lacks (Arabic, Cyrillic) fall back to the system's Noto automatically.
     */
    fun typeface(context: Context, strong: Boolean = false): Typeface {
        if (regular == null) {
            regular = load(context, "fonts/AtkinsonHyperlegibleNext-Regular.ttf") ?: Typeface.DEFAULT
            semiBold = load(context, "fonts/AtkinsonHyperlegibleNext-SemiBold.ttf")
                ?: Typeface.create(Typeface.DEFAULT, 600, false)
        }
        return (if (strong) semiBold else regular)!!
    }

    private fun load(context: Context, path: String): Typeface? = try {
        Typeface.createFromAsset(context.assets, path)
    } catch (e: RuntimeException) {
        null
    }
}
