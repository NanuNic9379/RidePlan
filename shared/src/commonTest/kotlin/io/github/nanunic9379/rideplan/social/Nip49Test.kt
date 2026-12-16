package io.github.nanunic9379.rideplan.social

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** NIP-49 (#96): the official vector, round trips and failures, plus the primitives against their RFC vectors. */
class Nip49Test {

    private fun h(hex: String): ByteArray = hex.unhex(hex.length / 2)!!

    // The vector of NIP-49 itself: password "nostr", log_n 16.
    private val specText = "ncryptsec1qgg9947rlpvqu76pj5ecreduf9jxhselq2nae2kghhvd5g7dgjtcxfqtd67p9m0w57lspw8gsq6yphnm8623nsl8xn9j4jdzz84zm3frztj3z7s35vpzmqf6ksu8r89qk5z2zxfmu5gv8th8wclt0h4p"
    private val specKey = "3501454135014541350145413501453fefb02227e449e57cf4d3a3ce05378683"

    private fun random(seed: Int) = Random(seed).let { r -> { n: Int -> r.nextBytes(n) } }

    @Test
    fun opensTheSpecVector() {
        val opened = assertIs<Nip49.Opened.Key>(Nip49.decrypt(specText, "nostr"))
        assertEquals(specKey, opened.secret.hex())
        assertTrue(Nip49.looksValid(specText))
    }

    @Test
    fun specVectorWithWrongPasswordFails() {
        assertIs<Nip49.Opened.WrongPassword>(Nip49.decrypt(specText, "Nostr"))
        assertIs<Nip49.Opened.WrongPassword>(Nip49.decrypt(specText, "nostr "))
    }

    @Test
    fun roundTrip() {
        val secret = h(specKey)
        val text = Nip49.encrypt(secret, "correct horse battery", random(1), logN = 10)
        assertTrue(text.startsWith("ncryptsec1"))
        assertEquals(specKey, assertIs<Nip49.Opened.Key>(Nip49.decrypt(text, "correct horse battery")).secret.hex())
        // Spaces and line breaks added by a messenger are ignored, and so is a nostr: prefix.
        val wrapped = "nostr:" + text.chunked(40).joinToString("\n ")
        assertEquals(specKey, assertIs<Nip49.Opened.Key>(Nip49.decrypt(wrapped, "correct horse battery")).secret.hex())
    }

    @Test
    fun roundTripAtTheDefaultCostAndOtherCosts() {
        val secret = ByteArray(32) { (it * 7 + 1).toByte() }
        for (logN in listOf(1, 8, Nip49.DEFAULT_LOG_N)) {
            val text = Nip49.encrypt(secret, "pässword-ß", random(logN), logN = logN)
            val opened = assertIs<Nip49.Opened.Key>(Nip49.decrypt(text, "pässword-ß"))
            assertEquals(secret.hex(), opened.secret.hex())
        }
    }

    @Test
    fun wrongPasswordFails() {
        val text = Nip49.encrypt(h(specKey), "right password", random(2), logN = 8)
        assertIs<Nip49.Opened.WrongPassword>(Nip49.decrypt(text, "wrong password"))
        assertIs<Nip49.Opened.WrongPassword>(Nip49.decrypt(text, ""))
    }

    @Test
    fun damagedTextFails() {
        assertIs<Nip49.Opened.Invalid>(Nip49.decrypt(specText.dropLast(6), "nostr"))
        assertIs<Nip49.Opened.Invalid>(Nip49.decrypt("", "nostr"))
        assertIs<Nip49.Opened.Invalid>(Nip49.decrypt("hello world", "nostr"))
        // One changed character breaks the bech32 checksum.
        val i = specText.length / 2
        val changed = specText.substring(0, i) + (if (specText[i] == 'q') 'p' else 'q') + specText.substring(i + 1)
        assertIs<Nip49.Opened.Invalid>(Nip49.decrypt(changed, "nostr"))
        assertFalse(Nip49.looksValid(changed))
        // A plain nsec is not an ncryptsec.
        val nsec = Nsec.encode(h(specKey))
        assertIs<Nip49.Opened.Invalid>(Nip49.decrypt(nsec, "nostr"))
        assertTrue(Nip49.looksLikeNsec(nsec))
    }

    @Test
    fun changedCiphertextWithValidChecksumFails() {
        val bytes = Bech32.decode(specText)!!.second
        bytes[bytes.size - 20] = (bytes[bytes.size - 20].toInt() xor 1).toByte()
        val forged = Bech32.encode(Nip49.HRP, bytes)
        assertTrue(Nip49.looksValid(forged))
        assertIs<Nip49.Opened.WrongPassword>(Nip49.decrypt(forged, "nostr"))
    }

    @Test
    fun refusesCostsAPhoneCannotPay() {
        val bytes = Bech32.decode(specText)!!.second
        bytes[1] = 22
        assertIs<Nip49.Opened.TooHeavy>(Nip49.decrypt(Bech32.encode(Nip49.HRP, bytes), "nostr"))
    }

    @Test
    fun nsecRoundTrip() {
        val secret = h(specKey)
        val nsec = Nsec.encode(secret)
        assertTrue(nsec.startsWith("nsec1"))
        assertEquals(specKey, Nsec.decode(nsec)!!.hex())
        assertEquals(specKey, Nsec.decode(specKey)!!.hex())
        assertNull(Nsec.decode("nsec1qqqq"))
    }

    @Test
    fun passwordStrength() {
        assertEquals(0, PasswordStrength.score("short"))
        assertEquals(1, PasswordStrength.score("password"))
        assertEquals(1, PasswordStrength.score("aaaaaaaaaa"))
        assertTrue(PasswordStrength.score("blu-moto-strada-2026") >= 3)
        assertTrue(PasswordStrength.score("Xk9#mQ2vLp7!") >= 3)
    }

    // RFC 8439 section 2.5.2.
    @Test
    fun poly1305() {
        val key = h("85d6be7857556d337f4452fe42d506a80103808afb0db2fd4abff6af4149f51b")
        val tag = Poly1305.mac(key, "Cryptographic Forum Research Group".encodeToByteArray())
        assertEquals("a8061dc1305136c6c22b8baf0c0127a9", tag.hex())
    }

    // draft-irtf-cfrg-xchacha section 2.2.1.
    @Test
    fun hChaCha20() {
        val key = ByteArray(32) { it.toByte() }
        val nonce = h("000000090000004a0000000031415927")
        assertEquals("82413b4227b27bfed30e42508a877d73a0f9e4d58a74a853c12ec41326d3ecdc", XChaCha20Poly1305.hChaCha20(key, nonce).hex())
    }

    @Test
    fun xChaChaSealAndOpen() {
        val key = ByteArray(32) { (it + 3).toByte() }
        val nonce = ByteArray(24) { (it * 5).toByte() }
        val plain = "motorcycle".repeat(9).encodeToByteArray()
        val sealed = XChaCha20Poly1305.seal(key, nonce, plain, byteArrayOf(2))
        assertEquals(plain.size + 16, sealed.size)
        assertEquals(plain.decodeToString(), XChaCha20Poly1305.open(key, nonce, sealed, byteArrayOf(2))!!.decodeToString())
        assertNull(XChaCha20Poly1305.open(key, nonce, sealed, byteArrayOf(1)))
        sealed[3] = (sealed[3].toInt() xor 1).toByte()
        assertNull(XChaCha20Poly1305.open(key, nonce, sealed, byteArrayOf(2)))
    }

    // RFC 7914 section 12, the first two vectors.
    @Test
    fun scryptRfcVectors() {
        assertEquals(
            "77d6576238657b203b19ca42c18a0497f16b4844e3074ae8dfdffa3fede21442fcd0069ded0948f8326a753a0fc81f17e8d3e0fb2e0d3628cf35e20c38d18906",
            Scrypt.derive(ByteArray(0), ByteArray(0), logN = 4, r = 1, p = 1, dkLen = 64).hex(),
        )
        assertEquals(
            "fdbabe1c9d3472007856e7190d01e9fe7c6ad7cbc8237830e77376634b3731622eaf30d92e22a3886ff109279d9830dac727afb94a83ee6d8360cbdfa2cc0640",
            Scrypt.derive("password".encodeToByteArray(), "NaCl".encodeToByteArray(), logN = 10, r = 8, p = 16, dkLen = 64).hex(),
        )
    }
}
