package com.geoshua.childsafety.core

enum class Direction { INCOMING, OUTGOING, UNKNOWN }

enum class Source { SCREEN, NOTIFICATION }

/**
 * The only type the rest of the app sees from the capture layer (SPEC-app.md, 3.1).
 *
 * [text] lives in memory only. [contactKey] is a keyed hash; the conversation title itself
 * is never part of an event, except [debugTitle] and [debugSender], which are filled in demo builds only.
 */
data class MessageEvent(
    val app: AppId,
    val contactKey: String,
    val direction: Direction,
    val text: String,
    val isGroup: Boolean,
    val observedAtMillis: Long,
    val source: Source,
    /** Timestamp the chat app attached to the message, if it gave one. */
    val sentAtMillis: Long? = null,
    val debugTitle: String? = null,
    /** Who wrote it, where the app says so (group chats). Demo builds only. */
    val debugSender: String? = null,
)
