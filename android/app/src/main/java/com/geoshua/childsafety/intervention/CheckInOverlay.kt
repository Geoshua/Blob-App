package com.geoshua.childsafety.intervention

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import com.geoshua.childsafety.R
import com.geoshua.childsafety.core.Box
import com.geoshua.childsafety.core.design.BlobMood
import com.geoshua.childsafety.core.design.Poof
import com.geoshua.childsafety.core.design.Palette
import com.geoshua.childsafety.core.guide.ActionKind
import com.geoshua.childsafety.core.guide.GuideAction
import com.geoshua.childsafety.core.intervene.BlobMenuItem
import com.geoshua.childsafety.core.intervene.BlobPos
import com.geoshua.childsafety.core.intervene.Edge
import com.geoshua.childsafety.core.intervene.Frame
import com.geoshua.childsafety.core.intervene.OpenerAnswer
import com.geoshua.childsafety.core.intervene.Placement
import com.geoshua.childsafety.core.intervene.Screen
import com.geoshua.childsafety.core.intervene.TailSide
import com.geoshua.childsafety.core.questionnaire.AnswerIcon
import com.geoshua.childsafety.core.questionnaire.Outcome
import kotlin.math.hypot

/**
 * The blob and its dialog, drawn by the accessibility service as two `TYPE_ACCESSIBILITY_OVERLAY`
 * windows (SPEC-v2.md 4).
 *
 * - The blob has its own small window and can be dragged; it snaps to the nearer side.
 * - The dialog opens beside the blob, on the side with room, joined to it by a tail.
 * - Tapping or dragging the blob while the dialog is open puts the dialog away; the blob stays.
 * - Shoulder-surfing rule: the blob and the peek line never name danger, a contact or a message.
 *
 * This class only draws and reports touches; [InterventionHub] decides what they mean.
 */
class CheckInOverlay(private val service: AccessibilityService) {

    interface Callbacks {
        fun onBlobTap()
        fun onDragStart()
        fun onNotNow()
        fun onOpener(answer: OpenerAnswer)
        fun onAnswer(index: Int)
        fun onBack()
        fun onAction(action: GuideAction)
        fun onStartGuide()
        fun onTrust()

        /** An answer of a [showChoices] screen was tapped. */
        fun onChoice(index: Int)
        fun onFinish()
        fun onSpeaker()

        /** Capture mode: "Save this view" and "Done" on the small bar (SPEC-v2.1.md 4.3). */
        fun onCaptureSave()
        fun onCaptureDone()

        /** A touch landed outside the open dialog (and not on the blob): the dialog steps aside. */
        fun onOutsideTap()

        /** The menu was asked for: the "more" button in the dialog, or a long press on the blob. */
        fun onMenu()
        fun onMenuItem(item: BlobMenuItem)
    }

    var callbacks: Callbacks? = null

    val context: Context get() = service

    /** The service, with the language from the settings screen applied to its texts. */
    private val ctx: Context get() = com.geoshua.childsafety.ui.BuddySettings.localized(service, keep = true)

    /**
     * Always the light scheme: a white dialog, also on phones in dark mode (team decision
     * 2026-11-29). The dialog sits on top of other apps, so it does not follow this app's theme.
     */
    private val palette: Palette = Palette.LIGHT
    private val wm = service.getSystemService(WindowManager::class.java)
    private val dp = service.resources.displayMetrics.density
    private val prefs = service.getSharedPreferences("buddy", Context.MODE_PRIVATE)
    private val slop = ViewConfiguration.get(service).scaledTouchSlop

    private var blob: BlobView? = null
    private var blobParams: WindowManager.LayoutParams? = null
    private var dialog: View? = null
    private var speaker: ImageView? = null

    private var pos = BlobPos(
        if (prefs.getString(KEY_EDGE, "RIGHT") == "LEFT") Edge.LEFT else Edge.RIGHT,
        prefs.getFloat(KEY_Y, 0.78f),
    )
    /** Capture mode: where the blob sat before it docked at the bottom; null outside capture mode. */
    private var dockedFrom: BlobPos? = null
    private var tucked = false
    private var dragging = false
    private var hidden = false
    private var keyboardTop: Int? = null
    private var shownAt = 0L
    private var snap: ValueAnimator? = null

    /** Draws the current dialog again (after a move, a keyboard change, a new screen). */
    private var rebuild: (() -> Unit)? = null

    // --- what the hub asks for ---------------------------------------------------------------

    /** The blob appears. [quiet]: the blob alone; otherwise it also says "Hey, got a second?". */
    fun showPeek(quiet: Boolean) {
        tucked = false
        val fresh = blob == null
        placeBlob(BlobMood.CURIOUS)
        if (fresh) {
            blob?.pop()
            blob?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) // one short haptic at most
        }
        rebuild = if (quiet) null else { { showCard(focusable = false, compact = true) { peekBubble(it) } } }
        removeDialog()
        rebuild?.invoke()
    }

    /** The dialog shows [screen]. [voice]: a recording exists, so the speaker button is offered. */
    fun showScreen(screen: Screen, supported: Set<ActionKind>, voice: Boolean, speaking: Boolean) {
        undock()
        tucked = false
        val caring = screen is Screen.Ending || screen is Screen.Finished ||
            (screen is Screen.Step && screen.step.id == "support")
        placeBlob(if (caring) BlobMood.CARING else BlobMood.LISTENING)
        rebuild = { showCard(focusable = true) { render(it, screen, supported, voice, speaking) } }
        rebuild?.invoke()
        if (screen is Screen.Step && screen.step.id == "calm") blob?.breathe() else blob?.stopBreathing()
    }

    /** A short closing line with one button (after "This is someone I trust"). */
    fun showMessage(text: String) {
        placeBlob(BlobMood.CARING)
        rebuild = {
            showCard(focusable = true) { col ->
                col.addView(header(null, voice = false, speaking = false))
                col.addView(body(text))
                col.addView(primaryButton(ctx.getString(R.string.checkin_close)) { callbacks?.onFinish() })
            }
        }
        rebuild?.invoke()
    }

    /**
     * A short question with tap answers that is not part of a question tree: "Do you know this
     * person?" and "For how long?" (SPEC-app.md 3.9). Every answer looks the same.
     */
    fun showChoices(title: String, choices: List<String>) {
        tucked = false
        blob?.stopBreathing()
        placeBlob(BlobMood.LISTENING)
        rebuild = {
            showCard(focusable = true) { col ->
                col.addView(header(null, voice = false, speaking = false, menu = false))
                col.addView(title(title))
                choices.forEachIndexed { i, choice ->
                    col.addView(secondaryButton(choice) { callbacks?.onChoice(i) })
                }
                col.addView(backButton())
            }
        }
        rebuild?.invoke()
    }

    /** The dialog goes away for now; the blob stays, smaller and half-tucked at its edge. */
    fun putAway() {
        undock()
        rebuild = null
        removeDialog()
        tucked = true
        blob?.stopBreathing()
        if (dragging) {
            // Mid-drag: only the look changes; the finger decides where it is.
            blob?.setMood(BlobMood.RESTING)
        } else placeBlob(BlobMood.RESTING)
    }

    /**
     * Capture mode (SPEC-v2.1.md 4.3): the dialog makes room for the chat. The blob docks at the
     * bottom on its own side and a small bar offers "Save this view" and "Done". [saved] is how
     * many views the case holds; [note] is one neutral line, for example after a failed try.
     * Nothing on the bar says what is being saved or why.
     */
    fun showCapture(saved: Int, note: String?, unsaved: Boolean) {
        tucked = false
        if (dockedFrom == null) dockedFrom = pos
        pos = dockPos()
        blob?.stopBreathing()
        placeBlob(BlobMood.LISTENING)
        rebuild = { showCard(focusable = false, compact = true) { captureBar(it, saved, note, unsaved) } }
        rebuild?.invoke()
    }

    /** At the bottom over the message field; with the keyboard open, at the top instead. */
    private fun dockPos() = BlobPos((dockedFrom ?: pos).edge, if (keyboardTop != null) 0f else 1f)

    /**
     * The blob's menu (SPEC-v2.1.md 7): what First10 had on its home screen, as a short list.
     * The child asked for it, so it may name things; it still never shows a name or a message.
     */
    fun showMenu(items: List<BlobMenuItem>) {
        undock()
        tucked = false
        blob?.stopBreathing()
        placeBlob(BlobMood.LISTENING)
        rebuild = {
            showCard(focusable = true) { col ->
                col.addView(header(null, voice = false, speaking = false, menu = false))
                items.forEachIndexed { i, item ->
                    val click = { callbacks?.onMenuItem(item) ?: Unit }
                    val label = ctx.getString(menuLabel(item))
                    col.addView(if (i == 0) primaryButton(label, click) else secondaryButton(label, click))
                }
                col.addView(backButton())
            }
        }
        rebuild?.invoke()
    }

    private fun menuLabel(item: BlobMenuItem): Int = when (item) {
        BlobMenuItem.GUIDE -> R.string.menu_guide
        BlobMenuItem.SAVE -> R.string.menu_save
        BlobMenuItem.REPORT -> R.string.menu_report
        BlobMenuItem.TAKE_IT_DOWN -> R.string.menu_take_it_down
        BlobMenuItem.HELP -> R.string.menu_help
        BlobMenuItem.CALL_HELPLINE -> R.string.menu_call_helpline
        BlobMenuItem.CALL_EMERGENCY -> R.string.menu_call_emergency
    }

    /** The blob and the bar must not be in the picture: gone before the shot, back right after. */
    fun hideForShot() {
        blob?.visibility = View.INVISIBLE
        dialog?.visibility = View.INVISIBLE
    }

    fun showAfterShot() {
        if (hidden) return
        blob?.visibility = View.VISIBLE
        dialog?.visibility = View.VISIBLE
    }

    private fun undock() {
        dockedFrom?.let { pos = it }
        dockedFrom = null
    }

    fun hide() {
        // Seen leaving, it says goodbye; hidden (lock screen) or with animations off it is simply gone.
        val leaving = blob
        val place = blobParams
        if (leaving != null && place != null && !hidden && !dragging && Design.motion()) poof(place, leaving.mood)
        undock()
        rebuild = null
        removeDialog()
        snap?.cancel()
        blob?.let(::remove)
        blob = null
        blobParams = null
        tucked = false
        dragging = false
    }

    /** Lock screen or screen off: nothing is drawn, but nothing is forgotten either. */
    fun setHidden(value: Boolean) {
        if (hidden == value) return
        hidden = value
        val v = if (value) View.GONE else View.VISIBLE
        blob?.visibility = v
        dialog?.visibility = v
        // Coming back into view (the child left this app for a chat, or unlocked the phone), the
        // blob arrives the way it always does, and what it shows fades in after it.
        if (!value && Design.motion()) {
            blob?.pop()
            dialog?.let {
                it.alpha = 0f
                it.animate().alpha(1f).setStartDelay(150).setDuration(250).setInterpolator(Design.EASE).start()
            }
        }
    }

    /** The keyboard opened, closed or changed height: blob and dialog move out of its way. */
    fun setKeyboardTop(top: Int?) {
        if (top == keyboardTop) return
        keyboardTop = top
        if (dockedFrom != null) pos = dockPos()
        if (blob == null || dragging) return
        placeBlob(blob!!.mood)
        rebuild?.invoke()
    }

    fun setSpeaking(speaking: Boolean) {
        speaker?.setImageResource(if (speaking) R.drawable.ic_voice_stop else R.drawable.ic_voice)
        speaker?.contentDescription =
            ctx.getString(if (speaking) R.string.checkin_voice_stop else R.string.checkin_voice_play)
    }

    // --- blob window ---------------------------------------------------------------------------

    private fun frame(): Frame {
        val m = wm.currentWindowMetrics
        val bars = m.windowInsets.getInsetsIgnoringVisibility(
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
        )
        return Frame(m.bounds.width(), m.bounds.height(), bars.top, bars.bottom, keyboardTop)
    }

    private fun blobBox(f: Frame = frame()): Box = Placement.blob(
        pos, f,
        size = px(if (tucked) BLOB_AWAY_DP else BLOB_DP),
        margin = px(if (tucked) 0 else MARGIN_DP),
        tuck = if (tucked) px(TUCK_DP) else 0,
        // Docked for a capture the blob sits right at the bottom, over the message field: the
        // one place where no messages are.
        bottomClear = if (dockedFrom != null) 0 else px(ABOVE_INPUT_DP),
    )

    /** A curious blob looks into the screen, towards the chat: away from the edge it sits at. */
    private fun lookDirection(): Float = if (pos.edge == Edge.RIGHT) -1f else 1f

    private fun placeBlob(mood: BlobMood) {
        val box = blobBox()
        val existing = blob
        if (existing == null) {
            val view = BlobView(ctx).apply {
                setMood(mood, animate = false)
                lookTowards = lookDirection()
                contentDescription = ctx.getString(R.string.checkin_blob_description)
                isClickable = true
                visibility = if (hidden) View.GONE else View.VISIBLE
            }
            makeDraggable(view)
            talkBackActions(view)
            val params = overlayParams(box.right - box.left, box.bottom - box.top, focusable = false).apply {
                gravity = Gravity.TOP or Gravity.LEFT
                x = box.left
                y = box.top
            }
            if (add(view, params)) {
                blob = view
                blobParams = params
            }
            return
        }
        existing.setMood(mood)
        existing.lookTowards = lookDirection()
        val params = blobParams ?: return
        snap?.cancel()
        params.width = box.right - box.left
        params.height = box.bottom - box.top
        params.x = box.left
        params.y = box.top
        update(existing, params)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun makeDraggable(view: BlobView) {
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        // A finger that rests on the blob without moving asks for the menu.
        var longPressed = false
        val longPress = Runnable {
            longPressed = true
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            callbacks?.onMenu()
        }
        view.setOnTouchListener { _, e ->
            val params = blobParams ?: return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snap?.cancel()
                    downX = e.rawX; downY = e.rawY
                    startX = params.x; startY = params.y
                    dragging = false
                    longPressed = false
                    view.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!dragging && !longPressed && hypot(dx, dy) > slop) {
                        view.removeCallbacks(longPress)
                        dragging = true
                        // Moving the blob closes whatever it was showing, so nothing blocks the screen.
                        removeDialog()
                        callbacks?.onDragStart()
                    }
                    if (dragging) {
                        params.x = startX + dx.toInt()
                        params.y = startY + dy.toInt()
                        update(view, params)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.removeCallbacks(longPress)
                    if (dragging) {
                        dragging = false
                        drop(view, params)
                    } else if (longPressed) {
                        // The menu is already open; letting go is not a tap.
                    } else if (e.actionMasked == MotionEvent.ACTION_UP) {
                        view.squeeze()
                        callbacks?.onBlobTap()
                    }
                }
            }
            true
        }
    }

    /** The finger let go: remember the nearer edge and height, then slide there. */
    private fun drop(view: BlobView, params: WindowManager.LayoutParams) {
        val f = frame()
        pos = Placement.snap(
            params.x, params.y, f,
            size = params.width,
            margin = px(if (tucked) 0 else MARGIN_DP),
            bottomClear = px(ABOVE_INPUT_DP),
        )
        prefs.edit().putString(KEY_EDGE, pos.edge.name).putFloat(KEY_Y, pos.yFraction).apply()
        val target = blobBox(f)
        val fromX = params.x
        val fromY = params.y
        val settle = {
            params.x = target.left; params.y = target.top
            params.width = target.right - target.left; params.height = target.bottom - target.top
            update(view, params)
            rebuild?.invoke()
        }
        if (!Design.motion()) {
            settle()
            return
        }
        snap = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 200
            interpolator = Design.EASE
            addUpdateListener {
                val t = it.animatedValue as Float
                params.x = (fromX + (target.left - fromX) * t).toInt()
                params.y = (fromY + (target.top - fromY) * t).toInt()
                update(view, params)
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) { settle() }
            })
            start()
        }
    }

    /** TalkBack users cannot drag: they get the same moves as actions. */
    private fun talkBackActions(view: BlobView) {
        view.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.action_move_blob, ctx.getString(R.string.checkin_move_blob)))
                info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.action_not_now, ctx.getString(R.string.checkin_not_now)))
                info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.action_blob_menu, ctx.getString(R.string.menu_open)))
            }

            override fun performAccessibilityAction(host: View, action: Int, args: android.os.Bundle?): Boolean = when (action) {
                R.id.action_move_blob -> {
                    pos = pos.copy(edge = if (pos.edge == Edge.LEFT) Edge.RIGHT else Edge.LEFT)
                    prefs.edit().putString(KEY_EDGE, pos.edge.name).apply()
                    placeBlob(view.mood)
                    rebuild?.invoke()
                    true
                }
                R.id.action_not_now -> { callbacks?.onNotNow(); true }
                R.id.action_blob_menu -> { callbacks?.onMenu(); true }
                AccessibilityNodeInfo.ACTION_CLICK -> { callbacks?.onBlobTap(); true }
                else -> super.performAccessibilityAction(host, action, args)
            }
        }
    }

    // --- dialog window -------------------------------------------------------------------------

    /** [compact]: the small peek bubble; otherwise the full dialog. */
    private fun showCard(focusable: Boolean, compact: Boolean = false, content: (LinearLayout) -> Unit) {
        if (blob == null) return
        val f = frame()
        val tail = px(TAIL_DP)
        val place = Placement.dialog(
            blobBox(f), pos.edge, f,
            margin = px(MARGIN_DP),
            maxWidth = px(if (compact) PEEK_WIDTH_DP else MAX_WIDTH_DP) + tail,
            minSideWidth = px(MIN_SIDE_DP),
        )
        val sideTail = place.tailSide == TailSide.LEFT || place.tailSide == TailSide.RIGHT
        val tailAt = when {
            !sideTail -> place.tailOffset.toFloat()
            place.growsUp -> -place.tailOffset.toFloat()
            else -> place.tailOffset.toFloat()
        }
        val pad = px(if (compact) PEEK_PAD_DP else PAD_DP)
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = TailBubbleDrawable(palette, RADIUS_DP * dp, tail.toFloat(), place.tailSide, tailAt)
            setPadding(
                pad + if (place.tailSide == TailSide.LEFT) tail else 0,
                pad + if (place.tailSide == TailSide.TOP) tail else 0,
                pad + if (place.tailSide == TailSide.RIGHT) tail else 0,
                pad + if (place.tailSide == TailSide.BOTTOM) tail else 0,
            )
            visibility = if (hidden) View.GONE else View.VISIBLE
        }
        val column = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        content(column)
        val scroll = MaxHeightScrollView(ctx, (place.maxHeight - 2 * pad - tail).coerceAtLeast(px(120))).apply {
            isVerticalScrollBarEnabled = false
            addView(column)
        }
        card.addView(scroll, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        if (focusable) {
            // A touch anywhere else minimises the blob: the child wants the screen underneath.
            // The touch still reaches the app below. A touch on the blob itself is the blob's own business.
            card.setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_OUTSIDE && !onBlob(e.rawX, e.rawY)) callbacks?.onOutsideTap()
                false
            }
            card.isFocusableInTouchMode = true
            card.setOnKeyListener { _, code, ev ->
                if (code == KeyEvent.KEYCODE_BACK && ev.action == KeyEvent.ACTION_UP) {
                    callbacks?.onBack()
                    true
                } else false
            }
        }
        val params = overlayParams(place.width, WindowManager.LayoutParams.WRAP_CONTENT, focusable).apply {
            gravity = (if (place.growsUp) Gravity.BOTTOM else Gravity.TOP) or Gravity.LEFT
            x = place.left
            y = if (place.growsUp) f.height - place.anchorY else place.anchorY
        }
        val wasOpen = dialog != null
        removeDialog()
        if (!add(card, params)) return
        dialog = card
        shownAt = SystemClock.uptimeMillis()
        if (focusable) card.requestFocus()
        if (Design.motion()) {
            // New dialog: grows out of the tail. New screen in an open dialog: content slides in.
            if (!wasOpen) {
                card.alpha = 0f
                card.animate().alpha(1f).setDuration(250).setInterpolator(Design.EASE).start()
            } else {
                column.alpha = 0f
                column.translationX = 24 * dp
                column.animate().alpha(1f).translationX(0f).setDuration(300).setInterpolator(Design.EASE).start()
            }
        }
    }

    /** Whether a screen point lies on the blob. Outside touches in other apps' windows come without a place (0, 0). */
    private fun onBlob(x: Float, y: Float): Boolean {
        val p = blobParams ?: return false
        return x >= p.x && x <= p.x + p.width && y >= p.y && y <= p.y + p.height
    }

    /**
     * The blob's goodbye when it is dismissed or closed (SPEC-v2.1.md 9.3): a small pop and
     * soft sparks, in a window of its own that takes no touches and removes itself.
     */
    private fun poof(at: WindowManager.LayoutParams, mood: BlobMood) {
        val size = at.width * Poof.ROOM
        val view = PoofView(service, mood)
        val params = overlayParams(size, size, focusable = false).apply {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            gravity = Gravity.TOP or Gravity.LEFT
            x = at.x + at.width / 2 - size / 2
            y = at.y + at.height / 2 - size / 2
        }
        if (add(view, params)) view.play { remove(view) }
    }

    private fun removeDialog() {
        dialog?.let(::remove)
        dialog = null
        speaker = null
    }

    // --- screens -------------------------------------------------------------------------------

    private fun peekBubble(col: LinearLayout) {
        col.addView(body(ctx.getString(R.string.checkin_peek_line)).apply {
            setPadding(px(8), px(4), px(8), 0)
            setTextColor(palette.ink)
            setOnClickListener { callbacks?.onBlobTap() }
        })
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        row.addView(quietButton(ctx.getString(R.string.checkin_not_now)) { callbacks?.onNotNow() })
        row.addView(quietButton(ctx.getString(R.string.checkin_open), strong = true) { callbacks?.onBlobTap() })
        col.addView(row, matchWidth())
    }

    private fun captureBar(col: LinearLayout, saved: Int, note: String?, unsaved: Boolean) {
        val line = note ?: if (saved > 0) ctx.getString(R.string.capture_count, saved) else ctx.getString(R.string.capture_intro)
        col.addView(body(line).apply {
            setPadding(px(8), px(4), px(8), 0)
            setTextColor(palette.ink)
        })
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        row.addView(quietButton(ctx.getString(R.string.capture_done)) { callbacks?.onCaptureDone() })
        // Strong while something on screen is not saved yet; quiet right after a save. No words about it.
        row.addView(quietButton(ctx.getString(R.string.capture_save), strong = unsaved) { callbacks?.onCaptureSave() })
        col.addView(row, matchWidth())
    }

    private fun render(col: LinearLayout, screen: Screen, supported: Set<ActionKind>, voice: Boolean, speaking: Boolean) {
        when (screen) {
            is Screen.Opener -> {
                col.addView(header(null, voice, speaking))
                col.addView(title(screen.text))
                col.addView(answerButton(screen.yes, AnswerIcon.YES) { callbacks?.onOpener(OpenerAnswer.YES) })
                col.addView(answerButton(screen.no, AnswerIcon.NO) { callbacks?.onOpener(OpenerAnswer.NO) })
                col.addView(answerButton(screen.unsure, AnswerIcon.UNSURE) { callbacks?.onOpener(OpenerAnswer.UNSURE) })
            }
            is Screen.Question -> {
                col.addView(header(null, voice, speaking))
                col.addView(title(screen.node.text))
                screen.node.answers.forEachIndexed { i, a ->
                    col.addView(answerButton(a.label, AnswerIcon.fromKey(a.icon) ?: AnswerIcon.UNSURE) { callbacks?.onAnswer(i) })
                }
                if (screen.canGoBack) col.addView(backButton())
            }
            is Screen.Ending -> {
                col.addView(header(null, voice, speaking))
                screen.lines.forEach { col.addView(body(it)) }
                when (screen.outcome) {
                    Outcome.ALL_OK -> {
                        col.addView(secondaryButton(ctx.getString(R.string.checkin_trust)) { callbacks?.onTrust() })
                        col.addView(primaryButton(ctx.getString(R.string.checkin_close)) { callbacks?.onFinish() })
                    }
                    else -> {
                        col.addView(primaryButton(ctx.getString(R.string.checkin_show_help)) { callbacks?.onStartGuide() })
                        col.addView(secondaryButton(ctx.getString(R.string.checkin_close)) { callbacks?.onFinish() })
                    }
                }
            }
            is Screen.Step -> {
                col.addView(header(screen.index to screen.count, voice, speaking))
                col.addView(title(screen.step.title, stepIcon(screen.step.icon)))
                // A long step comes as several short cards; its buttons are on the last one.
                col.addView(if (screen.isNote) note(screen.text) else body(screen.text))
                if (screen.lastPage) {
                    screen.step.actions.filter { it.kind in supported }.forEachIndexed { i, action ->
                        val click = { callbacks?.onAction(action) ?: Unit }
                        col.addView(if (i == 0) primaryButton(action.label, click) else secondaryButton(action.label, click))
                    }
                } else {
                    val more = ctx.getString(R.string.checkin_more)
                    col.addView(primaryButton(more) { callbacks?.onAction(GuideAction(ActionKind.NEXT, more)) })
                }
                if (screen.canGoBack) col.addView(backButton())
            }
            is Screen.Finished -> {
                col.addView(header(null, voice, speaking))
                col.addView(title(screen.text, R.drawable.ic_answer_yes))
                col.addView(primaryButton(ctx.getString(R.string.checkin_close)) { callbacks?.onFinish() })
            }
        }
    }

    /** Progress dots (guide steps only), the speaker and "Not now". */
    private fun header(progress: Pair<Int, Int>?, voice: Boolean, speaking: Boolean, menu: Boolean = true): View {
        val p = palette
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        if (progress != null) {
            row.addView(DotsView(ctx, progress.second, progress.first, p).apply {
                contentDescription = ctx.getString(R.string.checkin_step_of, progress.first + 1, progress.second)
            })
        }
        row.addView(Space(ctx), LinearLayout.LayoutParams(0, 0, 1f))
        if (voice) {
            speaker = iconButton(if (speaking) R.drawable.ic_voice_stop else R.drawable.ic_voice,
                ctx.getString(if (speaking) R.string.checkin_voice_stop else R.string.checkin_voice_play)) { callbacks?.onSpeaker() }
            row.addView(speaker)
        }
        if (menu) row.addView(iconButton(R.drawable.ic_menu, ctx.getString(R.string.menu_open)) { callbacks?.onMenu() })
        row.addView(iconButton(R.drawable.ic_close, ctx.getString(R.string.checkin_not_now)) { callbacks?.onNotNow() })
        // The 56 dp touch targets bring their own air: pull the row up and out so the icons align with the padding.
        return row.apply { layoutParams = matchWidth().apply { topMargin = -px(10); marginEnd = -px(10) } }
    }

    // --- small builders ------------------------------------------------------------------------

    private fun text(value: String, sp: Float, color: Int, strong: Boolean) = TextView(ctx).apply {
        text = value
        typeface = Design.typeface(ctx, strong)
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp) // scales with the system font size
        setLineSpacing(0f, 1.15f)
    }

    private fun title(value: String, icon: Int = 0) = text(value, 18f, palette.ink, strong = true).apply {
        setPadding(0, px(2), 0, px(6))
        if (icon != 0) {
            compoundDrawablePadding = px(12)
            setCompoundDrawablesRelativeWithIntrinsicBounds(tinted(icon, palette.ink), null, null, null)
        }
    }

    private fun body(value: String) = text(value, 16f, palette.ink2, strong = false).apply {
        setPadding(0, px(2), 0, px(8))
    }

    /** The deadline note: set apart on a raised surface. */
    private fun note(value: String) = text(value, 16f, palette.ink, strong = false).apply {
        background = GradientDrawable().apply { setColor(palette.raised); cornerRadius = 12 * dp }
        setPadding(px(12), px(8), px(12), px(8))
        layoutParams = matchWidth().apply { bottomMargin = px(12) }
    }

    private fun button(label: String, fill: Int, textColor: Int, outline: Boolean, onClick: () -> Unit) =
        text(label, 16f, textColor, strong = true).apply {
            val p = palette
            val shape = GradientDrawable().apply {
                setColor(fill)
                cornerRadius = BUTTON_RADIUS_DP * dp
                if (outline) setStroke(px(1), p.rule)
            }
            background = RippleDrawable(ColorStateList.valueOf(p.rule), shape, shape)
            gravity = Gravity.CENTER
            minHeight = px(Design.TOUCH_DP)
            setPadding(px(16), px(8), px(16), px(8))
            isClickable = true
            isFocusable = true
            layoutParams = matchWidth().apply { topMargin = px(6) }
            setOnClickListener { guarded(onClick) }
        }

    private fun primaryButton(label: String, onClick: () -> Unit): TextView {
        val p = palette
        return button(label, p.accent, p.onAccent, outline = false, onClick)
    }

    private fun secondaryButton(label: String, onClick: () -> Unit): TextView {
        val p = palette
        return button(label, p.raised, p.ink, outline = true, onClick)
    }

    /** Every answer looks the same: no colour says which one is "right". */
    private fun answerButton(label: String, icon: AnswerIcon, onClick: () -> Unit): TextView {
        val p = palette
        val res = when (icon) {
            AnswerIcon.YES -> R.drawable.ic_answer_yes
            AnswerIcon.NO -> R.drawable.ic_answer_no
            AnswerIcon.OK -> R.drawable.ic_answer_ok
            AnswerIcon.UNSURE -> R.drawable.ic_answer_unsure
        }
        return button(label, p.raised, p.ink, outline = true, onClick).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            compoundDrawablePadding = px(12)
            setCompoundDrawablesRelativeWithIntrinsicBounds(tinted(res, p.ink), null, null, null)
        }
    }

    private fun quietButton(label: String, strong: Boolean = false, onClick: () -> Unit) =
        text(label, 15f, if (strong) palette.accent else palette.ink2, strong).apply {
            gravity = Gravity.CENTER
            minHeight = px(Design.TOUCH_DP)
            minWidth = px(Design.TOUCH_DP)
            setPadding(px(12), 0, px(12), 0)
            isClickable = true
            isFocusable = true
            background = RippleDrawable(ColorStateList.valueOf(palette.hair), null, GradientDrawable().apply { setColor(-1); cornerRadius = 12 * dp })
            setOnClickListener { guarded(onClick) }
        }

    private fun backButton() = quietButton(ctx.getString(R.string.checkin_back)) { callbacks?.onBack() }.apply {
        compoundDrawablePadding = px(4)
        setCompoundDrawablesRelativeWithIntrinsicBounds(tinted(R.drawable.ic_back, palette.ink2), null, null, null)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(4) }
    }

    private fun iconButton(icon: Int, description: String, onClick: () -> Unit) = ImageView(ctx).apply {
        setImageDrawable(tinted(icon, palette.ink2))
        contentDescription = description
        scaleType = ImageView.ScaleType.CENTER
        isClickable = true
        isFocusable = true
        background = RippleDrawable(ColorStateList.valueOf(palette.hair), null, GradientDrawable().apply { setColor(-1); shape = GradientDrawable.OVAL })
        layoutParams = LinearLayout.LayoutParams(px(Design.TOUCH_DP), px(Design.TOUCH_DP))
        setOnClickListener { onClick() }
    }

    private fun stepIcon(name: String): Int = when (name) {
        "heart" -> R.drawable.ic_step_heart
        "ban" -> R.drawable.ic_step_ban
        "clipboard" -> R.drawable.ic_step_clipboard
        "user-x" -> R.drawable.ic_step_user_x
        "image-off" -> R.drawable.ic_step_image_off
        "shield" -> R.drawable.ic_step_shield
        "users" -> R.drawable.ic_step_users
        else -> 0
    }

    private fun tinted(res: Int, color: Int) = ctx.getDrawable(res)!!.mutate().apply { setTint(color) }

    /** The tap that opened this screen (or a double tap) must not also answer it. */
    private fun guarded(onClick: () -> Unit) {
        if (SystemClock.uptimeMillis() - shownAt >= TAP_GUARD_MS) onClick()
    }

    private fun matchWidth() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private fun overlayParams(width: Int, height: Int, focusable: Boolean) = WindowManager.LayoutParams(
        width, height,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        // Screen coordinates from the very top-left; touches outside reach the app underneath.
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            // An open dialog is told about touches outside it, so it can step aside (SPEC-v2.1.md 9.2).
            (if (focusable) WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE),
        PixelFormat.TRANSLUCENT,
    ).apply {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    private fun add(view: View, params: WindowManager.LayoutParams): Boolean = try {
        wm.addView(view, params)
        true
    } catch (e: RuntimeException) {
        Log.w(TAG, "overlay could not be shown: ${e.javaClass.simpleName}")
        false
    }

    private fun update(view: View, params: WindowManager.LayoutParams) {
        try {
            wm.updateViewLayout(view, params)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "overlay already gone")
        }
    }

    private fun remove(view: View) {
        try {
            wm.removeView(view)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "overlay already gone")
        }
    }

    private fun px(value: Int) = (value * dp).toInt()

    private companion object {
        const val TAG = "CheckInOverlay"
        const val KEY_EDGE = "blob_edge"
        const val KEY_Y = "blob_y"
        const val BLOB_DP = 64
        const val BLOB_AWAY_DP = 48
        const val TUCK_DP = 10
        const val MARGIN_DP = 12
        const val ABOVE_INPUT_DP = 120
        const val MAX_WIDTH_DP = 280
        const val PEEK_WIDTH_DP = 200
        const val PEEK_PAD_DP = 12
        const val MIN_SIDE_DP = 240
        const val TAIL_DP = 10
        const val PAD_DP = 14
        const val RADIUS_DP = 20
        const val BUTTON_RADIUS_DP = 14
        const val TAP_GUARD_MS = 400L
    }
}
