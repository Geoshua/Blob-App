package com.geoshua.childsafety.evidence

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256-GCM with a key that never leaves the Android Keystore (ported from First10's
 * store/Crypto.kt). Everything the evidence case writes to disk goes through here.
 * File layout: 12-byte IV, then ciphertext + tag.
 */
object EvidenceCrypto {
    private const val ALIAS = "evidence_storage_v1"
    private const val STORE = "AndroidKeyStore"
    private const val IV_BYTES = 12

    private fun keyStore() = KeyStore.getInstance(STORE).apply { load(null) }

    private fun key(): SecretKey {
        (keyStore().getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    @Synchronized
    fun write(file: File, plain: ByteArray) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val body = cipher.doFinal(plain)
        file.parentFile?.mkdirs()
        // Write beside the target and rename, so a crash never leaves half a file in its place.
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.outputStream().use { it.write(cipher.iv); it.write(body) }
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    /** Null when the file is missing, was changed, or its key is gone. */
    @Synchronized
    fun read(file: File): ByteArray? {
        if (!file.exists()) return null
        return try {
            val all = file.readBytes()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all, 0, IV_BYTES))
            cipher.doFinal(all, IV_BYTES, all.size - IV_BYTES)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Part of "Delete everything": without the key, any copy of the files that might survive
     * somewhere (a forensic image of the flash) cannot be read.
     */
    @Synchronized
    fun deleteKey() {
        val ks = keyStore()
        if (ks.containsAlias(ALIAS)) ks.deleteEntry(ALIAS)
    }
}
