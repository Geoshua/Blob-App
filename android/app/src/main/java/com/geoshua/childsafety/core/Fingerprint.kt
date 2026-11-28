package com.geoshua.childsafety.core

import java.security.MessageDigest

/**
 * One-way fingerprint of message text. The capture layer remembers fingerprints, not text,
 * so its "already seen" memory holds nothing readable.
 */
object Fingerprint {
    fun of(vararg parts: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        for (part in parts) {
            digest.update(part.toByteArray(Charsets.UTF_8))
            digest.update(0)
        }
        return digest.digest().take(12).joinToString("") { "%02x".format(it) }
    }
}
