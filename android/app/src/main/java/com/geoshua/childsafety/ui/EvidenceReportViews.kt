package com.geoshua.childsafety.ui

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.geoshua.childsafety.core.design.Palette
import com.geoshua.childsafety.intervention.Design

/**
 * The few view kinds the report page is made of, in the "Still water" tokens (SPEC-v2.md 3):
 * sizes 18 / 16 / 15 sp, 48 dp touch targets, 4 dp grid, one accent, no red anywhere.
 */
internal class EvidenceReportViews(private val context: Context, val palette: Palette) {

    fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun title(text: CharSequence) = text(text, 18f, palette.ink, strong = true)
    fun body(text: CharSequence) = text(text, 16f, palette.ink)
    fun label(text: CharSequence) = text(text, 15f, palette.ink2)

    private fun text(text: CharSequence, sp: Float, color: Int, strong: Boolean = false) = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(color)
        typeface = Design.typeface(context, strong)
    }

    /** A text field with its label above it; returns the field. The label is added to [parent] too. */
    fun field(parent: LinearLayout, label: CharSequence, hint: CharSequence = "", multiLine: Boolean = false): EditText {
        val field = EditText(context).apply {
            id = View.generateViewId()
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(palette.ink)
            setHintTextColor(palette.ink3)
            this.hint = hint
            typeface = Design.typeface(context)
            minHeight = dp(Design.TOUCH_DP)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = fieldBackground()
            // No suggestions: names and statements should not train the keyboard's dictionary.
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                (if (multiLine) InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES else 0)
            if (multiLine) { minLines = 4; gravity = Gravity.TOP or Gravity.START }
        }
        parent.addView(label(label).apply { labelFor = field.id }, spaced(top = 16))
        parent.addView(field, spaced(top = 8))
        return field
    }

    /** A label with a read-only value under it. */
    fun fact(parent: LinearLayout, label: CharSequence, value: CharSequence): TextView {
        parent.addView(label(label), spaced(top = 16))
        return body(value).apply { setTextIsSelectable(true) }.also { parent.addView(it, spaced(top = 4)) }
    }

    fun button(text: CharSequence, primary: Boolean = false) = Button(context).apply {
        this.text = text
        isAllCaps = false
        stateListAnimator = null
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        typeface = Design.typeface(context, strong = true)
        minHeight = dp(Design.TOUCH_DP)
        minimumHeight = dp(Design.TOUCH_DP)
        setPadding(dp(16), dp(8), dp(16), dp(8))
        setPrimary(this, primary)
    }

    /** The accent marks the one primary action of the current stop, and nothing else. */
    fun setPrimary(button: Button, primary: Boolean) {
        button.setTextColor(if (primary) palette.onAccent else palette.ink)
        button.background = if (primary) {
            pressable(shape(palette.accent), shape(palette.accentPressed))
        } else {
            pressable(shape(palette.raised, palette.rule, 1), shape(palette.raised, palette.ink, 2))
        }
    }

    /** A chosen answer: 3 dp ink ring on the raised fill, the same for every option (SPEC-v2.md 3.2). */
    fun setChosen(button: Button, chosen: Boolean) {
        button.isSelected = chosen
        button.setTextColor(palette.ink)
        button.background = if (chosen) shape(palette.raised, palette.ink, 3) else
            pressable(shape(palette.raised, palette.rule, 1), shape(palette.raised, palette.ink, 2))
    }

    /** A sheet with a title. */
    fun card(title: CharSequence) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(20), dp(20), dp(20))
        addView(title(title).apply { isAccessibilityHeading = true })
        setCurrent(this, false)
    }

    /** The accent ring (its focus-ring use) shows which card the blob is talking about. */
    fun setCurrent(card: View, current: Boolean) {
        card.background = if (current) shape(palette.sheet, palette.accent, 2, radiusDp = 24)
        else shape(palette.sheet, palette.rule, 1, radiusDp = 24)
    }

    fun spaced(top: Int = 0, width: Int = MATCH_PARENT) =
        LinearLayout.LayoutParams(width, WRAP_CONTENT).apply { topMargin = dp(top) }

    private fun fieldBackground(): Drawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), shape(palette.raised, palette.accent, 2))
        addState(intArrayOf(), shape(palette.raised, palette.rule, 1))
    }

    private fun pressable(normal: Drawable, pressed: Drawable): Drawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), pressed)
        addState(intArrayOf(android.R.attr.state_focused), pressed)
        addState(intArrayOf(), normal)
    }

    private fun shape(fill: Int, stroke: Int? = null, strokeDp: Int = 0, radiusDp: Int = 16) = GradientDrawable().apply {
        cornerRadius = dp(radiusDp).toFloat()
        setColor(fill)
        if (stroke != null) setStroke(dp(strokeDp), stroke)
    }
}
