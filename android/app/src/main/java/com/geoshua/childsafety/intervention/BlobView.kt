package com.geoshua.childsafety.intervention

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import com.geoshua.childsafety.core.design.BlobMood
import com.geoshua.childsafety.core.design.BlobMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The assistant: a soft pastel shape with an ink outline and two eyes (SPEC-v2.md 3.2).
 *
 * It is alive (SPEC-v2.1.md 8). The body is the first edition's: two slow waves travel around
 * its edge in opposite directions, so the shape keeps flowing, and it breathes; each mood has
 * its own pace. The eyes follow First10's v2 proposal: it blinks, and its eyes show its mood.
 * Curious: it leans and looks towards the chat.
 * Listening and resting: open eyes that blink. Caring: closed, happy eyes. On top of that come
 * the one-off moves: appearing ([pop]), being tapped ([squeeze]) and the guided breaths of the
 * first guide step ([breathe]).
 *
 * Everything idle is slow and small on purpose: it should read as calm, not as an alert. With
 * system animations off the blob is a single still frame in its mood.
 */
class BlobView(context: Context) : View(context) {

    var mood: BlobMood = BlobMood.CURIOUS
        private set

    /**
     * Where the thing the blob looks at is: -1 to its left, 1 to its right. The overlay sets it
     * so a curious blob at the screen's right edge looks into the screen.
     */
    var lookTowards: Float = 1f
        set(value) {
            field = value
            invalidate()
        }

    private val dp = resources.displayMetrics.density
    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mood.fill }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * dp
        strokeJoin = Paint.Join.ROUND
        color = BlobMood.OUTLINE
    }
    private val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BlobMood.OUTLINE }
    private val smile = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * dp
        strokeCap = Paint.Cap.ROUND
        color = BlobMood.OUTLINE
    }
    private val path = Path()
    private val oval = RectF()

    // The motion is counted in breaths and wave turns, not in time, so a mood with another pace
    // carries on from where the last one was instead of jumping.
    private var breaths = 0f
    private var turns = 0f
    private var lastFrame = 0L

    /** Height of the edge waves right now; glides to the new mood's value when the mood changes. */
    private var wobble = BlobMotion.body(mood).wobble

    private var fade: ValueAnimator? = null
    private var breathing: ValueAnimator? = null
    private var alive: ValueAnimator? = null
    private var startedAt = SystemClock.uptimeMillis()

    /** The mood whose eyes are drawn; follows [mood] half-way through a mood change. */
    private var eyesOf: BlobMood = mood

    /** 1 normally; dips to 0 and back during a mood change, so the eyes close, change and open. */
    private var moodEyes = 1f

    /** Extra scale of a guided breath; 1 outside the "slow breath" step. */
    private var guided = 1f

    fun setMood(next: BlobMood, animate: Boolean = true) {
        if (next == mood) return
        val from = body.color
        mood = next
        fade?.cancel()
        val wobbleFrom = wobble
        val wobbleTo = BlobMotion.body(next).wobble
        if (!animate || !Design.motion()) {
            body.color = next.fill
            eyesOf = next
            moodEyes = 1f
            wobble = wobbleTo
            invalidate()
            return
        }
        val colours = ArgbEvaluator()
        fade = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = BlobMotion.MOOD_MS
            interpolator = Design.EASE
            addUpdateListener {
                val p = it.animatedValue as Float
                body.color = colours.evaluate(p, from, next.fill) as Int
                wobble = wobbleFrom + (wobbleTo - wobbleFrom) * p
                if (p >= 0.5f) eyesOf = next
                moodEyes = abs(1f - 2f * p)
                invalidate()
            }
            start()
        }
    }

    /** Appearing: grows from small with a little overshoot. Once. */
    fun pop() {
        if (!Design.motion()) return
        scaleX = 0.4f; scaleY = 0.4f; alpha = 0f
        animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(400).setInterpolator(Design.PLAY).start()
    }

    /** Touch feedback: a 4 % squeeze and release. Once. */
    fun squeeze() {
        if (!Design.motion()) return
        animate().scaleX(0.96f).scaleY(0.96f).setDuration(120).setInterpolator(Design.EASE).withEndAction {
            animate().scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(Design.PLAY).start()
        }.start()
    }

    /** The "slow breath" step: [times] deep, slow breaths to breathe along with, then the normal quiet breathing again. */
    fun breathe(times: Int = 3) {
        stopBreathing()
        if (!Design.motion()) return
        breathing = ValueAnimator.ofFloat(0f, times.toFloat()).apply {
            duration = times * GUIDED_BREATH_MS
            interpolator = null // linear in time; the sine below shapes each breath
            addUpdateListener {
                val phase = (it.animatedValue as Float) % 1f
                guided = 1f + 0.08f * sin(PI * phase).toFloat()
                invalidate()
            }
            start()
        }
    }

    fun stopBreathing() {
        breathing?.cancel()
        breathing = null
        guided = 1f
        invalidate()
    }

    // --- being alive ---------------------------------------------------------------------------

    /** Runs only while the blob can be seen and the system allows animations. */
    private fun syncAlive() {
        val wanted = isAttachedToWindow && isShown && Design.motion()
        if (wanted && alive == null) {
            alive = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1_000
                repeatCount = ValueAnimator.INFINITE
                interpolator = null
                addUpdateListener { invalidate() }
                start()
            }
        } else if (!wanted && alive != null) {
            alive?.cancel()
            alive = null
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startedAt = SystemClock.uptimeMillis()
        lastFrame = 0L
        syncAlive()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        syncAlive()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        syncAlive()
    }

    override fun onDetachedFromWindow() {
        fade?.cancel()
        breathing?.cancel()
        alive?.cancel()
        alive = null
        super.onDetachedFromWindow()
    }

    // --- drawing -------------------------------------------------------------------------------

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        // Not animating: the still frame (no breath, the pebble at rest, open eyes).
        val running = alive != null
        val t = if (running) now - startedAt else 0L
        if (running) {
            // A long gap (the view was hidden) is not played back as one big jump.
            val dt = if (lastFrame == 0L) 0L else (now - lastFrame).coerceAtMost(100L)
            val pace = BlobMotion.body(mood).breathMs
            breaths = (breaths + dt.toFloat() / pace) % 1_000f
            turns = (turns + dt.toFloat() / (pace * BlobMotion.WAVE_BREATHS)) % 1_000f
            lastFrame = now
        } else {
            breaths = 0f
            turns = 0f
            lastFrame = 0L
        }
        val cx = width / 2f
        val cy = height / 2f
        // Spare room so the liveliest mood at its deepest guided breath is not cut off by the blob's own window.
        val r = (min(width, height) / 2f - outline.strokeWidth) * ROOM
        val curious = eyesOf == BlobMood.CURIOUS
        val look = if (lookTowards < 0f) -1f else 1f

        canvas.save()
        val scale = BlobMotion.breath(breaths) * guided
        canvas.scale(scale, scale, cx, cy)
        // Curious: a slight lean towards what it looks at.
        if (curious) canvas.rotate(BlobMotion.TILT_DEGREES * look * moodEyes, cx, cy)

        path.reset()
        for (i in 0..STEPS) {
            val a = (2 * PI * i / STEPS).toFloat()
            val k = r * BlobMotion.edge(a, turns, wobble)
            val x = cx + k * cos(a)
            val y = cy + k * sin(a)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, body)
        canvas.drawPath(path, outline)

        val shift = if (curious) BlobMotion.LOOK_SHIFT * r * look * moodEyes else 0f
        val eyeY = cy - r * 0.10f
        val leftX = cx - r * 0.28f + shift
        val rightX = cx + r * 0.28f + shift
        if (eyesOf == BlobMood.CARING) {
            // Closed, happy eyes: two small arcs, open at the top.
            val w = r * 0.13f * moodEyes.coerceAtLeast(0.2f)
            for (x in floatArrayOf(leftX, rightX)) {
                oval.set(x - w, eyeY - w, x + w, eyeY + w * 0.9f)
                canvas.drawArc(oval, 20f, 140f, false, smile)
            }
        } else {
            val eyeR = r * 0.085f
            val open = BlobMotion.eyeOpen(t) * moodEyes
            val h = (eyeR * open).coerceAtLeast(eyeR * BlobMotion.BLINK_CLOSED)
            for (x in floatArrayOf(leftX, rightX)) {
                oval.set(x - eyeR, eyeY - h, x + eyeR, eyeY + h)
                canvas.drawOval(oval, eye)
            }
        }
        canvas.restore()
    }

    private companion object {
        const val GUIDED_BREATH_MS = 8_000L
        const val STEPS = 72

        /** Share of the view's half-size the resting radius takes; BlobMotionTest checks the rest fits. */
        const val ROOM = 0.78f
    }
}
