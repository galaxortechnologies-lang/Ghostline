package com.example.core.crypto

import org.json.JSONObject
import java.security.SecureRandom

/**
 * Zero-knowledge encrypted backup envelope.
 * The user's backup passphrase derives the AES-256-GCM encryption key via PBKDF2WithHmacSHA256.
 * Neither the app backend nor any cloud storage provider can decrypt exported backups.
 */
object BackupCipher {

    const val BACKUP_FORMAT = "GHOSTLINE_ZK_BACKUP_V1"
    private const val SALT_BYTES = 32

    fun encryptBackup(payloadJson: String, passphrase: String): String {
        require(passcodeIsValid(passphrase)) { "Backup passphrase must be at least 8 characters." }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val key = CryptoVault.deriveKey(passphrase.toCharArray(), salt, CryptoVault.KDF_ITERATIONS)
        return try {
            val aad = BACKUP_FORMAT.toByteArray(Charsets.UTF_8)
            val sealed = CryptoVault.encryptWithRawKey(payloadJson.toByteArray(Charsets.UTF_8), key, aad)
            JSONObject().apply {
                put("format", BACKUP_FORMAT)
                put("kdf", "PBKDF2WithHmacSHA256")
                put("iterations", CryptoVault.KDF_ITERATIONS)
                put("salt", CryptoVault.encodeB64(salt))
                put("iv", sealed.ivBase64)
                put("ciphertext", sealed.ciphertextBase64)
                put("createdAtEpochMs", System.currentTimeMillis())
                put("checksumSha256", CryptoVault.encodeB64(CryptoVault.sha256(sealed.ciphertextBase64.toByteArray())))
            }.toString(2)
        } finally {
            key.fill(0)
        }
    }

    fun decryptBackup(envelopeJson: String, passphrase: String): Result<String> = runCatching {
        val obj = JSONObject(envelopeJson)
        val format = obj.getString("format")
        require(format == BACKUP_FORMAT) { "Unsupported backup format: $format" }
        val iterations = obj.getInt("iterations")
        val salt = CryptoVault.decodeB64(obj.getString("salt"))
        val iv = obj.getString("iv")
        val ciphertext = obj.getString("ciphertext")
        val expectedChecksum = obj.optString("checksumSha256", "")
        if (expectedChecksum.isNotEmpty()) {
            val actual = CryptoVault.encodeB64(CryptoVault.sha256(ciphertext.toByteArray()))
            require(actual == expectedChecksum) { "Backup integrity check failed — file may be tampered." }
        }
        val key = CryptoVault.deriveKey(passphrase.toCharArray(), salt, iterations)
        try {
            val aad = BACKUP_FORMAT.toByteArray(Charsets.UTF_8)
            val plaintext = CryptoVault.decryptWithRawKey(ciphertext, iv, key, aad)
            String(plaintext, Charsets.UTF_8)
        } finally {
            key.fill(0)
        }
    }

    private fun passcodeIsValid(passphrase: String): Boolean = passphrase.length >= 8
}
