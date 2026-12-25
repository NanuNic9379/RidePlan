package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.social.Nip44
import io.github.nanunic9379.rideplan.social.Secp256k1Verifier
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** "Riding to you" (#967): the message, who it is for, the notification states and the chip. */
class RidingToYouTest {
    private val now = 1_765_000_000L
    private val secret = ByteArray(32) { (it * 5 + 1).toByte() }
    private val keys = LiveGroupKeys(secret)
    private val verify = Secp256k1Verifier
    private val fix = LiveFix(lat = 10.1234, lon = 20.5678, speedKmh = 40.0, headingDeg = 90.0)

    private val marco = ThrowawayKey()
    private val anna = ThrowawayKey()

    private fun open(codec: PositionCodec, event: io.github.nanunic9379.rideplan.social.NostrEvent) =
        assertNotNull(codec.open(event, now, ReplayGuard(), verify))

    // --- the message ---

    /** What an older app knows of the message: no riding fields, and it ignores what it does not know. */
    @Serializable
    private data class OldPayload(
        @SerialName("v") val version: Int,
        @SerialName("pk") val pubkey: String,
        @SerialName("n") val nickname: String,
        @SerialName("q") val sequence: Long,
        @SerialName("t") val sentAt: Long,
        @SerialName("la") val lat: Int,
        @SerialName("lo") val lon: Int,
        @SerialName("s") val speedBucket: Int? = null,
        @SerialName("h") val headingSector: Int? = null,
        @SerialName("st") val stopped: Boolean = false,
        @SerialName("g") val tag: String? = null,
    ) {
        fun mac(): ByteArray =
            listOf("pos", version, pubkey, nickname, sequence, sentAt, lat, lon, speedBucket ?: "-", headingSector ?: "-", if (stopped) 1 else 0)
                .joinToString("|").encodeToByteArray()
    }

    @Test
    fun aPositionWithoutATargetCarriesNoRidingFieldsAndReadsAsBefore() {
        val event = PositionCodec(keys, anna, "Anna").seal(fix, 1, now)
        val text = assertNotNull(Nip44.decrypt(event.content, keys.conversationKey))
        assertFalse("\"rt\"" in text || "\"rg\"" in text || "\"re\"" in text || "\"rd\"" in text)
        assertNull(open(PositionCodec(keys, marco, "Marco"), event).ridingToMe)
    }

    @Test
    fun theTargetIsOnlyInsideTheEncryptedPayload() {
        val event = PositionCodec(keys, anna, "Anna").seal(fix.copy(ridingTo = RidingTo(marco.pubkey, 720, 8400)), 1, now)
        assertFalse(marco.pubkey in event.toJson(), "the target must not show in the event")
        val text = assertNotNull(Nip44.decrypt(event.content, keys.conversationKey))
        assertTrue(marco.pubkey in text)
    }

    @Test
    fun theTargetReadsAsRidingToMeForTheTargetOnly() {
        val event = PositionCodec(keys, anna, "Anna").seal(fix.copy(ridingTo = RidingTo(marco.pubkey, 725, 8400)), 1, now)
        val forMarco = open(PositionCodec(keys, marco, "Marco"), event)
        assertEquals(RidingToMe(725, 8400), forMarco.ridingToMe)
        // Someone else in the group hears the position, not the target.
        val forLuca = open(PositionCodec(keys, ThrowawayKey(), "Luca"), event)
        assertNull(forLuca.ridingToMe)
        assertEquals(forMarco.lat, forLuca.lat)
    }

    @Test
    fun anOlderAppReadsTheNewMessageAndItsTagStillChecks() {
        val event = PositionCodec(keys, anna, "Anna").seal(fix.copy(ridingTo = RidingTo(marco.pubkey, 725, 8400)), 1, now)
        val text = assertNotNull(Nip44.decrypt(event.content, keys.conversationKey))
        val old = Json { ignoreUnknownKeys = true }.decodeFromString(OldPayload.serializer(), text)
        assertEquals("Anna", old.nickname)
        assertTrue(keys.verifies(old.mac(), assertNotNull(old.tag)))
    }

    @Test
    fun aTargetWithoutItsOwnTagIsNotBelieved() {
        // Made by someone who has the read keys only: the position is heard, the target is not.
        val signed = PositionCodec(keys, anna, "Anna").seal(fix.copy(ridingTo = RidingTo(marco.pubkey, 725, 8400)), 1, now)
        val text = assertNotNull(Nip44.decrypt(signed.content, keys.conversationKey))
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
        val p = json.decodeFromString(PositionPayload.serializer(), text)
        val tampered = p.copy(rideEtaS = 5, rideDistanceM = 1)
        val event = anna.sign(
            io.github.nanunic9379.rideplan.social.NostrDraft(PositionCodec.KIND, signed.tags, Nip44.encrypt(json.encodeToString(PositionPayload.serializer(), tampered), keys.conversationKey)),
            now,
        )
        val heard = open(PositionCodec(keys, marco, "Marco"), event)
        assertNull(heard.ridingToMe)
    }

    @Test
    fun implausibleFiguresAreNotAnnounced() {
        val event = PositionCodec(keys, anna, "Anna").seal(fix.copy(ridingTo = RidingTo(marco.pubkey, -5, 100)), 1, now)
        assertNull(open(PositionCodec(keys, marco, "Marco"), event).ridingToMe)
        assertNull(RidingToYou.sane(60, -1))
        assertNull(RidingToYou.sane(Int.MAX_VALUE, 100))
        assertEquals(RidingToMe(null, 100), RidingToYou.sane(null, 100))
    }

    @Test
    fun aMalformedTargetIsNotSent() {
        val event = PositionCodec(keys, anna, "Anna").seal(fix.copy(ridingTo = RidingTo("not-a-key", 60, 100)), 1, now)
        val text = assertNotNull(Nip44.decrypt(event.content, keys.conversationKey))
        assertFalse("\"rt\"" in text)
    }

    // --- who it is for ---

    @Test
    fun isItForMe() {
        assertTrue(RidingToYou.forMe("abc", "abc"))
        assertFalse(RidingToYou.forMe("abc", "abd"))
        assertFalse(RidingToYou.forMe(null, "abc"))
        assertFalse(RidingToYou.forMe("", ""))
        assertEquals("abc", RidingToYou.memberOf("group1:abc"))
        assertEquals("abc", RidingToYou.memberOf("abc"))
    }

    // --- the notification ---

    private fun rider(key: String = "marco", name: String = "Marco", eta: Int? = 720, m: Int = 8400, stale: Boolean = false) =
        RidingRider(key, name, eta, m, stale)

    @Test
    fun theNoticeShowsNameTimeAndTheProgress() {
        val t = RidingToYouTracker()
        val first = t.update(listOf(rider(m = 8000, eta = 720)), 0).notices.single()
        assertEquals(NoticePhase.RIDING, first.phase)
        assertEquals(0f, first.progress)
        assertEquals(12, RidingToYou.etaMinutes(first.etaSeconds))
        val half = t.update(listOf(rider(m = 4000, eta = 360)), 5_000).notices.single()
        assertEquals(0.5f, half.progress)
        assertEquals(6, RidingToYou.etaMinutes(half.etaSeconds))
    }

    @Test
    fun arrivalShowsHasArrivedForTenSecondsThenGoes() {
        val t = RidingToYouTracker()
        t.update(listOf(rider(m = 900)), 0)
        assertEquals(NoticePhase.ARRIVED, t.update(listOf(rider(m = 120, eta = 30)), 1_000).notices.single().phase)
        assertEquals(1, t.update(listOf(rider(m = 100, eta = 20)), 10_999).notices.size)
        assertTrue(t.update(listOf(rider(m = 100, eta = 20)), 11_000).notices.isEmpty())
        // Still around: it does not come back.
        assertTrue(t.update(listOf(rider(m = 400, eta = 90)), 20_000).notices.isEmpty())
    }

    @Test
    fun underAMinuteCountsAsArrived() {
        val t = RidingToYouTracker()
        assertEquals(NoticePhase.ARRIVED, t.update(listOf(rider(m = 700, eta = 59)), 0).notices.single().phase)
        assertEquals(NoticePhase.RIDING, RidingToYouTracker().update(listOf(rider(m = 700, eta = 60)), 0).notices.single().phase)
        assertEquals(NoticePhase.RIDING, RidingToYouTracker().update(listOf(rider(m = 151, eta = null)), 0).notices.single().phase)
    }

    @Test
    fun staleOrStoppedRemovesItAtOnce() {
        val t = RidingToYouTracker()
        assertEquals(1, t.update(listOf(rider()), 0).notices.size)
        assertTrue(t.update(listOf(rider(stale = true)), 1_000).notices.isEmpty())
        // The rider stopped navigating: no longer riding to you.
        assertEquals(1, t.update(listOf(rider()), 2_000).notices.size)
        val gone = t.update(emptyList(), 3_000)
        assertTrue(gone.notices.isEmpty())
        assertNull(gone.chip)
    }

    @Test
    fun aRideAfterAnArrivalStartsClean() {
        val t = RidingToYouTracker()
        t.update(listOf(rider(m = 100, eta = 10)), 0)
        t.update(emptyList(), 1_000)
        val again = t.update(listOf(rider(m = 5000, eta = 400)), 2_000).notices.single()
        assertEquals(NoticePhase.RIDING, again.phase)
        assertEquals(0f, again.progress)
    }

    @Test
    fun muteSilencesThatRiderUntilTheyStop() {
        val t = RidingToYouTracker()
        t.update(listOf(rider(), rider("luca", "Luca")), 0)
        t.mute("marco")
        assertEquals(listOf("luca"), t.update(listOf(rider(), rider("luca", "Luca")), 1_000).notices.map { it.key })
        // They stop, then ride to you again: announced again.
        t.update(listOf(rider("luca", "Luca")), 2_000)
        assertEquals(setOf("marco", "luca"), t.update(listOf(rider(), rider("luca", "Luca")), 3_000).notices.map { it.key }.toSet())
    }

    // --- the chip ---

    @Test
    fun oneRiderChip() {
        val chip = assertNotNull(RidingToYouTracker().update(listOf(rider()), 0).chip)
        assertEquals("Marco", chip.name)
        assertEquals(0, chip.others)
        assertEquals(720, chip.etaSeconds)
    }

    @Test
    fun severalRidersNameTheNearestAndCountTheOthers() {
        val chip = assertNotNull(
            RidingToYouTracker().update(
                listOf(rider("a", "Marco", eta = 900, m = 9000), rider("b", "Luca", eta = 300, m = 3000), rider("c", "Sara", eta = 600, m = 6000)), 0,
            ).chip,
        )
        assertEquals("Luca", chip.name)
        assertEquals("b", chip.key)
        assertEquals(2, chip.others)
        assertEquals(300, chip.etaSeconds)
    }

    @Test
    fun hidingTheChipHoldsForThoseRidersOnly() {
        val t = RidingToYouTracker()
        t.update(listOf(rider()), 0)
        t.hideChip()
        assertNull(t.update(listOf(rider()), 1_000).chip)
        // The notification is not the chip's business.
        assertEquals(1, t.update(listOf(rider()), 1_500).notices.size)
        // Someone new riding to you shows it again.
        assertNotNull(t.update(listOf(rider(), rider("luca", "Luca")), 2_000).chip)
    }

    @Test
    fun anArrivedRiderLeavesTheChip() {
        val t = RidingToYouTracker()
        val snap = t.update(listOf(rider(m = 100, eta = 10)), 0)
        assertNull(snap.chip)
        assertEquals(1, snap.notices.size)
    }

    @Test
    fun minutesRoundUpAndNeverShowZero() {
        assertEquals(1, RidingToYou.etaMinutes(0))
        assertEquals(1, RidingToYou.etaMinutes(61 - 1))
        assertEquals(2, RidingToYou.etaMinutes(61))
        assertNull(RidingToYou.etaMinutes(null))
    }

    @Test
    fun theMapFitsBothRiders() {
        val near = RidingToYou.fitZoom(10.0, 20.0, 10.01, 20.01)
        val far = RidingToYou.fitZoom(10.0, 20.0, 11.0, 21.0)
        assertTrue(near > far)
        assertTrue(far in 4.0..16.0 && near in 4.0..16.0)
    }
}
