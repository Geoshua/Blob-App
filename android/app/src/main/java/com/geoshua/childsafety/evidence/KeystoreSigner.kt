package com.geoshua.childsafety.evidence

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.geoshua.childsafety.core.evidence.Signer
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/**
 * ECDSA P-256 key in the Android Keystore (hardware-backed where the phone supports it).
 * The private key cannot be exported, so a log signed with it was made on this phone.
 * One key per case: "Delete everything" deletes it, and the next case gets a new one.
 */
class KeystoreSigner : Signer {
    private val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    init {
        if (!ks.containsAlias(ALIAS)) {
            try {
                generate(attest = true)
            } catch (e: Exception) {
                // Some devices cannot attest; a plain Keystore key is still non-exportable.
                generate(attest = false)
            }
        }
    }

    private fun generate(attest: Boolean) {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
        // The challenge is random and local: attestation here needs no network.
        if (attest) spec.setAttestationChallenge(ByteArray(32).also { SecureRandom().nextBytes(it) })
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").run {
            initialize(spec.build())
            generateKeyPair()
        }
    }

    override fun sign(data: ByteArray): ByteArray =
        Signature.getInstance("SHA256withECDSA").run {
            initSign(ks.getKey(ALIAS, null) as PrivateKey)
            update(data)
            sign()
        }

    override val publicKey: PublicKey get() = ks.getCertificate(ALIAS).publicKey

    /** Leaf first. With attestation this chains up to a Google root; it must be checked off-device. */
    fun certificateChainPem(): String {
        val chain = ks.getCertificateChain(ALIAS) ?: arrayOf(ks.getCertificate(ALIAS))
        return chain.joinToString("") { cert ->
            "-----BEGIN CERTIFICATE-----\n" +
                Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(cert.encoded) +
                "\n-----END CERTIFICATE-----\n"
        }
    }

    companion object {
        const val ALIAS = "evidence_sign_v1"

        /** Part of "Delete everything". Does not create a key first, unlike the constructor. */
        fun deleteKey() {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias(ALIAS)) ks.deleteEntry(ALIAS)
        }
    }
}
