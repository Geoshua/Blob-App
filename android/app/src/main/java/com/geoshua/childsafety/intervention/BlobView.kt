package com.geoshua.childsafety.intervention

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import com.geoshua.childsafety.core.design.BlobMood
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The assistant: a soft pastel shape with an ink outline and two eyes (SPEC-v2.md 3.2, 3.6).
 *
 * It is still at rest. It moves only in answer to something: appearing ([pop]), being tapped
 * ([squeeze]), a mood change, and the guided breaths of the first guide step ([breathe]).
 * Nothing loops. With system animations off, every motion is instant.
 */
class BlobView(context: Context) : View(context) {

    var mood: BlobMood = BlobMood.CURIOUS
        private set

    private val dp = resources.displayMetrics.density
    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mood.fill }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * dp
        strokeJoin = Paint.Join.ROUND
        color = BlobMood.OUTLINE
    }
    private val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BlobMood.OUTLINE }
    private val path = Path()
    private var fade: ValueAnimator? = null
    private var breathing: ValueAnimator? = null

    fun setMood(next: BlobMood, animate: Boolean = true) {
        if (next == mood) return
        val from = body.color
        mood = next
        fade?.cancel()
        if (!animate || !Design.motion()) {
            body.color = next.fill
            invalidate()
            return
        }
        fade = ValueAnimator.ofObject(ArgbEvaluator(), from, next.fill).apply {
            duration = 300
            interpolator = Design.EASE
            addUpdateListener { body.color = it.animatedValue as Int; invalidate() }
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

    /** The "slow breath" step: [times] slow breaths, then still again. */
    fun breathe(times: Int = 3) {
        stopBreathing()
        if (!Design.motion()) return
        breathing = ValueAnimator.ofFloat(0f, times.toFloat()).apply {
            duration = times * BREATH_MS
            interpolator = null // linear in time; the sine below shapes each breath
            addUpdateListener {
                val phase = (it.animatedValue as Float) % 1f
                val s = 1f + 0.08f * sin(PI * phase).toFloat()
                scaleX = s; scaleY = s
            }
            start()
        }
    }

    fun stopBreathing() {
        breathing?.cancel()
        breathing = null
        scaleX = 1f; scaleY = 1f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        // 10 % spare so the breath (scale 1.08) is not cut off by the blob's own window.
        val r = (min(width, height) / 2f - outline.strokeWidth) * 0.9f
        // A fixed, slightly uneven pebble: the same shape every time.
        path.reset()
        val steps = 72
        for (i in 0..steps) {
            val a = (2 * PI * i / steps).toFloat()
            val k = 0.93f + 0.045f * sin(3 * a + 0.6f) + 0.025f * sin(5 * a - 1.1f)
            val x = cx + r * k * cos(a)
            val y = cy + r * k * sin(a)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, body)
        canvas.drawPath(path, outline)

        val eyeR = r * 0.085f
        val eyeY = cy - r * 0.10f
        canvas.drawCircle(cx - r * 0.28f, eyeY, eyeR, eye)
        canvas.drawCircle(cx + r * 0.28f, eyeY, eyeR, eye)
    }

    override fun onDetachedFromWindow() {
        fade?.cancel()
        breathing?.cancel()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val BREATH_MS = 8_000L
    }
}
