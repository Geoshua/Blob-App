package com.geoshua.childsafety.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.geoshua.childsafety.R
import com.geoshua.childsafety.core.design.BlobMood
import com.geoshua.childsafety.core.design.Palette
import com.geoshua.childsafety.intervention.BlobView
import com.geoshua.childsafety.intervention.Design

/**
 * The blob as guide of the report page (SPEC-v2.1.md 3): an ordinary view inside the activity,
 * not an overlay, so it needs no accessibility service. It has the same look as on the chat
 * screen: the pastel blob, and a white speech sheet whose tail touches the blob.
 *
 * The activity places it directly above the card it is talking about. Tapping the blob puts the
 * speech sheet away or brings it back, as on the chat screen.
 */
internal class EvidenceReportGuideView(context: Context, private val views: EvidenceReportViews) : LinearLayout(context) {

    var onNext: () -> Unit = {}
    var onBack: () -> Unit = {}

    private val blob = BlobView(context)
    private val line: TextView = views.body("")
    private val back: Button = views.button(context.getString(R.string.evidence_report_back))
    private val next: Button = views.button(context.getString(R.string.evidence_report_next))
    private val sheet = LinearLayout(context)
    private var mood = BlobMood.LISTENING

    init {
        orientation = HORIZONTAL
        gravity = Gravity.TOP
        val blobSize = views.dp(BLOB_DP)
        val tail = views.dp(TAIL_DP)

        blob.contentDescription = context.getString(R.string.evidence_report_blob_description)
        blob.isClickable = true
        blob.isFocusable = true
        blob.setOnClickListener { blob.squeeze(); setPutAway(sheet.visibility == View.VISIBLE) }
        addView(blob, LayoutParams(blobSize, blobSize))

        val rtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        sheet.orientation = VERTICAL
        // The tail points at the middle of the blob, on whichever side the blob is.
        sheet.background = SpeechSheetDrawable(views.palette, views.dp(24).toFloat(), tail.toFloat(), tailOnLeft = !rtl, tailAt = blobSize / 2f)
        val pad = views.dp(20)
        sheet.setPaddingRelative(pad + tail, pad, pad, pad)
        // TalkBack reads the new line when the stop changes.
        line.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        sheet.addView(line)

        val buttons = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.END }
        buttons.addView(back, LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        buttons.addView(next, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = views.dp(8) })
        sheet.addView(buttons, views.spaced(top = 16))
        addView(sheet, LayoutParams(0, WRAP_CONTENT, 1f))

        back.setOnClickListener { onBack() }
        next.setOnClickListener { onNext() }
        blob.setMood(mood, animate = false)
    }

    /**
     * @param nextIsPrimary the accent goes to Next only while the card has no primary action of its own.
     */
    fun show(text: CharSequence, mood: BlobMood, canGoBack: Boolean, canGoNext: Boolean, nextIsPrimary: Boolean) {
        this.mood = mood
        line.text = text
        back.visibility = if (canGoBack) View.VISIBLE else View.GONE
        next.visibility = if (canGoNext) View.VISIBLE else View.GONE
        views.setPrimary(next, nextIsPrimary)
        setPutAway(false)
        if (Design.motion()) {
            sheet.alpha = 0f
            sheet.animate().alpha(1f).setDuration(250).setInterpolator(Design.EASE).start()
        }
    }

    private fun setPutAway(away: Boolean) {
        sheet.visibility = if (away) View.INVISIBLE else View.VISIBLE
        blob.setMood(if (away) BlobMood.RESTING else mood)
    }

    private companion object {
        const val BLOB_DP = 56
        const val TAIL_DP = 8
    }
}

/** A rounded white sheet with a small tail on one side, the product's signature (SPEC-v2.md 3.1). */
private class SpeechSheetDrawable(
    palette: Palette,
    private val radius: Float,
    private val tail: Float,
    private val tailOnLeft: Boolean,
    private val tailAt: Float,
) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.sheet }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = palette.rule
    }
    private val path = Path()

    override fun onBoundsChange(bounds: Rect) {
        val b = RectF(bounds)
        b.inset(stroke.strokeWidth / 2, stroke.strokeWidth / 2)
        if (tailOnLeft) b.left += tail else b.right -= tail
        // Keep the tail on the straight part of the edge.
        val at = tailAt.coerceIn(b.top + radius, maxOf(b.top + radius, b.bottom - radius))
        path.reset()
        path.addRoundRect(b, radius, radius, Path.Direction.CW)
        val t = Path()
        if (tailOnLeft) {
            t.moveTo(b.left + 1, at - tail); t.lineTo(b.left - tail, at); t.lineTo(b.left + 1, at + tail)
        } else {
            t.moveTo(b.right - 1, at - tail); t.lineTo(b.right + tail, at); t.lineTo(b.right - 1, at + tail)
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
