package com.geoshua.childsafety.intervention

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The assistant: a soft, breathing shape (SPEC-app.md 3.5). Calm colours and slow motion only;
 * no red, no warning icons. Motion stops when the system turns animations off.
 *
 * Drawn with a plain Canvas instead of Compose: the app has no Compose dependency yet, and a
 * View needs no lifecycle owner inside the accessibility overlay.
 */
class BlobView(context: Context) : View(context) {

    enum class Mood(val color: Int, val breathMillis: Long, val wobble: Float, val lean: Float) {
        /** Slow breathing. */
        IDLE(0xFF7FC4B8.toInt(), 4_000, 0.04f, 0f),
        /** Leans in; used while peeking. */
        CURIOUS(0xFF8CC9BC.toInt(), 3_000, 0.06f, -0.06f),
        /** Steady, during questions. */
        LISTENING(0xFFA99BD6.toInt(), 5_000, 0.03f, 0f),
        /** Warm, at the outcome. */
        CARING(0xFFF2B58E.toInt(), 4_500, 0.035f, 0f),
    }

    var mood: Mood = Mood.IDLE
        set(value) {
            field = value
            body.color = value.color
            invalidate()
        }

    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mood.color }
    private val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2E3A40.toInt() }
    private val path = Path()
    private val start = SystemClock.uptimeMillis()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val animate = ValueAnimator.areAnimatorsEnabled()
        val t = if (animate) (SystemClock.uptimeMillis() - start).toFloat() else 0f
        val m = mood
        val breath = 1f + 0.04f * sin(2 * PI * t / m.breathMillis).toFloat()
        val phase = (2 * PI * t / (m.breathMillis * 1.7)).toFloat()

        val cx = width / 2f + m.lean * width
        val cy = height / 2f
        val r = min(width, height) * 0.40f * breath
        path.reset()
        val steps = 72
        for (i in 0..steps) {
            val a = (2 * PI * i / steps).toFloat()
            val k = 1f + m.wobble * sin(3 * a + phase) + m.wobble * 0.6f * sin(5 * a - phase)
            val x = cx + r * k * cos(a)
            val y = cy + r * k * sin(a)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, body)

        // Two small eyes, looking slightly towards the lean.
        val eyeR = r * 0.08f
        val eyeY = cy - r * 0.12f
        val look = m.lean * width * 0.5f
        canvas.drawCircle(cx - r * 0.28f + look, eyeY, eyeR, eye)
        canvas.drawCircle(cx + r * 0.28f + look, eyeY, eyeR, eye)

        if (animate && isAttachedToWindow) postInvalidateOnAnimation()
    }
}
