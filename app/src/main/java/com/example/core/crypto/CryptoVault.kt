package com.example.core.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware-backed local vault key hierarchy.
 *
 * Security design:
 * 1. The user's PIN/passcode is NEVER used directly as an encryption key.
 * 2. PBKDF2WithHmacSHA256 (120,000 iterations + 32-byte random salt) derives a Key-Encryption Key (KEK).
 * 3. A random 256-bit Data Encryption Key (DEK) is wrapped by the KEK for local vault unlocking.
 * 4. An AES-256-GCM Master Key lives inside AndroidKeyStore (non-exportable) to protect resting blobs.
 * 5. Panic Lock zeroes and drops the in-memory DEK reference immediately.
 */
object CryptoVault {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "ghostline_master_vault_v1"
    private const val AES_GCM = "AES/GCM/NoPadding"
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val KDF_ITERATIONS = 120_000
    private const val SALT_LEN = 32
    private const val KEY_BITS = 256

    @Volatile
    private var unlockedDek: ByteArray? = null

    data class SealedCredential(
        val saltBase64: String,
        val verifierBase64: String,
        val wrappedDekBase64: String,
        val wrappedDekIvBase64: String,
        val iterations: Int,
        val lockMethod: LockMethod
    )

    enum class LockMethod(val label: String, val minLength: Int, val numericOnly: Boolean) {
        PIN_4("4-digit PIN", 4, true),
        PIN_6("6-digit PIN", 6, true),
        PIN_CUSTOM("Custom PIN (6-12 digits)", 6, true),
        PASSWORD("Strong Password (8+ chars)", 8, false);

        companion object {
            fun fromName(raw: String?): LockMethod =
                entries.firstOrNull { it.name == raw } ?: PIN_6
        }
    }

    data class CipherEnvelope(
        val ciphertextBase64: String,
        val ivBase64: String
    )

    fun isVaultUnlocked(): Boolean = unlockedDek != null

    /**
     * Immediately zero and clear the in-memory DEK (used by Panic Lock and background lock).
     */
    fun lockAndZeroKeys() {
        unlockedDek?.fill(0)
        unlockedDek = null
    }

    /**
     * Pure key derivation function (also unit-testable on JVM).
     */
    fun deriveKey(passcode: CharArray, salt: ByteArray, iterations: Int = KDF_ITERATIONS): ByteArray {
        val spec = PBEKeySpec(passcode, salt, iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
        return try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /**
     * Create a new salted PBKDF2 credential + random 256-bit DEK wrapped by the derived KEK.
     */
    fun createCredential(passcode: String, method: LockMethod): SealedCredential {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
        val dek = ByteArray(32).also { random.nextBytes(it) }
        val kek = deriveKey(passcode.toCharArray(), salt, KDF_ITERATIONS)
        val verifier = sha256(kek + "ghostline_auth_verifier".toByteArray(Charsets.UTF_8))
        val wrapped = encryptWithRawKey(dek, kek)
        kek.fill(0)
        unlockedDek = dek
        return SealedCredential(
            saltBase64 = encodeB64(salt),
            verifierBase64 = encodeB64(verifier),
            wrappedDekBase64 = wrapped.ciphertextBase64,
            wrappedDekIvBase64 = wrapped.ivBase64,
            iterations = KDF_ITERATIONS,
            lockMethod = method
        )
    }

    /**
     * Verify a passcode in constant time and unwrap the DEK into memory on success.
     */
    fun verifyAndUnlock(passcode: String, credential: SealedCredential): Boolean {
        return try {
            val salt = decodeB64(credential.saltBase64)
            val expectedVerifier = decodeB64(credential.verifierBase64)
            val kek = deriveKey(passcode.toCharArray(), salt, credential.iterations)
            val candidateVerifier = sha256(kek + "ghostline_auth_verifier".toByteArray(Charsets.UTF_8))
            val matches = MessageDigest.isEqual(expectedVerifier, candidateVerifier)
            if (matches) {
                val dek = decryptWithRawKey(
                    ciphertextBase64 = credential.wrappedDekBase64,
                    ivBase64 = credential.wrappedDekIvBase64,
                    keyBytes = kek
                )
                unlockedDek?.fill(0)
                unlockedDek = dek
            }
            kek.fill(0)
            matches
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Verifies a per-chat lock passcode without altering the main app vault DEK.
     */
    fun createVerifierOnly(passcode: String): Pair<String, String> {
        val salt = ByteArray(SALT_LEN).also { SecureRandom().nextBytes(it) }
        val derived = deriveKey(passcode.toCharArray(), salt, KDF_ITERATIONS)
        val verifier = sha256(derived + "ghostline_chat_lock".toByteArray(Charsets.UTF_8))
        derived.fill(0)
        return encodeB64(salt) to encodeB64(verifier)
    }

    fun verifyOnly(passcode: String, saltBase64: String, verifierBase64: String): Boolean {
        return try {
            val salt = decodeB64(saltBase64)
            val expected = decodeB64(verifierBase64)
            val derived = deriveKey(passcode.toCharArray(), salt, KDF_ITERATIONS)
            val candidate = sha256(derived + "ghostline_chat_lock".toByteArray(Charsets.UTF_8))
            derived.fill(0)
            MessageDigest.isEqual(expected, candidate)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Encrypt sensitive local data using AndroidKeyStore AES-256-GCM key.
     */
    fun sealWithKeystore(plaintext: ByteArray): CipherEnvelope {
        val key = getOrCreateMasterKey()
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val ciphertext = cipher.doFinal(plaintext)
        return CipherEnvelope(
            ciphertextBase64 = encodeB64(ciphertext),
            ivBase64 = encodeB64(cipher.iv)
        )
    }

    fun unsealWithKeystore(envelope: CipherEnvelope): ByteArray {
        val key = getOrCreateMasterKey()
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, decodeB64(envelope.ivBase64)))
        return cipher.doFinal(decodeB64(envelope.ciphertextBase64))
    }

    fun isHardwareKeystoreAvailable(): Boolean = runCatching {
        KeyStore.getInstance(KEYSTORE_PROVIDER).load(null)
        true
    }.getOrDefault(false)

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun encryptWithRawKey(plaintext: ByteArray, keyBytes: ByteArray, aad: ByteArray? = null): CipherEnvelope {
        val iv = ByteArray(GCM_IV_LEN).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(AES_GCM)
        val secretKey = SecretKeySpec(keyBytes, "AES")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (aad != null) cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(plaintext)
        return CipherEnvelope(encodeB64(ciphertext), encodeB64(iv))
    }

    fun decryptWithRawKey(
        ciphertextBase64: String,
        ivBase64: String,
        keyBytes: ByteArray,
        aad: ByteArray? = null
    ): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM)
        val secretKey = SecretKeySpec(keyBytes, "AES")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, decodeB64(ivBase64)))
        if (aad != null) cipher.updateAAD(aad)
        return cipher.doFinal(decodeB64(ciphertextBase64))
    }

    /**
     * Escalating lockout delay calculator protecting against brute-force PIN attempts.
     * Never silently wipes user data on a few failed tries.
     */
    fun lockoutDurationMs(failedAttempts: Int): Long = when {
        failedAttempts >= 10 -> 15 * 60_000L // 15 min
        failedAttempts >= 7 -> 2 * 60_000L   // 2 min
        failedAttempts >= 5 -> 30_000L       // 30 sec
        failedAttempts >= 3 -> 5_000L        // 5 sec
        else -> 0L
    }

    fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    fun encodeB64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    fun decodeB64(input: String): ByteArray = Base64.decode(input, Base64.NO_WRAP)
}
