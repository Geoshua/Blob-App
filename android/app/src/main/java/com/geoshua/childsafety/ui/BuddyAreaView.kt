package com.geoshua.childsafety.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.geoshua.childsafety.core.design.BlobMood
import com.geoshua.childsafety.core.design.Palette
import com.geoshua.childsafety.intervention.BlobView
import com.geoshua.childsafety.intervention.Design
import kotlin.math.hypot

/**
 * The buddy's place at the top of the home screen (SPEC-v2.1.md 9.1). One view for both states,
 * so the blob is one and the same blob throughout: it never restarts, it only changes its mood.
 *
 * - **Waiting:** a tinted panel with the blob and what it says.
 * - **Talking:** the panel has turned white and grown to hold the conversation.
 *
 * Going from waiting to talking, white spreads as a circle from the middle of the panel until
 * it covers it, while the panel grows; going back, the white shrinks into the middle again.
 * Inside a conversation, one screen slides out and the next slides in, and the panel glides to
 * its new height. Every one of these is slow at both ends (ease in, ease out). With system
 * animations off, each change is instant.
 *
 * This view only moves things. What is shown is built by the screen that owns it.
 */
class BuddyAreaView(context: Context, private val palette: Palette) : FrameLayout(context) {

    private val dp = resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()

    /** The one blob. */
    val blob = BlobView(context).apply {
        setMood(BlobMood.RESTING, animate = false)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** True while the conversation is shown (or opening). */
    var open = false
        private set

    /** How far the white has spread from the middle: 0 the tinted panel, 1 all white. */
    private var spread = 0f
    private val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.sheet }
    private val border = GradientDrawable().apply {
        setColor(Color.TRANSPARENT)
        setStroke(px(1).coerceAtLeast(1), palette.rule)
        cornerRadius = RADIUS_DP * dp
        alpha = 0
    }
    private val slot = FrameLayout(context)
    private val holder = FrameLayout(context)
    private var slotView: View? = null
    private var content: View? = null
    private var run: ValueAnimator? = null

    init {
        background = GradientDrawable().apply { setColor(palette.tint(BlobMood.RESTING)); cornerRadius = RADIUS_DP * dp }
        foreground = border
        // The spreading white, and anything else that does not fit yet, stays inside the rounded panel.
        clipToOutline = true
        // The white is painted by the panel itself, between its tint and its content. (A child
        // view stretched over the panel would make a wrap-content panel as tall as the screen.)
        setWillNotDraw(false)
        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR // the bubble's tail is drawn on the left, towards the blob
            addView(blob, LinearLayout.LayoutParams(px(BLOB_DP), px(BLOB_DP)))
            addView(slot, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(12), px(12), px(12), px(16))
            addView(top)
            addView(holder)
        }
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    /** Waiting: the blob and [bubble], what it says. */
    fun showFolded(bubble: View, animate: Boolean) {
        settle()
        blob.stopBreathing()
        blob.setMood(BlobMood.RESTING, animate)
        val wasOpen = open
        open = false
        if (!wasOpen || !animate || !Design.motion() || width <= 0) {
            setSlot(bubble)
            holder.removeAllViews()
            content = null
            progress(0f)
            return
        }
        val oldHeader = slotView
        val oldContent = content
        val from = height
        slot.addView(bubble)
        slotView = bubble
        content = null
        bubble.alpha = 0f
        oldHeader?.visibility = View.GONE
        oldContent?.visibility = View.GONE
        val to = wrappedHeight()
        oldHeader?.visibility = View.VISIBLE
        oldContent?.visibility = View.VISIBLE
        animate(from, to, OPEN_MS, onStep = { t ->
            progress(1f - t)
            bubble.alpha = t
            oldHeader?.alpha = 1f - t
            // The conversation is gone before the white has shrunk away.
            oldContent?.alpha = (1f - t * 2f).coerceAtLeast(0f)
        })
    }

    /**
     * Talking: [header] beside the blob (progress, "Not now") and [screen] below. If the panel
     * was waiting, it opens; if it was already talking, [screen] replaces the one before it.
     * [forward] false: the child went a screen back, so things slide the other way.
     */
    fun showOpen(header: View, screen: View, mood: BlobMood, forward: Boolean, animate: Boolean) {
        settle()
        blob.setMood(mood, animate)
        val moving = animate && Design.motion() && width > 0
        if (!open) {
            open = true
            if (!moving) {
                setSlot(header)
                setContent(screen)
                progress(1f)
                return
            }
            val bubble = slotView
            val from = height
            slot.addView(header)
            slotView = header
            header.alpha = 0f
            setContent(screen)
            screen.alpha = 0f
            bubble?.visibility = View.GONE
            val to = wrappedHeight()
            bubble?.visibility = View.VISIBLE
            animate(from, to, OPEN_MS, onStep = { t ->
                progress(t)
                bubble?.alpha = 1f - t
                header.alpha = t
                // The conversation appears once the white has spread under it.
                screen.alpha = ((t - 0.35f) / 0.65f).coerceIn(0f, 1f)
            })
            return
        }

        setSlot(header)
        val old = content
        if (!moving || old == null) {
            setContent(screen)
            return
        }
        // One screen slides out, the next slides in from the other side (mirrored in right-to-left languages).
        val rtl = layoutDirection == View.LAYOUT_DIRECTION_RTL
        val dir = if (forward != rtl) 1f else -1f
        val shift = SLIDE_DP * dp
        content = screen
        old.animate().alpha(0f).translationX(-dir * shift).setDuration(OUT_MS).setInterpolator(AccelerateDecelerateInterpolator())
            .withEndAction {
                if (content !== screen) return@withEndAction // something newer took over
                val from = height
                holder.removeAllViews()
                holder.addView(screen)
                screen.alpha = 0f
                screen.translationX = dir * shift
                val to = wrappedHeight()
                animate(from, to, IN_MS, onStep = { t ->
                    screen.alpha = t
                    screen.translationX = dir * shift * (1f - t)
                })
            }.start()
    }

    // --- mechanics -----------------------------------------------------------------------------

    private fun progress(p: Float) {
        spread = p
        border.alpha = (255 * p).toInt()
        invalidate()
    }

    /** The white that spreads from the middle. At 1 the circle reaches the corners, whatever shape the panel has at that moment. */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (spread <= 0f) return
        val cx = width / 2f
        val cy = height / 2f
        canvas.drawCircle(cx, cy, hypot(cx, cy) * spread, whitePaint)
    }

    private fun setSlot(view: View) {
        slot.removeAllViews()
        slot.addView(view)
        view.alpha = 1f
        slotView = view
    }

    private fun setContent(view: View) {
        holder.removeAllViews()
        holder.addView(view)
        view.alpha = 1f
        view.translationX = 0f
        content = view
    }

    /** The height this panel wants at its current width, with what is in it now. */
    private fun wrappedHeight(): Int {
        measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        return measuredHeight
    }

    private fun setHeight(h: Int) {
        layoutParams = layoutParams.apply { height = h }
    }

    private fun animate(from: Int, to: Int, millis: Long, onStep: (Float) -> Unit) {
        setHeight(from)
        run = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = millis
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                setHeight((from + (to - from) * t).toInt())
                onStep(t)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (run === animation) settle()
                }
            })
            start()
        }
    }

    /** Ends whatever is moving and leaves the panel exactly in its current state. */
    private fun settle() {
        val running = run
        run = null
        running?.cancel()
        content?.animate()?.cancel()
        for (i in holder.childCount - 1 downTo 0) holder.getChildAt(i).let { v ->
            if (v !== content) {
                v.animate().cancel()
                holder.removeView(v)
            }
        }
        for (i in slot.childCount - 1 downTo 0) slot.getChildAt(i).let { if (it !== slotView) slot.removeView(it) }
        slotView?.alpha = 1f
        content?.let { it.alpha = 1f; it.translationX = 0f }
        if (content != null && content?.parent == null) holder.addView(content)
        progress(if (open) 1f else 0f)
        if (layoutParams != null) setHeight(ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    override fun onDetachedFromWindow() {
        settle()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val RADIUS_DP = 24
        const val BLOB_DP = 72
        const val SLIDE_DP = 24
        const val OPEN_MS = 420L
        const val OUT_MS = 140L
        const val IN_MS = 300L
    }
}
