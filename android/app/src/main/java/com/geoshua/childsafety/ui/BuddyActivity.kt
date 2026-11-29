package com.geoshua.childsafety.ui

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.geoshua.childsafety.R
import com.geoshua.childsafety.core.design.BlobMood
import com.geoshua.childsafety.core.design.Palette
import com.geoshua.childsafety.core.intervene.TailSide
import com.geoshua.childsafety.intervention.BlobView
import com.geoshua.childsafety.intervention.Design
import com.geoshua.childsafety.intervention.TailBubbleDrawable

/**
 * Base of the app's own screens, in the "Still water" design system (SPEC-v2.md 3): the `page`
 * surface, white `sheet` cards, one accent for the one primary action, Atkinson Hyperlegible,
 * 48 dp touch targets, no red, no emoji. Follows the system's light or dark setting.
 *
 * A screen is a title bar with a back button and one scrolling column; subclasses fill the
 * column with the helpers below.
 */
abstract class BuddyActivity : Activity() {

    protected lateinit var palette: Palette
        private set
    protected lateinit var column: LinearLayout
        private set
    private lateinit var scroll: ScrollView
    private lateinit var titleView: TextView
    protected val dp: Float get() = resources.displayMetrics.density

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(BuddySettings.localized(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        palette = Design.palette(this)
        window.statusBarColor = palette.page
        window.navigationBarColor = palette.page
        val light = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES
        window.decorView.windowInsetsController?.setSystemBarsAppearance(
            if (light) LIGHT_BARS else 0, LIGHT_BARS,
        )

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.page)
            // Edge to edge: keep clear of the system bars, and of the keyboard when it is open.
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
                WindowInsets.CONSUMED
            }
        }
        window.setDecorFitsSystemWindows(false)
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(8), px(4), px(20), px(4))
        }
        bar.addView(quietButton(getString(R.string.checkin_back), icon = R.drawable.ic_back) { onBackPressed() })
        titleView = text("", 18f, palette.ink, strong = true).apply {
            setPadding(px(8), 0, 0, 0)
            isSingleLine = true
        }
        bar.addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(bar)

        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(8), px(20), px(32))
        }
        scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(column)
        }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    protected fun setScreenTitle(value: String) {
        titleView.text = value
        title = value
    }

    protected fun scrollToTop() = scroll.scrollTo(0, 0)

    // --- text ---------------------------------------------------------------------------------

    protected fun px(value: Int): Int = (value * dp).toInt()

    protected fun text(value: CharSequence, sp: Float, color: Int, strong: Boolean) = TextView(this).apply {
        text = value
        typeface = Design.typeface(this@BuddyActivity, strong)
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp) // scales with the system font size
        setLineSpacing(0f, 1.15f)
    }

    protected fun heading(value: CharSequence, icon: Int = 0) = text(value, 18f, palette.ink, strong = true).apply {
        setPadding(0, 0, 0, px(4))
        if (icon != 0) {
            compoundDrawablePadding = px(12)
            setCompoundDrawablesRelativeWithIntrinsicBounds(tinted(icon, palette.ink), null, null, null)
        }
    }

    protected fun body(value: CharSequence) = text(value, 16f, palette.ink2, strong = false).apply {
        setPadding(0, px(2), 0, px(8))
    }

    protected fun small(value: CharSequence) = text(value, 15f, palette.ink3, strong = false).apply {
        setPadding(0, px(2), 0, px(4))
    }

    /** A line set apart on the raised surface: something to know before tapping. */
    protected fun note(value: CharSequence) = text(value, 15f, palette.ink, strong = false).apply {
        background = GradientDrawable().apply { setColor(palette.raised); cornerRadius = 12 * dp }
        setPadding(px(12), px(8), px(12), px(8))
        layoutParams = matchWidth().apply { topMargin = px(4); bottomMargin = px(4) }
    }

    // --- surfaces -----------------------------------------------------------------------------

    /** A white sheet on the page: one group of things that belong together. */
    protected fun card(vararg children: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(palette.sheet)
            cornerRadius = CARD_RADIUS_DP * dp
            setStroke(px(1), palette.hair)
        }
        setPadding(px(20), px(20), px(20), px(20))
        layoutParams = matchWidth().apply { bottomMargin = px(16) }
        children.forEach(::addView)
    }

    /**
     * The buddy says one line: the blob with a speech bubble whose tail touches it, the same
     * signature as the dialog over a chat (SPEC-v2.md 3.1). Inside the app the blob is an
     * ordinary view (SPEC-v2.1.md 3).
     */
    protected fun buddyLine(line: CharSequence, mood: BlobMood = BlobMood.LISTENING): View {
        val tail = px(8)
        val blob = BlobView(this).apply {
            setMood(mood, animate = false)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val bubble = text(line, 16f, palette.ink, strong = false).apply {
            background = TailBubbleDrawable(palette, 20 * dp, tail.toFloat(), TailSide.LEFT, 28 * dp)
            setPadding(px(16) + tail, px(12), px(16), px(12))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR // the tail is drawn on the left, towards the blob
            layoutParams = matchWidth().apply { bottomMargin = px(16) }
            addView(blob, LinearLayout.LayoutParams(px(56), px(56)))
            addView(bubble, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    protected fun space(heightDp: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(heightDp))
    }

    // --- buttons ------------------------------------------------------------------------------

    private fun button(label: CharSequence, fill: Int, textColor: Int, outline: Boolean, onClick: () -> Unit) =
        text(label, 16f, textColor, strong = true).apply {
            val shape = GradientDrawable().apply {
                setColor(fill)
                cornerRadius = BUTTON_RADIUS_DP * dp
                if (outline) setStroke(px(1), palette.rule)
            }
            background = RippleDrawable(ColorStateList.valueOf(palette.rule), shape, shape)
            gravity = Gravity.CENTER
            minHeight = px(Design.TOUCH_DP)
            setPadding(px(16), px(8), px(16), px(8))
            isClickable = true
            isFocusable = true
            layoutParams = matchWidth().apply { topMargin = px(8) }
            setOnClickListener { onClick() }
        }

    /** The one primary action of a screen or card: the only place the accent fills a shape. */
    protected fun primaryButton(label: CharSequence, icon: Int = 0, onClick: () -> Unit): TextView =
        button(label, palette.accent, palette.onAccent, outline = false, onClick).withIcon(icon, palette.onAccent)

    protected fun secondaryButton(label: CharSequence, icon: Int = 0, onClick: () -> Unit): TextView =
        button(label, palette.raised, palette.ink, outline = true, onClick).withIcon(icon, palette.ink)

    protected fun quietButton(label: CharSequence, icon: Int = 0, strong: Boolean = false, onClick: () -> Unit) =
        text(label, 15f, if (strong) palette.accent else palette.ink2, strong).apply {
            gravity = Gravity.CENTER
            minHeight = px(Design.TOUCH_DP)
            minWidth = px(Design.TOUCH_DP)
            setPadding(px(12), 0, px(12), 0)
            isClickable = true
            isFocusable = true
            background = RippleDrawable(
                ColorStateList.valueOf(palette.hair), null,
                GradientDrawable().apply { setColor(-1); cornerRadius = 12 * dp },
            )
            if (icon != 0) {
                compoundDrawablePadding = px(4)
                setCompoundDrawablesRelativeWithIntrinsicBounds(tinted(icon, currentTextColor), null, null, null)
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setOnClickListener { onClick() }
        }

    private fun TextView.withIcon(icon: Int, color: Int): TextView = apply {
        if (icon == 0) return@apply
        // Icon and label stay together in the middle of the button.
        compoundDrawablePadding = px(8)
        val d = tinted(icon, color)
        val size = px(20)
        d.setBounds(0, 0, size, size)
        val label = android.text.SpannableString("  $text")
        label.setSpan(android.text.style.ImageSpan(d, android.text.style.ImageSpan.ALIGN_CENTER), 0, 1, 0)
        text = label
    }

    /**
     * One option of a choice. Every option looks the same; the chosen one gets a 3 dp ink ring
     * (SPEC-v2.md 3.2): no colour marks one answer as better than another.
     */
    protected fun choice(label: CharSequence, chosen: Boolean, onClick: () -> Unit): TextView =
        text(label, 16f, palette.ink, strong = chosen).apply {
            val shape = GradientDrawable().apply {
                setColor(palette.raised)
                cornerRadius = BUTTON_RADIUS_DP * dp
                if (chosen) setStroke(px(3), palette.ink) else setStroke(px(1), palette.rule)
            }
            background = RippleDrawable(ColorStateList.valueOf(palette.rule), shape, shape)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            minHeight = px(Design.TOUCH_DP)
            setPadding(px(16), px(8), px(16), px(8))
            isClickable = true
            isFocusable = true
            isSelected = chosen
            layoutParams = matchWidth().apply { topMargin = px(8) }
            setOnClickListener { onClick() }
        }

    // --- fields -------------------------------------------------------------------------------

    /** A label with a text field under it. The focus ring is the accent. */
    protected fun field(
        label: CharSequence,
        value: String,
        hint: CharSequence? = null,
        lines: Int = 1,
        onChange: (String) -> Unit,
    ): Pair<View, EditText> {
        val edit = EditText(this).apply {
            setText(value)
            this.hint = hint
            typeface = Design.typeface(this@BuddyActivity)
            setTextColor(palette.ink)
            setHintTextColor(palette.ink3)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            background = fieldBackground()
            setPadding(px(14), px(12), px(14), px(12))
            minHeight = px(Design.TOUCH_DP)
            // No suggestions and no learning: names and account details stay out of the keyboard's dictionary.
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                (if (lines > 1) InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES else 0)
            imeOptions = imeOptions or android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            if (lines > 1) {
                minLines = lines
                gravity = Gravity.TOP or Gravity.START
                setLineSpacing(0f, 1.15f)
            }
            contentDescription = label
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: android.text.Editable?) = onChange(s?.toString().orEmpty())
            })
        }
        val group = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = matchWidth().apply { topMargin = px(12) }
            addView(text(label, 15f, palette.ink2, strong = true).apply { setPadding(0, 0, 0, px(6)) })
            addView(edit, matchWidth())
        }
        return group to edit
    }

    private fun fieldBackground(): Drawable {
        fun shape(strokeDp: Int, stroke: Int) = GradientDrawable().apply {
            setColor(palette.sheet)
            cornerRadius = 12 * dp
            setStroke(px(strokeDp), stroke)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(2, palette.accent))
            addState(intArrayOf(), shape(1, palette.rule))
        }
    }

    protected fun tinted(res: Int, color: Int): Drawable = getDrawable(res)!!.mutate().apply { setTint(color) }

    protected fun matchWidth() =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private companion object {
        const val CARD_RADIUS_DP = 24
        const val BUTTON_RADIUS_DP = 16
        const val LIGHT_BARS = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
    }
}
