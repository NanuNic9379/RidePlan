package io.github.nanunic9379.rideplan.profile

// TODO(#174): iOS needs CommonCrypto (CCKeyDerivationPBKDF) and AES-GCM; until then a
// password-protected backup cannot be made or opened on iOS, like the other iOS stubs.
private fun notYet(): Nothing = throw UnsupportedOperationException("Encrypted backups are not available on iOS yet")

internal actual fun pbkdf2Sha256(password: String, salt: ByteArray, iterations: Int, keyBytes: Int): ByteArray = notYet()

internal actual fun aesGcmEncrypt(key: ByteArray, nonce: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray = notYet()

internal actual fun aesGcmDecrypt(key: ByteArray, nonce: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray = notYet()

internal actual fun secureRandomBytes(count: Int): ByteArray = notYet()
