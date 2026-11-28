package com.geoshua.childsafety.intervention

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.geoshua.childsafety.R
import com.geoshua.childsafety.core.handoff.Payload
import com.geoshua.childsafety.core.intervene.Offer
import com.geoshua.childsafety.core.questionnaire.AnswerIcon
import com.geoshua.childsafety.core.questionnaire.Node
import com.geoshua.childsafety.core.questionnaire.Outcome
import com.geoshua.childsafety.core.questionnaire.Session
import kotlin.math.abs

/**
 * The blob and its card, drawn as a `TYPE_ACCESSIBILITY_OVERLAY` window by the accessibility
 * service (SPEC-app.md 3.5). Shoulder-surfing rule: nothing on screen names danger, the contact
 * or a message; the peek says "Hey, got a second?" at most.
 */
class CheckInOverlay(private val service: AccessibilityService) {

    /** What the child did; [InterventionHub] feeds it to the controller. */
    interface Callbacks {
        fun onOpen()
        fun onDismiss()
        fun onOutcome()
        fun onClose()
        fun onTrust(offer: Offer)
    }

    var callbacks: Callbacks? = null

    private val ctx: Context = ContextThemeWrapper(service, android.R.style.Theme_DeviceDefault_Light_NoActionBar)
    private val wm = service.getSystemService(WindowManager::class.java)
    private val dp = service.resources.displayMetrics.density
    private var root: View? = null
    private var session: Session? = null
    private var offer: Offer? = null
    private var shownAt = 0L

    fun showPeek(o: Offer) {
        offer = o
        session = null
        val blob = BlobView(ctx).apply {
            mood = BlobView.Mood.CURIOUS
            contentDescription = ctx.getString(R.string.checkin_blob_description)
            isClickable = true
            setOnClickListener { callbacks?.onOpen() }
        }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(8), px(8), px(8), px(8)) // room for the bubble's shadow
            clipToPadding = false
        }
        val bubble = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = card(16f)
            setPadding(px(14), px(10), px(14), px(6))
            elevation = px(4).toFloat()
        }
        // Peek (score only): the blob alone. Check-in: the blob also says hello.
        if (!o.quiet) {
            bubble.addView(label(ctx.getString(R.string.checkin_peek_line), 16f).apply {
                setOnClickListener { callbacks?.onOpen() }
            })
        }
        val buttons = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(textButton(R.string.checkin_not_now) { callbacks?.onDismiss() })
        if (!o.quiet) buttons.addView(textButton(R.string.checkin_open) { callbacks?.onOpen() })
        bubble.addView(buttons)
        row.addView(bubble)
        row.addView(blob, LinearLayout.LayoutParams(px(76), px(76)))
        swipeToDismiss(row)
        show(row, peekParams())
        blob.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) // one short haptic at most
    }

    fun openCard(o: Offer) {
        offer = o
        session = Session(Trees.load(service, o.scenario, HandOff.language(service)))
        renderCard()
    }

    fun hide() {
        root?.let { v ->
            try {
                wm.removeView(v)
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "overlay already gone")
            }
        }
        root = null
        session = null
        offer = null
    }

    private fun renderCard() {
        val s = session ?: return
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = card(24f)
            setPadding(px(20), px(16), px(20), px(16))
            elevation = px(8).toFloat()
            isFocusable = true
            isFocusableInTouchMode = true
            setOnKeyListener { _, code, ev ->
                if (code == KeyEvent.KEYCODE_BACK && ev.action == KeyEvent.ACTION_UP) {
                    if (s.canGoBack && s.outcome == null) { s.back(); renderCard() } else callbacks?.onDismiss()
                    true
                } else false
            }
        }
        val blob = BlobView(ctx).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        column.addView(blob, LinearLayout.LayoutParams(px(56), px(56)).apply { gravity = Gravity.CENTER_HORIZONTAL })

        when (val node = s.node) {
            is Node.Question -> {
                blob.mood = BlobView.Mood.LISTENING
                column.addView(label(ctx.getString(R.string.checkin_question_number, s.questionNumber), 13f).apply { alpha = 0.7f })
                column.addView(label(node.text, 20f))
                node.answers.forEachIndexed { i, a ->
                    column.addView(answerButton(a.label, a.icon) {
                        // The tap that opened this screen (or a double tap) must not answer it.
                        if (SystemClock.uptimeMillis() - shownAt >= TAP_GUARD_MS) { s.answer(i); renderCard() }
                    })
                }
                val nav = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
                if (s.canGoBack) nav.addView(textButton(R.string.checkin_back) { s.back(); renderCard() })
                nav.addView(textButton(R.string.checkin_stop) { callbacks?.onDismiss() })
                column.addView(nav, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            is Node.End -> {
                blob.mood = BlobView.Mood.CARING
                callbacks?.onOutcome()
                renderOutcome(column, s, node)
            }
        }
        shownAt = SystemClock.uptimeMillis()
        show(column, cardParams())
        column.requestFocus()
    }

    private fun renderOutcome(column: LinearLayout, s: Session, end: Node.End) {
        val o = offer ?: return
        when (end.outcome) {
            Outcome.ALL_OK -> {
                end.lines.forEach { column.addView(label(it, 18f)) }
                column.addView(wideButton(R.string.checkin_trust) {
                    callbacks?.onTrust(o)
                    column.removeAllViews()
                    column.addView(label(ctx.getString(R.string.checkin_trust_saved), 18f))
                    column.addView(wideButton(R.string.checkin_close) { callbacks?.onClose() })
                })
            }
            Outcome.UNSURE -> {
                end.lines.forEach { column.addView(label(it, 18f)) }
                column.addView(wideButton(R.string.checkin_show_more) { handOff(o, s) })
            }
            Outcome.NEEDS_HELP -> {
                // The first actions are on the card itself, so they are there even without network.
                column.addView(label(ctx.getString(R.string.checkin_help_first), 16f))
                end.lines.forEach { column.addView(label("• $it", 18f)) }
                column.addView(wideButton(R.string.checkin_show_help) { handOff(o, s) })
            }
        }
        column.addView(wideButton(R.string.checkin_close) { callbacks?.onClose() })
    }

    private fun handOff(o: Offer, s: Session) {
        val payload = Payload(
            scenario = o.scenario,
            flags = s.flags,
            language = HandOff.language(service),
            platform = o.app,
            // Age band and region come from the setup flow, which is not built yet.
        )
        callbacks?.onClose() // flags are discarded with the session
        HandOff.open(service, payload)
    }

    // --- windows --------------------------------------------------------------------------

    private fun show(view: View, params: WindowManager.LayoutParams) {
        val old = root
        root = view
        try {
            if (old != null) wm.removeView(old)
            wm.addView(view, params)
        } catch (e: RuntimeException) {
            Log.w(TAG, "overlay could not be shown: ${e.javaClass.simpleName}")
            root = null
        }
    }

    /** Small, bottom corner, above the message field; the chat stays usable underneath. */
    private fun peekParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.BOTTOM or Gravity.END
        x = px(12)
        y = px(PEEK_ABOVE_INPUT_DP)
    }

    /** The card takes focus only while open. */
    private fun cardParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_DIM_BEHIND,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.BOTTOM
        dimAmount = 0.25f
        x = 0
        y = px(12)
        horizontalMargin = 0f
    }

    // --- small builders -------------------------------------------------------------------

    @SuppressLint("ClickableViewAccessibility")
    private fun swipeToDismiss(view: View) {
        var downX = 0f
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; false }
                MotionEvent.ACTION_MOVE -> { v.translationX = (e.rawX - downX).coerceAtLeast(0f); false }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val moved = e.rawX - downX
                    if (abs(moved) > px(96)) callbacks?.onDismiss() else v.animate().translationX(0f).start()
                    false
                }
                else -> false
            }
        }
    }

    private fun card(radiusDp: Float) = GradientDrawable().apply {
        setColor(CARD)
        cornerRadius = radiusDp * dp
    }

    private fun label(text: String, sp: Float) = TextView(ctx).apply {
        this.text = text
        setTextColor(INK)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp) // scales with the system font size
        setPadding(0, px(6), 0, px(6))
    }

    private fun textButton(text: Int, onClick: () -> Unit) = Button(ctx, null, android.R.attr.borderlessButtonStyle).apply {
        setText(text)
        isAllCaps = false
        setTextColor(ACCENT)
        minHeight = px(48)
        minimumHeight = px(48)
        minWidth = px(48)
        minimumWidth = px(48)
        setOnClickListener { onClick() }
    }

    private fun wideButton(text: Int, onClick: () -> Unit) = Button(ctx).apply {
        setText(text)
        isAllCaps = false
        minHeight = px(48)
        minimumHeight = px(48)
        setOnClickListener { onClick() }
    }

    private fun answerButton(text: String, icon: String, onClick: () -> Unit) = Button(ctx).apply {
        this.text = text
        isAllCaps = false
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        minHeight = px(52)
        minimumHeight = px(52)
        compoundDrawablePadding = px(12)
        val res = when (AnswerIcon.fromKey(icon)) {
            AnswerIcon.YES -> R.drawable.ic_answer_yes
            AnswerIcon.NO -> R.drawable.ic_answer_no
            AnswerIcon.OK -> R.drawable.ic_answer_ok
            else -> R.drawable.ic_answer_unsure
        }
        setCompoundDrawablesRelativeWithIntrinsicBounds(res, 0, 0, 0)
        setOnClickListener { onClick() }
    }

    private fun px(value: Int) = (value * dp).toInt()

    private companion object {
        const val TAG = "CheckInOverlay"
        const val PEEK_ABOVE_INPUT_DP = 120
        const val TAP_GUARD_MS = 400L
        const val CARD = 0xFFFFFDF8.toInt()
        const val INK = 0xFF263238.toInt()
        const val ACCENT = 0xFF3E7C73.toInt()
    }
}
