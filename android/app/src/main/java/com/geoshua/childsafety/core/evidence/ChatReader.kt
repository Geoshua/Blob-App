package com.geoshua.childsafety.core.evidence

/** The chat's title and the message lines on screen, as they go into a log entry. */
data class VisibleChat(val title: String, val messages: List<VisibleMessage>)

/**
 * Reads the visible chat out of the same node list the masking uses (ported from First10's
 * EvidenceService.readChat). It is a best guess for the report; the masked screenshot is the
 * evidence. Sender by bubble position: centre left of the middle is the other person.
 */
object ChatReader {
    const val OTHER = "OTHER"
    const val SELF = "SELF"

    private val TIME = Regex("\\d{1,2}[:.]\\d{2}( ?[ap]\\.?m\\.?)?", RegexOption.IGNORE_CASE)

    fun read(nodes: List<MaskNode>, screenW: Int, screenH: Int): VisibleChat {
        // The message field is the child's unsent draft, not part of the chat.
        val texts = nodes.filter { !it.text.isNullOrBlank() && !it.className.endsWith("EditText") }
        val top = (screenH * 0.13).toInt()
        val bottom = (screenH * 0.92).toInt()
        val title = texts.filter { it.bounds.t < top && !TIME.matches(it.text!!.trim()) }
            .minByOrNull { it.bounds.t * 10_000 + it.bounds.l }?.text?.trim().orEmpty()
        val messages = ArrayList<VisibleMessage>()
        for (n in texts.filter { it.bounds.t >= top && it.bounds.b <= bottom }.sortedBy { it.bounds.t }) {
            val text = n.text!!.trim()
            if (TIME.matches(text)) {
                messages.lastOrNull()?.takeIf { it.shownTime == null }
                    ?.let { messages[messages.lastIndex] = it.copy(shownTime = text) }
                continue
            }
            val sender = if ((n.bounds.l + n.bounds.r) / 2 < screenW / 2) OTHER else SELF
            messages.add(VisibleMessage(sender, text, null))
        }
        return VisibleChat(title, messages)
    }
}
