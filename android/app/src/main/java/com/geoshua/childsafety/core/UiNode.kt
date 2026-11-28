package com.geoshua.childsafety.core

data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/** A snapshot of one accessibility node as plain values, so screen parsing runs without Android. */
data class UiNode(
    val text: String? = null,
    val viewId: String? = null,
    val className: String? = null,
    val bounds: Box,
    val editable: Boolean = false,
    /** Content description. Recorded for diagnostics; not read as message text. */
    val description: String? = null,
    val children: List<UiNode> = emptyList(),
) {
    fun flatten(): List<UiNode> {
        val out = ArrayList<UiNode>()
        fun walk(node: UiNode) {
            out.add(node)
            node.children.forEach(::walk)
        }
        walk(this)
        return out
    }
}
