package io.github.nanunic9379.rideplan.social

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** ChaCha20, HMAC-SHA256 and HKDF against their RFC vectors, NIP-44 v2 against the official ones. */
class Nip44Test {

    private fun h(hex: String): ByteArray = hex.replace(" ", "").unhex(hex.replace(" ", "").length / 2)!!

    // RFC 8439 (https://www.rfc-editor.org/rfc/rfc8439), sections 2.3.2 and 2.4.2.
    private val rfcKey = ByteArray(32) { it.toByte() }

    @Test
    fun chacha20BlockFunction() {
        val block = ChaCha20.block(rfcKey, h("000000090000004a00000000"), 1)
        assertEquals(
            "10f1e7e4d13b5915500fdd1fa32071c4c7d1f4c733c068030422aa9ac3d46c4e" +
                "d2826446079faa0914c2d705d98b02a2b5129cd1de164eb9cbd083e8a2503c4e",
            block.hex(),
        )
    }

    @Test
    fun chacha20Encryption() {
        val plaintext = "Ladies and Gentlemen of the class of '99: If I could offer you only one tip for the future, sunscreen would be it."
        val expected = "6e2e359a2568f98041ba0728dd0d6981e97e7aec1d4360c20a27afccfd9fae0b" +
            "f91b65c5524733ab8f593dabcd62b3571639d624e65152ab8f530c359f0861d8" +
            "07ca0dbf500d6a6156a38e088a22b65e52bc514d16ccf806818ce91ab7793736" +
            "5af90bbf74a35be6b40b8eedf2785e42874d"
        val nonce = h("000000000000004a00000000")
        val ciphertext = ChaCha20.xor(rfcKey, nonce, plaintext.encodeToByteArray(), counter = 1)
        assertEquals(expected, ciphertext.hex())
        assertEquals(plaintext, ChaCha20.xor(rfcKey, nonce, ciphertext, counter = 1).decodeToString())
    }

    // RFC 4231 (https://www.rfc-editor.org/rfc/rfc4231), test cases 1, 2 and 6.
    @Test
    fun hmacSha256() {
        assertEquals(
            "b0344c61d8db38535ca8afceaf0bf12b881dc200c9833da726e9376c2e32cff7",
            HmacSha256.mac(ByteArray(20) { 0x0b }, "Hi There".encodeToByteArray()).hex(),
        )
        assertEquals(
            "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843",
            HmacSha256.mac("Jefe".encodeToByteArray(), "what do ya want for nothing?".encodeToByteArray()).hex(),
        )
        assertEquals(
            "60e431591ee0b67f0d8a26aacbf5b77f8e0bc6213728c5140546040f0ee37f54",
            HmacSha256.mac(ByteArray(131) { 0xaa.toByte() }, "Test Using Larger Than Block-Size Key - Hash Key First".encodeToByteArray()).hex(),
        )
    }

    // RFC 5869 (https://www.rfc-editor.org/rfc/rfc5869), test cases 1 and 3.
    @Test
    fun hkdfSha256() {
        val ikm = ByteArray(22) { 0x0b }
        val prk1 = Hkdf.extract(ByteArray(13) { it.toByte() }, ikm)
        assertEquals("077709362c2e32df0ddc3f0dc47bba6390b6c73bb50f9c3122ec844ad7c2b3e5", prk1.hex())
        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
            Hkdf.expand(prk1, ByteArray(10) { (0xf0 + it).toByte() }, 42).hex(),
        )
        val prk3 = Hkdf.extract(ByteArray(0), ikm)
        assertEquals("19ef24a32c717b167f33a91d6f648bdf96596776afdb6377ac434c1c293ccb04", prk3.hex())
        assertEquals(
            "8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d9d201395faa4b61a96c8",
            Hkdf.expand(prk3, ByteArray(0), 42).hex(),
        )
    }

    @Test
    fun nip44MessageKeys() {
        val conversationKey = h(Nip44Vectors.MESSAGE_KEYS_CONVERSATION_KEY)
        for (v in Nip44Vectors.messageKeys) {
            val k = Nip44.messageKeys(conversationKey, h(v.nonce))
            assertEquals(v.chachaKey, k.chachaKey.hex())
            assertEquals(v.chachaNonce, k.chachaNonce.hex())
            assertEquals(v.hmacKey, k.hmacKey.hex())
        }
    }

    @Test
    fun nip44PaddedLength() {
        for ((unpadded, padded) in Nip44Vectors.paddedLengths) assertEquals(padded, Nip44.paddedLength(unpadded), "length $unpadded")
    }

    @Test
    fun nip44EncryptDecrypt() {
        for (v in Nip44Vectors.encryptDecrypt) {
            val key = h(v.conversationKey)
            assertEquals(v.payload, Nip44.encrypt(v.plaintext, key, h(v.nonce)))
            assertEquals(v.plaintext, Nip44.decrypt(v.payload, key))
        }
    }

    @Test
    fun nip44LongMessages() {
        for (v in Nip44Vectors.longMessages) {
            val plaintext = v.pattern.repeat(v.repeat)
            assertEquals(v.plaintextSha256, Sha256.hash(plaintext.encodeToByteArray()).hex())
            val key = h(v.conversationKey)
            val payload = Nip44.encrypt(plaintext, key, h(v.nonce))
            assertEquals(v.payloadSha256, Sha256.hash(payload.encodeToByteArray()).hex())
            assertEquals(plaintext, Nip44.decrypt(payload, key))
        }
    }

    @Test
    fun nip44RefusesInvalidLengths() {
        for (n in Nip44Vectors.invalidMessageLengths) {
            assertFailsWith<IllegalArgumentException>("length $n") { Nip44.encrypt("a".repeat(n), ByteArray(32), ByteArray(32)) }
        }
    }

    @Test
    fun nip44RejectsInvalidPayloads() {
        for (v in Nip44Vectors.invalidDecrypt) assertNull(Nip44.decrypt(v.payload, h(v.conversationKey)), v.note)
    }

    @Test
    fun nip44WrongKeyOrTamperingFails() {
        val key = ByteArray(32) { 7 }
        val payload = Nip44.encrypt("hello group", key)
        assertEquals("hello group", Nip44.decrypt(payload, key))
        assertNull(Nip44.decrypt(payload, ByteArray(32) { 8 }))
        val raw = kotlin.io.encoding.Base64.Default.decode(payload)
        for (i in listOf(1, 40, raw.size - 1)) {
            val bad = raw.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertNull(Nip44.decrypt(kotlin.io.encoding.Base64.Default.encode(bad), key), "byte $i flipped")
        }
        // Fresh random nonce: the same message never gives the same payload.
        assertNotEquals(payload, Nip44.encrypt("hello group", key))
    }
}
