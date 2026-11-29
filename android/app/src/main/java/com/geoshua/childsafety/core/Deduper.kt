package com.geoshua.childsafety.core

/**
 * Drops events the capture layer has already delivered.
 *
 * Two rules:
 * 1. A message that carries its own timestamp is delivered once, ever. Chat apps re-post the
 *    whole message history in every notification update.
 * 2. The same text for the same contact within [windowMillis] is one message, whichever source
 *    saw it. This merges screen and notification sightings. Exception: two sightings that both
 *    carry a timestamp, and different ones, are two messages (the contact sent the same text
 *    again). A repeat seen only on screen inside the window is still counted once.
 *
 * Remembers fingerprints, not text; bounded by [capacity].
 */
class Deduper(
    private val windowMillis: Long = 2 * 60 * 1000L,
    private val capacity: Int = 2000,
) {
    private val stamped = lru<String, Boolean>()
    private class Seen(val observedAt: Long, val sentAt: Long?)

    private val recent = lru<String, Seen>()

    @Synchronized
    fun isNew(event: MessageEvent): Boolean {
        val base = Fingerprint.of(event.contactKey, TextNorm.normalise(event.text))

        val sentAt = event.sentAtMillis
        if (sentAt != null) {
            val id = Fingerprint.of(base, sentAt.toString())
            if (stamped.containsKey(id)) return false
            stamped[id] = true
        }

        val last = recent[base]
        recent[base] = Seen(event.observedAtMillis, sentAt)
        if (last == null || event.observedAtMillis - last.observedAt > windowMillis) return true
        // Same text again inside the window: a new message only if both sightings are stamped and differ.
        return sentAt != null && last.sentAt != null && sentAt != last.sentAt
    }

    @Synchronized
    fun clear() {
        stamped.clear()
        recent.clear()
    }

    private fun <K, V> lru(): LinkedHashMap<K, V> =
        object : LinkedHashMap<K, V>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean =
                size > capacity
        }
}
