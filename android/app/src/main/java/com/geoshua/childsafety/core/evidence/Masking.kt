package com.geoshua.childsafety.core.evidence

/** A rectangle in screen pixels: left, top, right (exclusive), bottom (exclusive). */
data class Region(val l: Int, val t: Int, val r: Int, val b: Int) {
    val w get() = r - l
    val h get() = b - t
    fun contains(o: Region) = o.l >= l && o.t >= t && o.r <= r && o.b <= b
    fun toList() = listOf(l, t, r, b)
}

/** What the masking needs from one accessibility node. No Android types, so it runs in unit tests. */
data class MaskNode(
    val bounds: Region,
    val className: String,
    val text: String?,
    val desc: String?,
    val childCount: Int,
)

/**
 * [masked] regions are filled black. When [kept] is non-empty the plan is the fallback:
 * the WHOLE screenshot is black except the kept (text) regions.
 */
data class MaskPlan(val masked: List<Region>, val kept: List<Region>, val policy: String)

/**
 * Which parts of a chat screenshot are blacked out (SPEC-v2.md 7, ported from First10's Masking.kt).
 *
 * Every picture, video and unknown view region is black before the screenshot is encoded or
 * written. There is no nudity model: all media is masked, so no classifier can miss anything.
 *
 * The plan fails closed, in three steps:
 *  1. the tree was read completely and names at least one media region: those regions are black;
 *  2. the tree is incomplete, or names no media region (a custom-drawn chat): everything that is
 *     not a text region is black;
 *  3. there is no text region either: no plan, and the capture is refused.
 */
object Masking {
    const val POLICY_MEDIA = "all-media-masked-at-capture-v1"
    const val POLICY_FALLBACK = "non-text-masked-fallback-v1"
    const val AVATAR_DP = 64

    private const val BLACK = 0xFF000000.toInt()

    private val MEDIA_CLASS = Regex("(Image|Video|Texture|Surface|Media|Photo|Gif|Sticker)", RegexOption.IGNORE_CASE)
    private val MEDIA_DESC = Regex(
        "(photo|foto|video|bild|image|picture|gif|sticker|reel|صورة|فيديو|фото|відео|видео|عکس|ویدیو|resim|fotoğraf)",
        RegexOption.IGNORE_CASE,
    )
    private val CONTROL_CLASS = Regex("(Button|EditText|Switch|CheckBox|SeekBar|ProgressBar)$")

    /**
     * @param treeComplete false when the node tree could not be read to the end (node limit hit,
     *   stale nodes). A media region may then be missing from [nodes], so only step 2 is allowed.
     */
    fun plan(nodes: List<MaskNode>, screenW: Int, screenH: Int, density: Float, treeComplete: Boolean = true): MaskPlan? {
        if (screenW <= 0 || screenH <= 0) return null
        val avatar = (AVATAR_DP * density).toInt()
        val screen = Region(0, 0, screenW, screenH)
        val textNodes = nodes.filter { !it.text.isNullOrBlank() && it.bounds.w > 0 && it.bounds.h > 0 }

        val masked = ArrayList<Region>()
        if (treeComplete) for (n in nodes) {
            val b = clamp(n.bounds, screen) ?: continue
            if (!n.text.isNullOrBlank()) continue
            // Profile pictures stay visible: they help identify the account.
            if (b.w < avatar && b.h < avatar) continue
            val simpleName = n.className.substringAfterLast('.')
            val mediaByClass = MEDIA_CLASS.containsMatchIn(simpleName)
            val mediaByDesc = n.desc?.let { MEDIA_DESC.containsMatchIn(it) } == true
            // An unknown view: a leaf that says nothing about itself and is not a plain control.
            val blankLeaf = n.childCount == 0 && n.desc.isNullOrBlank() &&
                !CONTROL_CLASS.containsMatchIn(simpleName) && b.w >= avatar && b.h >= avatar
            if (!(mediaByClass || mediaByDesc || blankLeaf)) continue
            // A chat wallpaper is a huge image with the messages on top. Masking it would hide the text.
            val isBackground = b.w.toLong() * b.h > 0.6 * screenW * screenH &&
                textNodes.count { b.contains(it.bounds) } >= 3
            if (isBackground) continue
            masked.add(b)
        }
        if (masked.isNotEmpty()) return MaskPlan(masked, emptyList(), POLICY_MEDIA)

        // Fallback: keep only the text regions, black out the rest.
        val pad = (4 * density).toInt()
        val kept = textNodes
            .mapNotNull { clamp(Region(it.bounds.l - pad, it.bounds.t - pad, it.bounds.r + pad, it.bounds.b + pad), screen) }
            // A "text" node that covers half the screen is a container, not a line of text.
            .filter { it.w.toLong() * it.h < 0.5 * screenW * screenH }
        if (kept.isEmpty()) return null
        return MaskPlan(listOf(screen), kept, POLICY_FALLBACK)
    }

    /** Applies [plan] to ARGB [pixels] (row-major, [w] x [h]) in place. Only ever turns pixels black. */
    fun apply(pixels: IntArray, w: Int, h: Int, plan: MaskPlan) {
        if (plan.kept.isNotEmpty()) {
            val keep = BooleanArray(w * h)
            for (k in plan.kept) fill(k, w, h) { keep[it] = true }
            for (i in pixels.indices) if (!keep[i]) pixels[i] = BLACK
        } else {
            for (m in plan.masked) fill(m, w, h) { pixels[it] = BLACK }
        }
    }

    private inline fun fill(b: Region, w: Int, h: Int, action: (Int) -> Unit) {
        for (y in maxOf(0, b.t) until minOf(h, b.b)) {
            val row = y * w
            for (x in maxOf(0, b.l) until minOf(w, b.r)) action(row + x)
        }
    }

    private fun clamp(b: Region, screen: Region): Region? {
        val c = Region(maxOf(b.l, 0), maxOf(b.t, 0), minOf(b.r, screen.r), minOf(b.b, screen.b))
        return if (c.w > 0 && c.h > 0) c else null
    }
}
