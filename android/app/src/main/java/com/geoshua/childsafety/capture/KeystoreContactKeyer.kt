package com.geoshua.childsafety.capture

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import com.geoshua.childsafety.core.ContactKeyer
import com.geoshua.childsafety.core.HmacContactKeyer
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** Contact keys are HMACs under a key that never leaves the Android Keystore. */
object KeystoreContactKeyer {
    private const val TAG = "ContactKeyer"
    private const val STORE = "AndroidKeyStore"
    private const val ALIAS = "contact_key_hmac_v1"

    fun create(): ContactKeyer = try {
        val keyer = HmacContactKeyer(loadOrCreateKey())
        keyer.keyFor(com.geoshua.childsafety.core.AppId.WHATSAPP, "self-test")
        keyer
    } catch (e: Exception) {
        // Contact keys then change on every process start; risk scores per contact will not
        // survive a restart. Capture itself keeps working.
        Log.w(TAG, "Keystore unavailable, using a per-process secret", e)
        HmacContactKeyer(ByteArray(32).also { SecureRandom().nextBytes(it) })
    }

    private fun loadOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, STORE)
        generator.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN).build())
        return generator.generateKey()
    }
}
