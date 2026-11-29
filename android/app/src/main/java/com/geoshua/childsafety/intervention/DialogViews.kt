package com.geoshua.childsafety.intervention

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.ScrollView
import com.geoshua.childsafety.core.design.Palette
import com.geoshua.childsafety.core.intervene.TailSide

/**
 * The dialog's background: a rounded sheet with a small tail that touches the blob. The tail is
 * the product's signature (SPEC-v2.md 3.1): help visibly comes from the buddy, wherever the
 * child has moved it.
 *
 * [tailAt] is the tail tip's position along its edge, in pixels from the top (LEFT/RIGHT tail)
 * or from the left (TOP/BOTTOM tail) of the drawable; negative counts from the far end.
 */
class TailBubbleDrawable(
    palette: Palette,
    private val radius: Float,
    private val tail: Float,
    private val side: TailSide,
    private val tailAt: Float,
) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.sheet } // white in the light scheme
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = palette.rule
    }
    private val path = Path()

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        val b = RectF(bounds)
        val half = stroke.strokeWidth / 2
        b.inset(half, half)
        when (side) {
            TailSide.LEFT -> b.left += tail
            TailSide.RIGHT -> b.right -= tail
            TailSide.TOP -> b.top += tail
            TailSide.BOTTOM -> b.bottom -= tail
        }
        val along = if (side == TailSide.LEFT || side == TailSide.RIGHT) b.height() else b.width()
        val start = if (side == TailSide.LEFT || side == TailSide.RIGHT) b.top else b.left
        val raw = if (tailAt >= 0) tailAt else bounds.run { if (side == TailSide.LEFT || side == TailSide.RIGHT) height() else width() } + tailAt
        // Keep the tail on the straight part of the edge.
        val at = raw.coerceIn(start + radius + tail, start + along - radius - tail)

        path.reset()
        path.addRoundRect(b, radius, radius, Path.Direction.CW)
        val t = Path()
        when (side) {
            TailSide.RIGHT -> { t.moveTo(b.right - 1, at - tail); t.lineTo(b.right + tail, at); t.lineTo(b.right - 1, at + tail) }
            TailSide.LEFT -> { t.moveTo(b.left + 1, at - tail); t.lineTo(b.left - tail, at); t.lineTo(b.left + 1, at + tail) }
            TailSide.BOTTOM -> { t.moveTo(at - tail, b.bottom - 1); t.lineTo(at, b.bottom + tail); t.lineTo(at + tail, b.bottom - 1) }
            TailSide.TOP -> { t.moveTo(at - tail, b.top + 1); t.lineTo(at, b.top - tail); t.lineTo(at + tail, b.top + 1) }
        }
        t.close()
        path.op(t, Path.Op.UNION)
    }

    override fun draw(canvas: Canvas) {
        canvas.drawPath(path, fill)
        canvas.drawPath(path, stroke)
    }

    override fun setAlpha(alpha: Int) { fill.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { fill.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Progress as a row of dots, no numbers: done and current are filled, the rest are rings. */
class DotsView(context: Context, private val count: Int, private val index: Int, palette: Palette) : View(context) {
    private val dp = resources.displayMetrics.density
    private val current = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }
    private val done = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.ink3 }
    private val todo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * dp
        color = palette.ink3
    }
    private val r = 4 * dp
    private val gap = 8 * dp

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = (count * 2 * r + (count - 1).coerceAtLeast(0) * gap + 2 * dp).toInt()
        setMeasuredDimension(w, (2 * r + 2 * dp).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val cy = height / 2f
        for (i in 0 until count) {
            val cx = dp + r + i * (2 * r + gap)
            when {
                i == index -> canvas.drawCircle(cx, cy, r, current)
                i < index -> canvas.drawCircle(cx, cy, r, done)
                else -> canvas.drawCircle(cx, cy, r - todo.strokeWidth / 2, todo)
            }
        }
    }
}

/** A scroll view that grows with its content up to [maxHeight]; longer text scrolls inside. */
class MaxHeightScrollView(context: Context, var maxHeight: Int) : ScrollView(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST))
    }
}
