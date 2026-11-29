package com.geoshua.childsafety.core.intervene

import com.geoshua.childsafety.core.Box
import kotlin.math.min
import kotlin.math.roundToInt

enum class Edge { LEFT, RIGHT }

/** Where the child left the blob: the only thing stored about it. */
data class BlobPos(val edge: Edge, val yFraction: Float)

/** The screen in pixels. [topInset] and [bottomInset] are the status and navigation bars. */
data class Frame(
    val width: Int,
    val height: Int,
    val topInset: Int = 0,
    val bottomInset: Int = 0,
    /** Top of the keyboard if it is open. */
    val keyboardTop: Int? = null,
)

enum class TailSide { LEFT, RIGHT, TOP, BOTTOM }

/**
 * Where the dialog window goes. The tail is drawn inside the dialog's box, on the side that
 * touches the blob.
 *
 * - [growsUp] true: the dialog's bottom is at [anchorY] and it grows upwards; false: its top is
 *   at [anchorY] and it grows downwards.
 * - [tailOffset]: for a LEFT or RIGHT tail, distance from the anchored edge (bottom when it
 *   grows up, top otherwise) to the tail's tip; for a TOP or BOTTOM tail, distance from the
 *   dialog's left edge.
 */
data class DialogPlace(
    val left: Int,
    val width: Int,
    val growsUp: Boolean,
    val anchorY: Int,
    val maxHeight: Int,
    val tailSide: TailSide,
    val tailOffset: Int,
)

/** Pure layout maths of SPEC-v2.md 4.2 and 4.3, so every case can be unit-tested. */
object Placement {

    /**
     * The blob's box. [margin] keeps it off the screen edge and the bars; [tuck] pushes it
     * partly off-screen (put away); [bottomClear] keeps it above the chat's message field
     * while the keyboard is closed.
     */
    fun blob(pos: BlobPos, frame: Frame, size: Int, margin: Int, tuck: Int = 0, bottomClear: Int = 0): Box {
        val top = frame.topInset + margin
        val bottom = bottomLimit(frame, bottomClear) - margin
        val range = (bottom - top - size).coerceAtLeast(0)
        val y = top + (pos.yFraction.coerceIn(0f, 1f) * range).roundToInt()
        val x = when (pos.edge) {
            Edge.LEFT -> margin - tuck
            Edge.RIGHT -> frame.width - size - margin + tuck
        }
        return Box(x, y, x + size, y + size)
    }

    /** The saved position for a blob dropped with its top-left corner at ([left], [top]). */
    fun snap(left: Int, top: Int, frame: Frame, size: Int, margin: Int, bottomClear: Int = 0): BlobPos {
        val edge = if (left + size / 2 < frame.width / 2) Edge.LEFT else Edge.RIGHT
        val min = frame.topInset + margin
        val max = bottomLimit(frame, bottomClear) - margin - size
        val range = (max - min).coerceAtLeast(1)
        return BlobPos(edge, ((top - min).toFloat() / range).coerceIn(0f, 1f))
    }

    /**
     * The dialog for a blob at [blob] on [edge].
     *
     * Beside the blob if at least [minSideWidth] fits there, else across the screen above or
     * below it. Upwards in the lower half of the screen, downwards in the upper half. Never
     * overlaps the blob, the bars or the keyboard.
     */
    fun dialog(blob: Box, edge: Edge, frame: Frame, margin: Int, maxWidth: Int, minSideWidth: Int): DialogPlace {
        val top = frame.topInset + margin
        val bottom = bottomLimit(frame, 0) - margin
        val centreY = (blob.top + blob.bottom) / 2
        val growsUp = centreY > (top + bottom) / 2
        val cap = ((frame.height) * MAX_HEIGHT_FRACTION).roundToInt()

        val sideRoom = when (edge) {
            Edge.RIGHT -> blob.left - margin
            Edge.LEFT -> frame.width - blob.right - margin
        }
        if (sideRoom >= minSideWidth) {
            val width = min(sideRoom, maxWidth)
            val left = if (edge == Edge.RIGHT) blob.left - width else blob.right
            val anchor = if (growsUp) min(blob.bottom, bottom) else blob.top.coerceAtLeast(top)
            val room = if (growsUp) anchor - top else bottom - anchor
            return DialogPlace(
                left = left,
                width = width,
                growsUp = growsUp,
                anchorY = anchor,
                maxHeight = min(room, cap),
                tailSide = if (edge == Edge.RIGHT) TailSide.RIGHT else TailSide.LEFT,
                tailOffset = (blob.bottom - blob.top) / 2,
            )
        }
        val width = min(frame.width - 2 * margin, maxWidth)
        val left = when (edge) {
            Edge.RIGHT -> frame.width - margin - width
            Edge.LEFT -> margin
        }
        val anchor = if (growsUp) blob.top else blob.bottom
        val room = if (growsUp) anchor - top else bottom - anchor
        val centreX = (blob.left + blob.right) / 2
        return DialogPlace(
            left = left,
            width = width,
            growsUp = growsUp,
            anchorY = anchor,
            maxHeight = min(room, cap),
            tailSide = if (growsUp) TailSide.BOTTOM else TailSide.TOP,
            tailOffset = (centreX - left).coerceIn(0, width),
        )
    }

    private fun bottomLimit(frame: Frame, bottomClear: Int): Int {
        val bars = frame.height - frame.bottomInset
        val keyboard = frame.keyboardTop
        // With the keyboard open, the message field sits on top of it: no extra clearance needed.
        return if (keyboard != null && keyboard < bars) keyboard else bars - bottomClear
    }

    const val MAX_HEIGHT_FRACTION = 0.7
}
