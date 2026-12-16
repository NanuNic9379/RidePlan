package io.github.nanunic9379.rideplan.social

/**
 * NIP-49 (#96): the secret key encrypted with a password, as `ncryptsec1...` text.
 *
 * Layout of the 91 bytes inside the bech32: version (2), log2 of the scrypt cost, salt (16),
 * XChaCha20-Poly1305 nonce (24), key-security byte (1, also the associated data), then the 32
 * encrypted key bytes and the 16-byte tag. The key is scrypt(NFKC(password), salt, 2^logN, r=8, p=1).
 * The scrypt takes seconds and 64 MiB at the default cost: run [encrypt] and [decrypt] off the main thread.
 */
object Nip49 {
    const val HRP = "ncryptsec"
    const val DEFAULT_LOG_N = 16

    /** Other apps may use a higher cost; 2^18 needs 256 MiB, so anything above that is refused. */
    const val MAX_LOG_N = 18

    /** The key was handled in an unknown way; the byte only says how careful the exporter was. */
    const val KEY_SECURITY_UNKNOWN = 2

    private const val VERSION = 2
    private const val TOTAL = 91
    private const val SALT = 16
    private const val R = 8
    private const val P = 1

    /** What [decrypt] found. */
    sealed interface Opened {
        /** The secret key; the caller wipes it after use. */
        class Key(val secret: ByteArray) : Opened

        /** The text is fine but the password does not open it. */
        data object WrongPassword : Opened

        /** Not an `ncryptsec`, cut short or changed. */
        data object Invalid : Opened

        /** A valid code that asks for more memory than a phone can give. */
        data object TooHeavy : Opened
    }

    /** The text without spaces and line breaks (a copy often wraps) and without a `nostr:` prefix. */
    fun clean(text: String): String = text.filterNot { it.isWhitespace() }.removePrefix("nostr:")

    /** True when [text] is a well-formed `ncryptsec` (checksum and layout), whatever the password. */
    fun looksValid(text: String): Boolean = parse(clean(text)) != null

    /** True when [text] starts like a plain `nsec`, to point the rider to Advanced. */
    fun looksLikeNsec(text: String): Boolean = clean(text).lowercase().startsWith("nsec1")

    /** The `ncryptsec` of [secret]; [random] must be cryptographically secure. */
    fun encrypt(secret: ByteArray, password: String, random: (Int) -> ByteArray, logN: Int = DEFAULT_LOG_N, keySecurity: Int = KEY_SECURITY_UNKNOWN): String {
        require(secret.size == 32) { "Secret key must be 32 bytes" }
        require(logN in 1..MAX_LOG_N)
        val salt = random(SALT).also { require(it.size == SALT) }
        val nonce = random(XChaCha20Poly1305.NONCE_SIZE).also { require(it.size == XChaCha20Poly1305.NONCE_SIZE) }
        val pw = normalizeNfkc(password).encodeToByteArray()
        val key = Scrypt.derive(pw, salt, logN, R, P, 32)
        val aad = byteArrayOf(keySecurity.toByte())
        val sealed = XChaCha20Poly1305.seal(key, nonce, secret, aad)
        key.fill(0)
        pw.fill(0)
        val out = ByteArray(TOTAL)
        out[0] = VERSION.toByte()
        out[1] = logN.toByte()
        salt.copyInto(out, 2)
        nonce.copyInto(out, 2 + SALT)
        out[2 + SALT + 24] = keySecurity.toByte()
        sealed.copyInto(out, 2 + SALT + 24 + 1)
        return Bech32.encode(HRP, out)
    }

    fun decrypt(text: String, password: String): Opened {
        val bytes = parse(clean(text)) ?: return Opened.Invalid
        val logN = bytes[1].toInt()
        if (logN > MAX_LOG_N) return Opened.TooHeavy
        val salt = bytes.copyOfRange(2, 2 + SALT)
        val nonce = bytes.copyOfRange(2 + SALT, 2 + SALT + 24)
        val aad = byteArrayOf(bytes[2 + SALT + 24])
        val sealed = bytes.copyOfRange(2 + SALT + 24 + 1, TOTAL)
        val pw = normalizeNfkc(password).encodeToByteArray()
        val key = try {
            Scrypt.derive(pw, salt, logN, R, P, 32)
        } finally {
            pw.fill(0)
        }
        val secret = XChaCha20Poly1305.open(key, nonce, sealed, aad)
        key.fill(0)
        return if (secret == null) Opened.WrongPassword else Opened.Key(secret)
    }

    private fun parse(text: String): ByteArray? {
        val (hrp, bytes) = Bech32.decode(text) ?: return null
        if (hrp != HRP || bytes.size != TOTAL || bytes[0].toInt() != VERSION) return null
        if (bytes[1].toInt() < 1) return null
        return bytes
    }
}

/** The plain `nsec1...` form of a secret key (NIP-19), only for the Advanced page and for import. */
object Nsec {
    fun encode(secret: ByteArray): String = Bech32.encode("nsec", secret)

    /** The 32 bytes of an `nsec` (or a 64-character hex key), or null. */
    fun decode(text: String): ByteArray? {
        val t = Nip49.clean(text)
        t.lowercase().unhex(32)?.let { return it }
        val (hrp, data) = Bech32.decode(t) ?: return null
        return if (hrp == "nsec" && data.size == 32) data else null
    }
}

/** A rough, non-blocking strength hint for the backup password (#96); the only hard rule is [MIN_LENGTH]. */
object PasswordStrength {
    const val MIN_LENGTH = 8
    private val COMMON = setOf("password", "12345678", "123456789", "qwertyui", "qwertyuiop", "11111111", "00000000", "iloveyou", "motorcycle", "password1")

    /** 0 = shorter than [MIN_LENGTH], 1 weak, 2 fair, 3 good, 4 strong. */
    fun score(password: String): Int {
        if (password.length < MIN_LENGTH) return 0
        if (password.lowercase() in COMMON || password.toSet().size <= 2) return 1
        val classes = listOf(
            password.any { it.isLowerCase() },
            password.any { it.isUpperCase() },
            password.any { it.isDigit() },
            password.any { !it.isLetterOrDigit() },
        ).count { it }
        val words = password.split(' ', '-', '_', '.').count { it.length >= 3 }
        var s = 1
        if (password.length >= 12) s++
        if (password.length >= 16 || words >= 3) s++
        if (classes >= 3) s++
        return s.coerceIn(1, 4)
    }
}
