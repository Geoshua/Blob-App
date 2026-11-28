package com.geoshua.childsafety.core

/**
 * Remembers which bubbles of each conversation were already reported, so a screen that is
 * re-read on every change yields each message once.
 *
 * Remembers fingerprints, not text, and keeps them across screen locks: forgetting them would
 * report every visible message again after each unlock and double-count it downstream.
 * Known limit: scrolling far up in a chat reports old messages as newly observed.
 */
class ScreenTracker(
    private val keyer: ContactKeyer,
    private val includeDebugTitle: Boolean,
    private val maxPerConversation: Int = 400,
    private val maxConversations: Int = 50,
) {
    private val seen = object : LinkedHashMap<String, LinkedHashSet<String>>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, LinkedHashSet<String>>?,
        ): Boolean = size > maxConversations
    }

    @Synchronized
    fun newEvents(app: AppId, screen: ChatScreen, nowMillis: Long): List<MessageEvent> {
        val contactKey = keyer.keyFor(app, screen.title)
        val known = seen.getOrPut(contactKey) { LinkedHashSet() }
        val out = ArrayList<MessageEvent>()
        for (bubble in screen.bubbles) {
            val id = Fingerprint.of(bubble.direction.name, bubble.text)
            if (!known.add(id)) continue
            out.add(
                MessageEvent(
                    app = app,
                    contactKey = contactKey,
                    direction = bubble.direction,
                    text = bubble.text,
                    isGroup = false, // not derivable from the screen yet
                    observedAtMillis = nowMillis,
                    source = Source.SCREEN,
                    debugTitle = screen.title.takeIf { includeDebugTitle },
                )
            )
        }
        while (known.size > maxPerConversation) known.remove(known.first())
        return out
    }

    @Synchronized
    fun clear() = seen.clear()
}
