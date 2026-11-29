package com.geoshua.childsafety.intervention

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import com.geoshua.childsafety.core.design.BlobMood
import com.geoshua.childsafety.core.design.Poof

/**
 * Draws the blob's goodbye (SPEC-v2.1.md 9.3): a small swell, a pop, and soft sparks in the
 * blob's own pastel colours flying outward. Runs once, then calls back to be removed. The view
 * is [Poof.ROOM] blob sizes wide with the blob's place at its centre; it takes no touches.
 */
class PoofView(context: Context, private val mood: BlobMood) : View(context) {
    private val dp = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = BlobMood.OUTLINE
    }
    private val colours = BlobMood.entries.map { it.fill }
    private var progress = 0f
    private var run: ValueAnimator? = null

    fun play(onEnd: () -> Unit) {
        run = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Poof.DURATION_MS
            interpolator = null
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = onEnd()
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        // The blob's radius: the view is ROOM blob sizes wide, and the blob drew itself a little inside its own window.
        val r = width / (2f * Poof.ROOM) * 0.8f
        val p = progress

        val ring = Poof.ringAlpha(p)
        if (ring > 0f) {
            line.strokeWidth = 1.5f * dp
            line.alpha = (255 * ring).toInt()
            canvas.drawCircle(cx, cy, r * Poof.ringRadius(p), line)
        }

        val scale = Poof.bodyScale(p)
        if (scale > 0f) {
            fill.color = mood.fill
            fill.alpha = (255 * Poof.bodyAlpha(p)).toInt()
            line.strokeWidth = 2 * dp
            line.alpha = fill.alpha
            canvas.drawCircle(cx, cy, r * scale, fill)
            canvas.drawCircle(cx, cy, r * scale, line)
        }

        for (i in 0 until Poof.SPARKS) {
            val s = Poof.spark(i, p)
            if (s.alpha <= 0f || s.radius <= 0f) continue
            fill.color = colours[i % colours.size]
            fill.alpha = (255 * s.alpha).toInt()
            line.strokeWidth = 1 * dp
            line.alpha = (200 * s.alpha).toInt()
            val x = cx + r * s.dx
            val y = cy + r * s.dy
            canvas.drawCircle(x, y, r * s.radius, fill)
            canvas.drawCircle(x, y, r * s.radius, line)
        }
    }

    override fun onDetachedFromWindow() {
        run?.removeAllListeners()
        run?.cancel()
        super.onDetachedFromWindow()
    }
}
