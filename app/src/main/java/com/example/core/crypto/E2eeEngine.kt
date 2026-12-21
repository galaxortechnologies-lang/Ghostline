package com.example.core.crypto

import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Real End-to-End Encryption (E2EE) engine using standard JCA primitives:
 * - Identity keys: EC P-256 (secp256r1)
 * - Shared secret: ECDH key agreement
 * - Session key derivation: HKDF-SHA256
 * - Authenticated encryption: AES-256-GCM with fresh 96-bit random IV and conversation AAD
 *
 * Private keys stay exclusively inside app-private encrypted storage sealed with AndroidKeyStore.
 * Firestore receives ONLY public keys and AES-256-GCM ciphertext envelopes.
 */
object E2eeEngine {

    const val CRYPTO_VERSION = "ECDH-P256-HKDF-AES256GCM-v1"

    data class IdentityKeyPair(
        val publicKeyBase64: String,
        val privateKeyBase64: String,
        val safetyFingerprint: String
    )

    data class EncryptedPayload(
        val ciphertextBase64: String,
        val ivBase64: String,
        val cryptoVersion: String = CRYPTO_VERSION
    )

    fun generateIdentityKeyPair(): IdentityKeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"))
        val kp: KeyPair = kpg.generateKeyPair()
        val pubB64 = Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP)
        val privB64 = Base64.encodeToString(kp.private.encoded, Base64.NO_WRAP)
        val fingerprint = shortFingerprint(kp.public.encoded)
        return IdentityKeyPair(
            publicKeyBase64 = pubB64,
            privateKeyBase64 = privB64,
            safetyFingerprint = fingerprint
        )
    }

    fun shortFingerprint(publicKeyBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(publicKeyBytes)
        return digest.take(8).joinToString("") { "%02X".format(it) }
            .chunked(4)
            .joinToString(" ")
    }

    /**
     * Generates a deterministic 60-digit Safety Number identical on both participants' devices.
     * Comparing this number out-of-band detects key substitution / MITM attacks.
     */
    fun computeSafetyNumber(pubKeyABase64: String, pubKeyBBase64: String): String {
        val sorted = listOf(pubKeyABase64, pubKeyBBase64).sorted()
        val combined = (sorted[0] + "|" + sorted[1]).toByteArray(Charsets.UTF_8)
        var hash = MessageDigest.getInstance("SHA-256").digest(combined)
        val digits = StringBuilder()
        repeat(12) { blockIdx ->
            if (blockIdx > 0 && blockIdx % 4 == 0) digits.append('\n')
            else if (blockIdx > 0) digits.append(' ')
            val start = (blockIdx * 2) % (hash.size - 4)
            val chunk = ((hash[start].toLong() and 0xFF) shl 24) or
                ((hash[start + 1].toLong() and 0xFF) shl 16) or
                ((hash[start + 2].toLong() and 0xFF) shl 8) or
                (hash[start + 3].toLong() and 0xFF)
            digits.append("%05d".format(chunk % 100_000L))
            if (blockIdx == 5) {
                hash = MessageDigest.getInstance("SHA-256").digest(hash + combined)
            }
        }
        return digits.toString()
    }

    fun deriveSharedSessionKey(
        myPrivateKeyBase64: String,
        peerPublicKeyBase64: String,
        conversationId: String
    ): ByteArray {
        val keyFactory = KeyFactory.getInstance("EC")
        val privateKey: PrivateKey = keyFactory.generatePrivate(
            PKCS8EncodedKeySpec(Base64.decode(myPrivateKeyBase64, Base64.NO_WRAP))
        )
        val peerPublicKey: PublicKey = keyFactory.generatePublic(
            X509EncodedKeySpec(Base64.decode(peerPublicKeyBase64, Base64.NO_WRAP))
        )
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(privateKey)
        agreement.doPhase(peerPublicKey, true)
        val sharedSecret = agreement.generateSecret()
        return try {
            hkdfSha256(
                ikm = sharedSecret,
                salt = "ghostline-e2ee-salt-v1".toByteArray(Charsets.UTF_8),
                info = "conv:$conversationId".toByteArray(Charsets.UTF_8),
                length = 32
            )
        } finally {
            sharedSecret.fill(0)
        }
    }

    fun encryptMessage(
        plaintext: String,
        myPrivateKeyBase64: String,
        peerPublicKeyBase64: String,
        conversationId: String
    ): EncryptedPayload {
        val sessionKey = deriveSharedSessionKey(myPrivateKeyBase64, peerPublicKeyBase64, conversationId)
        return try {
            val aad = conversationId.toByteArray(Charsets.UTF_8)
            val envelope = CryptoVault.encryptWithRawKey(plaintext.toByteArray(Charsets.UTF_8), sessionKey, aad)
            EncryptedPayload(envelope.ciphertextBase64, envelope.ivBase64)
        } finally {
            sessionKey.fill(0)
        }
    }

    fun decryptMessage(
        ciphertextBase64: String,
        ivBase64: String,
        myPrivateKeyBase64: String,
        peerPublicKeyBase64: String,
        conversationId: String
    ): Result<String> = runCatching {
        val sessionKey = deriveSharedSessionKey(myPrivateKeyBase64, peerPublicKeyBase64, conversationId)
        try {
            val aad = conversationId.toByteArray(Charsets.UTF_8)
            val bytes = CryptoVault.decryptWithRawKey(ciphertextBase64, ivBase64, sessionKey, aad)
            String(bytes, Charsets.UTF_8)
        } finally {
            sessionKey.fill(0)
        }
    }

    /**
     * Standard RFC 5869 HKDF-SHA256 Extract + Expand.
     */
    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val prk = hmacSha256(salt, ikm)
        val okm = ByteArray(length)
        var previous = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            val input = previous + info + byteArrayOf(counter.toByte())
            previous = hmacSha256(prk, input)
            val copyLen = minOf(previous.size, length - offset)
            System.arraycopy(previous, 0, okm, offset, copyLen)
            offset += copyLen
            counter++
        }
        prk.fill(0)
        return okm
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }
}
