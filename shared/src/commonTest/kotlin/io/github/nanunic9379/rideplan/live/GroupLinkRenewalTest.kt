package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.ride.RideGroupKey
import io.github.nanunic9379.rideplan.social.Nip44
import io.github.nanunic9379.rideplan.social.NostrDraft
import io.github.nanunic9379.rideplan.social.RideGroups
import io.github.nanunic9379.rideplan.social.Secp256k1Verifier
import io.github.nanunic9379.rideplan.social.SocialStore
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Group link renewal and read-only follow links: what a new link, a follow link and an old app can and cannot do. */
class GroupLinkRenewalTest {
    private val now = 1_765_000_000L
    private val fix = LiveFix(lat = 45.86123, lon = 9.13456, speedKmh = 57.0, headingDeg = 93.0)
    private val verify = Secp256k1Verifier

    private fun groups(): RideGroups = RideGroups(SocialStore({ null }, {}), now = { 1L })

    @Test
    fun renewalGivesANewSecretToTheOrganizerOnly() {
        val g = groups()
        val first = g.createOrGet("ride", "Leader")
        val renewed = assertNotNull(g.renew("ride"))
        assertNotEquals(first.key, renewed.key)
        assertEquals(renewed.key, g.groupFor("ride")?.key)
        assertEquals("Leader", renewed.nickname)
        assertTrue(renewed.organizer)
        // A rider who only joined cannot renew: the link is the organiser's to change.
        g.join("joined", RideGroupKey.random(), "Rider")
        assertNull(g.renew("joined"))
        assertNull(g.renew("nothing"))
    }

    @Test
    fun rotationMakesTheOldKeyUnableToReadNewPositions() {
        val g = groups()
        val oldGroup = g.createOrGet("ride", "Leader")
        val oldKeys = LiveGroupKeys(oldGroup.secret)
        val newKeys = LiveGroupKeys(assertNotNull(g.renew("ride")).secret)
        val sent = PositionCodec(newKeys, ThrowawayKey(), "Anna").seal(fix, 1, now)
        assertNotNull(PositionCodec(newKeys, ThrowawayKey(), "Bob").open(sent, now, ReplayGuard(), verify))
        assertNull(PositionCodec(oldKeys, ThrowawayKey(), "Eve").open(sent, now, ReplayGuard(), verify))
        // Not even the topic is the same, so the old link no longer finds the group on a relay.
        assertNotEquals(oldKeys.topic(LiveGroupKeys.windowOf(now)), newKeys.topic(LiveGroupKeys.windowOf(now)))
        // The old follow link neither.
        assertNull(PositionCodec(LiveGroupKeys.of(oldKeys.followKey()), ThrowawayKey(), "").open(sent, now, ReplayGuard(), verify))
    }

    @Test
    fun theFollowKeyCannotProduceEventsMembersAccept() {
        val secret = ByteArray(32) { (it * 5 + 1).toByte() }
        val members = LiveGroupKeys(secret)
        val follower = LiveGroupKeys.of(members.followKey())
        assertTrue(members.canWrite)
        assertFalse(follower.canWrite)
        // The follower holds the read keys, so it can build a ciphertext that decrypts under them...
        val key = ThrowawayKey()
        val forged = PositionPayload(1, key.pubkey, "Fake", 1, now, 458_612, 91_345, null, null, false)
        fun send(payload: PositionPayload) = key.sign(
            NostrDraft(PositionCodec.KIND, listOf(listOf("t", follower.topic(LiveGroupKeys.windowOf(now)))), Nip44.encrypt(Json.encodeToString(PositionPayload.serializer(), payload), follower.conversationKey)),
            now,
        )
        // ...but members that no longer take unsigned positions drop it,
        assertNull(PositionCodec(members, ThrowawayKey(), "", acceptUnsigned = false).open(send(forged), now, ReplayGuard(), verify))
        // and a made-up tag does not pass either, whatever the legacy switch says.
        val badTag = forged.copy(tag = "00".repeat(16))
        assertNull(PositionCodec(members, ThrowawayKey(), "", acceptUnsigned = false).open(send(badTag), now, ReplayGuard(), verify))
        assertNull(PositionCodec(members, ThrowawayKey(), "", acceptUnsigned = true).open(send(badTag), now, ReplayGuard(), verify))
        // A member's own position passes with the legacy path off.
        val real = PositionCodec(members, ThrowawayKey(), "Anna").seal(fix, 1, now)
        assertNotNull(PositionCodec(members, ThrowawayKey(), "", acceptUnsigned = false).open(real, now, ReplayGuard(), verify))
        // A tag cannot be moved onto another position: it covers what the position says.
        val tagged = forged.copy(tag = members.sign(forged.macMessage()))
        assertNotNull(PositionCodec(members, ThrowawayKey(), "", acceptUnsigned = false).open(send(tagged), now, ReplayGuard(), verify))
        val moved = tagged.copy(lat = tagged.lat + 1)
        assertNull(PositionCodec(members, ThrowawayKey(), "", acceptUnsigned = false).open(send(moved), now, ReplayGuard(), verify))
    }

    @Test
    fun theWriteKeyIsNotInTheFollowKey() {
        val secret = ByteArray(32) { it.toByte() }
        val bytes = LiveGroupKeys(secret).followKey().bytes
        assertEquals(64, bytes.size)
        val message = "x".encodeToByteArray()
        val tag = LiveGroupKeys(secret).sign(message)
        // Keys made from the follow link can read but do not sign.
        assertFalse(LiveGroupKeys.of(FollowKey.of(bytes)).canWrite)
        assertTrue(LiveGroupKeys(secret).verifies(message, tag))
        assertFalse(LiveGroupKeys(ByteArray(32) { 9 }).verifies(message, tag))
    }

    @Test
    fun legacyUnsignedPositionsAreStillAcceptedWhileTheConstantIsOn() {
        assertTrue(PositionCodec.ACCEPT_UNSIGNED_POSITIONS, "dropping legacy positions is a deliberate change: update this test with it")
        val keys = LiveGroupKeys(ByteArray(32) { 3 })
        val key = ThrowawayKey()
        val legacy = PositionPayload(1, key.pubkey, "Old app", 4, now, 458_612, 91_345, 3, 5, false)
        val event = key.sign(
            NostrDraft(PositionCodec.KIND, listOf(listOf("t", keys.topic(LiveGroupKeys.windowOf(now)))), Nip44.encrypt(Json.encodeToString(PositionPayload.serializer(), legacy), keys.conversationKey)),
            now,
        )
        val p = assertNotNull(PositionCodec(keys, ThrowawayKey(), "").open(event, now, ReplayGuard(), verify))
        assertEquals("Old app", p.nickname)
        assertEquals(30, p.speedKmh)
        // The follow page and old apps ignore the tag: a signed position keeps the same fields.
        val signed = PositionCodec(keys, ThrowawayKey(), "New app").seal(fix, 1, now)
        val text = Nip44.decrypt(signed.content, keys.conversationKey)!!
        assertTrue("\"g\":\"" in text)
        assertEquals(1, Json { ignoreUnknownKeys = true }.decodeFromString(PositionPayload.serializer(), text).version)
    }

    @Test
    fun theRenewedNoticeIsParsed() {
        val keys = LiveGroupKeys(ByteArray(32) { 7 })
        val codec = RenewedNoticeCodec(keys, ThrowawayKey())
        val notice = codec.seal(now)
        assertEquals(RenewedNoticeCodec.KIND, notice.kind)
        // A rider who still has the old link understands it, and it carries no position and no new link.
        assertTrue(RenewedNoticeCodec(keys, ThrowawayKey()).open(notice, now, verify))
        assertNull(PositionCodec(keys, ThrowawayKey(), "").open(notice, now, ReplayGuard(), verify))
        // Other group, wrong kind, too old: not a notice.
        assertFalse(RenewedNoticeCodec(LiveGroupKeys(ByteArray(32) { 8 }), ThrowawayKey()).open(notice, now, verify))
        val position = PositionCodec(keys, ThrowawayKey(), "A").seal(fix, 1, now)
        assertFalse(codec.open(position, now, verify))
        assertFalse(codec.open(notice, now + PositionCodec.MAX_AGE_SECONDS + 1, verify))
        // A follow link cannot announce a renewal: its keys cannot make the tag.
        val follower = LiveGroupKeys.of(keys.followKey())
        val key = ThrowawayKey()
        val payload = RenewedPayload(1, key.pubkey, now, 1, "00".repeat(16))
        val forged = key.sign(
            NostrDraft(RenewedNoticeCodec.KIND, listOf(listOf("t", follower.topic(LiveGroupKeys.windowOf(now)))), Nip44.encrypt(Json.encodeToString(RenewedPayload.serializer(), payload), follower.conversationKey)),
            now,
        )
        assertFalse(codec.open(forged, now, verify))
    }
}
