package com.geoshua.childsafety.evidence

import android.graphics.Bitmap
import com.geoshua.childsafety.core.evidence.MaskPlan
import com.geoshua.childsafety.core.evidence.Masking
import java.io.ByteArrayOutputStream

/**
 * An encoded screenshot that is known to be masked.
 *
 * The constructor is private and [from] masks before it encodes, so an instance cannot hold
 * unmasked pixels. [CaseRepo] only accepts this type: the compiler, not a code review, keeps
 * unmasked screenshots out of storage.
 */
class MaskedPng private constructor(val bytes: ByteArray, val plan: MaskPlan) {
    companion object {
        /**
         * Blacks out [plan] in [bitmap] itself (it must be mutable), then encodes it. After this
         * call the bitmap no longer holds the masked-out pixels either. The caller recycles it.
         */
        fun from(bitmap: Bitmap, plan: MaskPlan): MaskedPng {
            val w = bitmap.width
            val h = bitmap.height
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            Masking.apply(pixels, w, h, plan)
            bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
            pixels.fill(0)
            val out = ByteArrayOutputStream()
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "PNG encoding failed" }
            return MaskedPng(out.toByteArray(), plan)
        }
    }
}
