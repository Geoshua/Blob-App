package com.geoshua.childsafety.core

import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/** Turns (app, conversation title) into a stable key that does not reveal the title. */
fun interface ContactKeyer {
    fun keyFor(app: AppId, conversationTitle: String): String
}

/** HMAC-SHA256 with a device-held secret. The key object may live in the Android Keystore. */
class HmacContactKeyer(private val key: SecretKey) : ContactKeyer {

    constructor(secret: ByteArray) : this(SecretKeySpec(secret, ALGORITHM))

    @Synchronized
    override fun keyFor(app: AppId, conversationTitle: String): String {
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(key)
        val input = app.name + "\u0000" + TextNorm.normalise(conversationTitle).lowercase()
        val digest = mac.doFinal(input.toByteArray(Charsets.UTF_8))
        // 16 bytes are plenty to tell a child's contacts apart.
        return digest.take(16).joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val ALGORITHM = "HmacSHA256"
    }
}
