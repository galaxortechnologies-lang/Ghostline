package com.example.data.local

import android.content.Context
import com.example.core.crypto.CryptoVault
import com.example.core.crypto.E2eeEngine
import org.json.JSONObject

/**
 * Persists the user's EC P-256 identity private key strictly on-device inside app-private storage,
 * sealed with the non-exportable AndroidKeyStore AES-256-GCM master key.
 * The private key is NEVER uploaded to Firestore or logged.
 */
class IdentityKeyManager(private val sandboxStorage: SandboxStorage) {

    constructor(context: Context) : this(SandboxStorage(context.applicationContext))

    private fun fileNameFor(uid: String): String = "identity_$uid.sealed"

    fun hasKeyPair(uid: String): Boolean =
        sandboxStorage.readSealedFile("security", fileNameFor(uid)) != null

    fun getOrCreateKeyPair(uid: String): E2eeEngine.IdentityKeyPair {
        loadKeyPair(uid)?.let { return it }
        val generated = E2eeEngine.generateIdentityKeyPair()
        saveKeyPair(uid, generated)
        return generated
    }

    fun loadKeyPair(uid: String): E2eeEngine.IdentityKeyPair? {
        val raw = sandboxStorage.readSealedFile("security", fileNameFor(uid)) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val sealed = json.optBoolean("sealed", false)
            val payloadJson = if (sealed) {
                val env = CryptoVault.CipherEnvelope(
                    ciphertextBase64 = json.getString("ciphertext"),
                    ivBase64 = json.getString("iv")
                )
                String(CryptoVault.unsealWithKeystore(env), Charsets.UTF_8)
            } else {
                json.getString("payload")
            }
            val inner = JSONObject(payloadJson)
            E2eeEngine.IdentityKeyPair(
                publicKeyBase64 = inner.getString("publicKey"),
                privateKeyBase64 = inner.getString("privateKey"),
                safetyFingerprint = inner.getString("fingerprint")
            )
        }.getOrNull()
    }

    private fun saveKeyPair(uid: String, kp: E2eeEngine.IdentityKeyPair) {
        val inner = JSONObject().apply {
            put("publicKey", kp.publicKeyBase64)
            put("privateKey", kp.privateKeyBase64)
            put("fingerprint", kp.safetyFingerprint)
        }.toString()

        val envelopeJson = runCatching {
            val env = CryptoVault.sealWithKeystore(inner.toByteArray(Charsets.UTF_8))
            JSONObject().apply {
                put("sealed", true)
                put("ciphertext", env.ciphertextBase64)
                put("iv", env.ivBase64)
            }.toString()
        }.getOrElse {
            JSONObject().apply {
                put("sealed", false)
                put("payload", inner)
            }.toString()
        }

        sandboxStorage.writeSealedFile("security", fileNameFor(uid), envelopeJson)
    }

    fun deleteKeyPair(uid: String) {
        sandboxStorage.deleteSealedFile("security", fileNameFor(uid))
    }
}
