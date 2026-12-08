package io.github.nanunic9379.rideplan.profile

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** The password was wrong, or the encrypted backup was changed (#174). */
class WrongBackupPasswordException : Exception("Wrong password or damaged backup")

/** Platform crypto (#174): PBKDF2-HMAC-SHA256 key derivation, AES-256-GCM, secure random bytes. */
internal expect fun pbkdf2Sha256(password: String, salt: ByteArray, iterations: Int, keyBytes: Int): ByteArray

/** Returns ciphertext followed by the 16-byte GCM tag. */
internal expect fun aesGcmEncrypt(key: ByteArray, nonce: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray

/** Throws [WrongBackupPasswordException] when the tag does not match. */
internal expect fun aesGcmDecrypt(key: ByteArray, nonce: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray

internal expect fun secureRandomBytes(count: Int): ByteArray

/**
 * Optional password for the manual backup file (#174). An encrypted backup is a small JSON
 * envelope (format marker, version, key-derivation parameters, salt, nonce, ciphertext); a plain
 * backup is the profile JSON as before, so [isEncrypted] tells them apart.
 */
object BackupCrypto {
    private const val FORMAT = "rideplan-backup-encrypted"
    private const val VERSION = 1
    private const val KDF = "PBKDF2-HMAC-SHA256"
    private const val CIPHER = "AES-256-GCM"
    private const val ITERATIONS = 310_000
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val KEY_BYTES = 32
    private const val MAX_ITERATIONS = 10_000_000

    @Serializable
    private class Envelope(
        val format: String,
        val version: Int,
        val kdf: String,
        val iterations: Int,
        val cipher: String,
        val salt: String,
        val nonce: String,
        val data: String,
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun parse(text: String): Envelope? {
        if (!text.trimStart().startsWith("{")) return null
        val envelope = runCatching { json.decodeFromString(Envelope.serializer(), text) }.getOrNull()
        return envelope?.takeIf { it.format == FORMAT }
    }

    fun isEncrypted(text: String): Boolean = parse(text) != null

    @OptIn(ExperimentalEncodingApi::class)
    fun encrypt(plain: String, password: String): String {
        val salt = secureRandomBytes(SALT_BYTES)
        val nonce = secureRandomBytes(NONCE_BYTES)
        val key = pbkdf2Sha256(password, salt, ITERATIONS, KEY_BYTES)
        val sealed = aesGcmEncrypt(key, nonce, plain.encodeToByteArray(), aad(VERSION, ITERATIONS))
        return json.encodeToString(
            Envelope.serializer(),
            Envelope(FORMAT, VERSION, KDF, ITERATIONS, CIPHER, Base64.encode(salt), Base64.encode(nonce), Base64.encode(sealed)),
        )
    }

    /** The plain backup text; throws [WrongBackupPasswordException] for a wrong password, [IllegalArgumentException] for an unreadable file. */
    @OptIn(ExperimentalEncodingApi::class)
    fun decrypt(text: String, password: String): String {
        val e = parse(text) ?: throw IllegalArgumentException("Not an encrypted backup")
        require(e.version == VERSION && e.kdf == KDF && e.cipher == CIPHER && e.iterations in 1..MAX_ITERATIONS) { "Unsupported backup version" }
        val salt = Base64.decode(e.salt)
        val key = pbkdf2Sha256(password, salt, e.iterations, KEY_BYTES)
        return aesGcmDecrypt(key, Base64.decode(e.nonce), Base64.decode(e.data), aad(e.version, e.iterations)).decodeToString()
    }

    /** The header values are bound to the ciphertext, so changing them makes decryption fail. */
    private fun aad(version: Int, iterations: Int) = "$FORMAT/$version/$KDF/$iterations/$CIPHER".encodeToByteArray()
}
