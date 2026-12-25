package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.social.Nip44
import io.github.nanunic9379.rideplan.social.NostrDraft
import io.github.nanunic9379.rideplan.social.Secp256k1Verifier
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The "riding to you" notice (#893): readable by the rider it is for only, and how often it is sent. */
class RidingToNoticeTest {
    private val now = 1_765_000_000L
    private val keys = LiveGroupKeys(ByteArray(32) { (it * 5 + 1).toByte() })
    private val verify = Secp256k1Verifier

    private val anna = ThrowawayKey()
    private val marco = ThrowawayKey()
    private val luca = ThrowawayKey()

    private fun codec(k: ThrowawayKey, g: LiveGroupKeys = keys) = RidingToCodec(g, k)

    private fun seal(target: String = marco.pubkey, riding: RidingToMe? = RidingToMe(725, 8400), seq: Long = 1) =
        assertNotNull(codec(anna).seal(target, riding, seq, now))

    @Test
    fun theKeyAgreementIsTheSameFromBothEnds() {
        assertContentEquals(anna.sharedX(marco.pubkey), marco.sharedX(anna.pubkey))
        assertNull(anna.sharedX("zz"))
    }

    @Test
    fun onlyTheTargetReadsIt() {
        val event = seal()
        val heard = assertNotNull(codec(marco).open(event, now, ReplayGuard(), verify))
        assertEquals(anna.pubkey, heard.sender)
        assertEquals(RidingToMe(725, 8400), heard.riding)
        // Luca has the group key and the event, and cannot read it.
        assertNull(codec(luca).open(event, now, ReplayGuard(), verify))
        // The group key alone does not open the payload, not even with the sender's key known.
        assertNull(Nip44.decrypt(event.content, keys.conversationKey))
    }

    @Test
    fun theEventNeverNamesTheTarget() {
        val event = seal()
        assertFalse(marco.pubkey in event.toJson(), "the target must not show in the event")
        assertEquals(listOf("t"), event.tags.map { it[0] })
        // Another target gives an event of the same shape: nothing in the outside tells them apart.
        val other = seal(luca.pubkey)
        assertEquals(event.tags.map { it[0] }, other.tags.map { it[0] })
        assertEquals(event.kind, other.kind)
    }

    @Test
    fun aMemberWhoIsNotTheTargetCannotReadItEvenWithTheTargetsPublicKey() {
        // Luca knows Marco's public key (every member does) but not his secret.
        assertFalse(assertNotNull(luca.sharedX(anna.pubkey)).contentEquals(assertNotNull(marco.sharedX(anna.pubkey))))
    }

    @Test
    fun aClearReadsAsNotRidingAnyMore() {
        val heard = assertNotNull(codec(marco).open(seal(riding = null, seq = 2), now, ReplayGuard(), verify))
        assertNull(heard.riding)
    }

    @Test
    fun aReplayAndAnOlderNoticeAreDropped() {
        val guard = ReplayGuard()
        val second = seal(seq = 2)
        assertNotNull(codec(marco).open(second, now, guard, verify))
        assertNull(codec(marco).open(second, now, guard, verify))
        assertNull(codec(marco).open(seal(seq = 1), now, guard, verify))
    }

    @Test
    fun aStaleNoticeAndAnotherGroupsAreDropped() {
        val event = seal()
        assertNull(codec(marco).open(event, now + RidingToCodec.MAX_AGE_SECONDS + 1, ReplayGuard(), verify))
        val other = LiveGroupKeys(ByteArray(32) { 9 })
        assertNull(codec(marco, other).open(event, now, ReplayGuard(), verify))
    }

    @Test
    fun aFollowerCannotMakeANotice() {
        // Read keys only: no write key, so no member tag.
        val follower = LiveGroupKeys.of(keys.followKey())
        assertNull(codec(luca, follower).seal(marco.pubkey, RidingToMe(60, 100), 1, now))
        // And a notice with a valid ciphertext but no (or a wrong) tag is not believed.
        val payload = RidingToPayload(1, luca.pubkey, 1, now, marco.pubkey, 60, 100, 0, tag = null)
        val text = kotlinx.serialization.json.Json.encodeToString(RidingToPayload.serializer(), payload)
        val content = Nip44.encrypt(text, Nip44.conversationKey(assertNotNull(luca.sharedX(marco.pubkey))))
        val event = luca.sign(NostrDraft(RidingToCodec.KIND, listOf(listOf("t", keys.topic(LiveGroupKeys.windowOf(now)))), content), now)
        assertNull(codec(marco).open(event, now, ReplayGuard(), verify))
        // A follower's own app never shows a notice either, whatever it holds.
        assertNull(codec(marco, follower).open(seal(), now, ReplayGuard(), verify))
    }

    @Test
    fun aNoticeWithImplausibleFiguresIsDropped() {
        assertNull(codec(marco).open(seal(riding = RidingToMe(-5, 100)), now, ReplayGuard(), verify))
        assertNull(codec(anna).seal("not-a-key", RidingToMe(60, 100), 1, now))
    }

    @Test
    fun aNoticeForAnotherTargetCannotBeRedirected() {
        // The same ciphertext put on Marco's ECDH key is useless: the target inside is Luca.
        val toLuca = seal(luca.pubkey)
        assertNull(codec(marco).open(toLuca, now, ReplayGuard(), verify))
    }

    // --- how often it is sent ---

    private val to = marco.pubkey to RidingToMe(600, 5000)

    @Test
    fun theFirstNoticeGoesAtOnceThenAtABoundedRate() {
        val s = RidingToSender()
        assertEquals(listOf<RidingToSender.Act>(RidingToSender.Act.Notify(marco.pubkey, to.second)), s.next(to, 0))
        assertTrue(s.next(to, 1_000).isEmpty())
        assertTrue(s.next(to, RidingToSender.REFRESH_MS - 1).isEmpty())
        assertEquals(1, s.next(to, RidingToSender.REFRESH_MS).size)
    }

    @Test
    fun aClearGoesOnceWhenItEnds() {
        val s = RidingToSender()
        s.next(to, 0)
        assertEquals(listOf<RidingToSender.Act>(RidingToSender.Act.Clear(marco.pubkey)), s.next(null, 1_000))
        assertTrue(s.next(null, 2_000).isEmpty())
        assertNull(s.end())
    }

    @Test
    fun changingTargetClearsTheOldAndNotifiesTheNew() {
        val s = RidingToSender()
        s.next(to, 0)
        val acts = s.next(luca.pubkey to RidingToMe(60, 100), 1_000)
        assertEquals(listOf(RidingToSender.Act.Clear(marco.pubkey), RidingToSender.Act.Notify(luca.pubkey, RidingToMe(60, 100))), acts)
    }

    @Test
    fun endingSharingClearsAndForgettingDoesNot() {
        val s = RidingToSender()
        s.next(to, 0)
        assertEquals(RidingToSender.Act.Clear(marco.pubkey), s.end())
        s.next(to, 0)
        s.forget()
        assertNull(s.end())
        assertEquals(1, s.next(to, 100).size, "after a private zone the next one goes at once")
    }
}
