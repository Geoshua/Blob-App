package com.geoshua.childsafety.core

/**
 * Drops events the capture layer has already delivered.
 *
 * Two rules:
 * 1. A message that carries its own timestamp is delivered once, ever. Chat apps re-post the
 *    whole message history in every notification update.
 * 2. The same text for the same contact within [windowMillis] is one message, whichever source
 *    saw it. This merges screen and notification sightings. The cost: a contact repeating the
 *    identical text inside the window is counted once.
 *
 * Remembers fingerprints, not text; bounded by [capacity].
 */
class Deduper(
    private val windowMillis: Long = 2 * 60 * 1000L,
    private val capacity: Int = 2000,
) {
    private val stamped = lru<String, Boolean>()
    private val recent = lru<String, Long>()

    @Synchronized
    fun isNew(event: MessageEvent): Boolean {
        val base = Fingerprint.of(event.contactKey, TextNorm.normalise(event.text))

        event.sentAtMillis?.let { sentAt ->
            val id = Fingerprint.of(base, sentAt.toString())
            if (stamped.containsKey(id)) return false
            stamped[id] = true
        }

        val last = recent[base]
        recent[base] = event.observedAtMillis
        return last == null || event.observedAtMillis - last > windowMillis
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
