package com.geoshua.childsafety.core

/** One message inside a notification. [sender] null means the device owner wrote it. */
data class RawMessage(val sender: String?, val text: String?, val timestampMillis: Long)

/** A notification reduced to plain values, so the logic below runs without Android. */
data class RawNotification(
    val packageName: String,
    val conversationTitle: String?,
    val title: String?,
    val text: String?,
    val messages: List<RawMessage>,
    val isGroupConversation: Boolean,
    val isGroupSummary: Boolean,
    val isOngoing: Boolean,
    val selfName: String?,
    val postTimeMillis: Long,
)

/** Turns notifications of allowlisted chat apps into [MessageEvent]s. */
class NotificationNormaliser(
    private val keyer: ContactKeyer,
    private val includeDebugTitle: Boolean,
) {
    fun normalise(raw: RawNotification): List<MessageEvent> {
        val app = AppId.fromPackage(raw.packageName) ?: return emptyList()
        // Summaries repeat their children; ongoing ones are calls, uploads, backups.
        if (raw.isGroupSummary || raw.isOngoing) return emptyList()

        return if (raw.messages.isNotEmpty()) fromMessagingStyle(app, raw) else fromPlain(app, raw)
    }

    private fun fromMessagingStyle(app: AppId, raw: RawNotification): List<MessageEvent> {
        val otherSender = raw.messages.firstNotNullOfOrNull { m ->
            m.sender?.takeIf { it.isNotBlank() && it != raw.selfName }
        }
        val title = raw.conversationTitle?.takeIf { it.isNotBlank() }
            ?: (if (raw.isGroupConversation) null else otherSender)
            ?: raw.title?.takeIf { it.isNotBlank() }
            ?: return emptyList()
        val contactKey = keyer.keyFor(app, title)

        return raw.messages.mapNotNull { m ->
            val text = m.text?.let(TextNorm::normalise)?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            val outgoing = m.sender.isNullOrBlank() || m.sender == raw.selfName
            MessageEvent(
                app = app,
                contactKey = contactKey,
                direction = if (outgoing) Direction.OUTGOING else Direction.INCOMING,
                text = text,
                isGroup = raw.isGroupConversation,
                observedAtMillis = raw.postTimeMillis,
                source = Source.NOTIFICATION,
                sentAtMillis = m.timestampMillis.takeIf { it > 0 },
                debugTitle = title.takeIf { includeDebugTitle },
                debugSender = m.sender?.takeIf { includeDebugTitle && !outgoing },
            )
        }
    }

    private fun fromPlain(app: AppId, raw: RawNotification): List<MessageEvent> {
        val title = (raw.conversationTitle ?: raw.title)?.takeIf { it.isNotBlank() }
            ?: return emptyList()
        val text = raw.text?.let(TextNorm::normalise)?.takeIf { it.isNotEmpty() }
            ?: return emptyList()
        if (COUNTER_LINE.containsMatchIn(text)) return emptyList()

        return listOf(
            MessageEvent(
                app = app,
                contactKey = keyer.keyFor(app, title),
                direction = Direction.INCOMING,
                text = text,
                isGroup = raw.isGroupConversation,
                observedAtMillis = raw.postTimeMillis,
                source = Source.NOTIFICATION,
                debugTitle = title.takeIf { includeDebugTitle },
            )
        )
    }

    private companion object {
        /** "3 new messages", "2 neue Nachrichten", "5 messages from 2 chats": counters, not content. */
        val COUNTER_LINE = Regex(
            "^\\d+ (new |neue )?(messages?|nachricht(en)?)\\b",
            RegexOption.IGNORE_CASE,
        )
    }
}
