package com.geoshua.childsafety.core

data class Bubble(val text: String, val direction: Direction)

data class ChatScreen(val title: String, val bubbles: List<Bubble>)

/**
 * Finds the open conversation in a screen snapshot.
 *
 * Works from geometry, so it needs no per-app knowledge:
 * - a chat screen has a message input field ("composer"); screens without one are skipped,
 *   which keeps chat lists, feeds and settings out;
 * - the conversation title is the first text in the top strip of the screen;
 * - bubbles are the text nodes between the title and the composer;
 * - a bubble hugging the right edge is outgoing, the left edge incoming.
 *
 * [AppHints] can name view ids per app to make title and bubbles exact. Hints are optional and
 * unverified against current app versions; if a hint matches nothing, geometry is used.
 */
class ScreenExtractor(private val hints: Map<AppId, AppHints> = AppHints.DEFAULTS) {

    fun extract(app: AppId, root: UiNode, screenWidth: Int, screenHeight: Int): ChatScreen? {
        if (screenWidth <= 0 || screenHeight <= 0) return null
        val nodes = root.flatten()
        val composer = nodes.filter { it.editable && it.bounds.height > 0 }
            .maxByOrNull { it.bounds.top } ?: return null
        val hint = hints[app]
        val topStrip = (screenHeight * TOP_STRIP).toInt()

        val texts = nodes.filter { !it.editable && !it.text.isNullOrBlank() && it.bounds.width > 0 }

        val titleNode = hint?.titleIds?.let { ids -> texts.firstOrNull { it.hasId(ids) } }
            ?: texts.filter { it.bounds.top < topStrip && it.text!!.trim().length <= MAX_TITLE }
                .minWithOrNull(compareBy({ it.bounds.top }, { it.bounds.left }))
            ?: return null
        val title = TextNorm.normalise(titleNode.text!!)

        val hinted = hint?.messageIds?.let { ids -> texts.filter { it.hasId(ids) } }.orEmpty()
        val candidates = hinted.ifEmpty {
            texts.filter { node ->
                node !== titleNode &&
                    node.bounds.top >= maxOf(titleNode.bounds.bottom, topStrip / 2) &&
                    node.bounds.bottom <= composer.bounds.top &&
                    !isChrome(node.text!!)
            }
        }

        val bubbles = candidates
            .sortedWith(compareBy({ it.bounds.top }, { it.bounds.left }))
            .map { Bubble(TextNorm.normalise(it.text!!), direction(it.bounds, screenWidth)) }
            .filter { it.text.isNotEmpty() }
        return ChatScreen(title, bubbles)
    }

    private fun direction(box: Box, screenWidth: Int): Direction {
        val leftGap = box.left.coerceAtLeast(0)
        val rightGap = (screenWidth - box.right).coerceAtLeast(0)
        return when {
            rightGap < leftGap * SIDE_RATIO -> Direction.OUTGOING
            leftGap < rightGap * SIDE_RATIO -> Direction.INCOMING
            else -> Direction.UNKNOWN // centred or full width: date separators, system notes
        }
    }

    /** Timestamps, day separators and delivery marks that sit between bubbles. */
    private fun isChrome(text: String): Boolean {
        val t = text.trim()
        return CLOCK.matches(t) || DATE.matches(t) || t.lowercase() in CHROME_WORDS
    }

    private fun UiNode.hasId(names: Set<String>): Boolean =
        viewId?.substringAfterLast(":id/")?.let { it in names } == true

    private companion object {
        const val TOP_STRIP = 0.16
        const val MAX_TITLE = 60
        const val SIDE_RATIO = 0.6
        val CLOCK = Regex("^\\d{1,2}[:.]\\d{2}( ?[AaPp][Mm])?$")
        val DATE = Regex("^\\d{1,2}[./]\\d{1,2}[./]\\d{2,4}$")
        val CHROME_WORDS = setOf(
            "today", "yesterday", "heute", "gestern", "seen", "gesehen", "delivered",
            "zugestellt", "sent", "gesendet", "read", "gelesen", "typing…", "online",
        )
    }
}

/** Optional view-id names (the part after ":id/") that identify title and message nodes. */
data class AppHints(val titleIds: Set<String>? = null, val messageIds: Set<String>? = null) {
    companion object {
        // From public reverse-engineering notes, not checked against current app versions.
        // A wrong or outdated id is harmless: no match falls back to geometry.
        val DEFAULTS: Map<AppId, AppHints> = mapOf(
            AppId.WHATSAPP to AppHints(
                titleIds = setOf("conversation_contact_name"),
                messageIds = setOf("message_text"),
            ),
            AppId.INSTAGRAM to AppHints(
                messageIds = setOf("direct_text_message_text_view"),
            ),
        )
    }
}
