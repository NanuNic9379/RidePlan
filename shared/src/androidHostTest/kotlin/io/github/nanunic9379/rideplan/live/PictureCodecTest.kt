package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.social.Nip44
import io.github.nanunic9379.rideplan.social.NostrDraft
import io.github.nanunic9379.rideplan.social.Secp256k1Verifier
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The picture event of the group: real NIP-44 v2 and BIP-340 signatures. */
class PictureCodecTest {
    private val groupSecret = Random(11).nextBytes(32)
    private val otherSecret = Random(12).nextBytes(32)
    private val now = 1_800_000_300L
    private val keys = LiveGroupKeys(groupSecret)
    private val picture = RiderPicture.of(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(3500) { it.toByte() })!!

    @Test
    fun roundTripInsideTheCiphertext() {
        val aliceKey = ThrowawayKey()
        val e = PictureCodec(keys, aliceKey).seal(picture, 1, now)
        assertEquals(PictureCodec.KIND, e.kind)
        assertTrue(e.kind in 20000..29999, "ephemeral")
        assertEquals(listOf("t"), e.tags.map { it[0] })
        assertFalse(e.content.contains(picture.encode().take(32)))
        val r = PictureCodec(keys, ThrowawayKey()).open(e, now, Secp256k1Verifier)!!
        assertEquals(aliceKey.pubkey, r.rider)
        assertEquals(1, r.sequence)
        assertEquals(picture, r.picture)
        // Well under the NIP-44 limit and small for a relay.
        assertTrue(e.content.length < 8_000, "${e.content.length}")
    }

    @Test
    fun removalHasNoImage() {
        val e = PictureCodec(keys, ThrowawayKey()).seal(null, 2, now)
        val r = PictureCodec(keys, ThrowawayKey()).open(e, now, Secp256k1Verifier)!!
        assertNull(r.picture)
        assertEquals(2, r.sequence)
    }

    @Test
    fun otherGroupsForgeriesAndStaleEventsAreRefused() {
        val aliceKey = ThrowawayKey()
        val e = PictureCodec(keys, aliceKey).seal(picture, 1, now)
        val eve = LiveGroupKeys(otherSecret)
        assertNull(PictureCodec(eve, ThrowawayKey()).open(e, now, Secp256k1Verifier))
        assertNull(Nip44.decrypt(e.content, eve.conversationKey))
        // A position is not a picture.
        val position = PositionCodec(keys, aliceKey, "Alice").seal(LiveFix(45.0, 9.0), 1, now)
        assertNull(PictureCodec(keys, ThrowawayKey()).open(position, now, Secp256k1Verifier))
        // Copied under another key: the sender inside does not match.
        val copied = ThrowawayKey().sign(NostrDraft(e.kind, e.tags, e.content), now)
        assertNull(PictureCodec(keys, ThrowawayKey()).open(copied, now, Secp256k1Verifier))
        // Too old, or from the future.
        val old = PictureCodec(keys, aliceKey).seal(picture, 3, now - PositionCodec.MAX_AGE_SECONDS - 1)
        assertNull(PictureCodec(keys, ThrowawayKey()).open(old, now, Secp256k1Verifier))
        val future = PictureCodec(keys, aliceKey).seal(picture, 4, now + PositionCodec.MAX_FUTURE_SECONDS + 1)
        assertNull(PictureCodec(keys, ThrowawayKey()).open(future, now, Secp256k1Verifier))
        assertNotNull(PictureCodec(keys, ThrowawayKey()).open(e, now, Secp256k1Verifier))
    }
}
